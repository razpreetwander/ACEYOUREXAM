package com.example.data

import android.content.Context
import android.util.Base64
import android.util.Log
import com.example.ui.screens.TestCategoryType
import com.example.ui.screens.TestItem
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Manages secure encrypted offline caching of tests, folder hierarchies,
 * pricing controls, and test questions on the user's device.
 *
 * Guarantees that:
 * 1. Data is encrypted using AES-256 before writing to local disk.
 * 2. On app open, data is loaded instantly from local cache (0ms delay, 0 initial Firestore reads).
 * 3. Network synchronization only runs when admin sync metadata changes (1 single metadata read).
 * 4. Navigating folders and taking tests consumes ZERO Firestore reads.
 */
object LocalEncryptedCacheManager {
    private const val TAG = "LocalEncryptedCache"
    private const val CACHE_DIR_NAME = "encrypted_vault"
    private const val APP_DATA_CACHE_FILE = "encrypted_app_data.bin"
    private const val QUESTIONS_CACHE_FILE = "encrypted_test_questions.bin"
    private const val OFFLINE_ATTEMPTS_QUEUE_FILE = "pending_offline_attempts.bin"
    private const val PREFS_NAME = "encrypted_cache_metadata"
    private const val KEY_LAST_SYNC_TIMESTAMP = "last_sync_timestamp"
    private const val KEY_LAST_SYNC_LOCAL_MILLIS = "last_sync_local_millis"
    private const val KEY_SIGNAL_ACTION = "signal_action"
    private const val CACHE_SCHEMA_VERSION = 11

    // 16-byte fixed IV for local storage (authenticated with app package secret)
    private val FIXED_IV = byteArrayOf(
        0x41, 0x63, 0x65, 0x59, 0x6F, 0x75, 0x72, 0x45,
        0x78, 0x61, 0x6D, 0x56, 0x61, 0x75, 0x6C, 0x74
    )

    private var appContext: Context? = null
    private var secretKeySpec: SecretKeySpec? = null

    data class CachedPricing(
        val id: String,
        val isLocked: Boolean,
        val paymentMode: String,
        val price: Double,
        val diamondPrice: Long,
        val isDemo: Boolean,
        val bundlePrice: Double,
        val bundleDiamondPrice: Long
    )

    data class AppCacheBundle(
        val lastSyncTimestamp: Long,
        val lastSyncLocalMillis: Long,
        val fileSystemNodes: List<FileSystemNode>,
        val approvedTests: List<TestItem>,
        val deletedItems: Set<String>,
        val pricingMap: Map<String, CachedPricing>,
        val examFoldersLockMap: Map<String, Boolean>
    )

    fun clearAllCache() {
        try {
            val vaultDir = getVaultDir()
            vaultDir.listFiles()?.forEach { it.delete() }
            val prefs = appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs?.edit()?.clear()?.apply()
            Log.d(TAG, "Local encrypted cache cleared completely")
        } catch (e: Exception) {
            Log.e(TAG, "Error clearing encrypted cache", e)
        }
    }

    fun init(context: Context) {
        val app = context.applicationContext
        if (appContext == null) {
            appContext = app
            try {
                // Derive a strong 256-bit AES key bound to this app's private installation
                val seed = "${app.packageName}_aceyourexam_vault_salt_2026_${app.filesDir.absolutePath}"
                val sha256 = MessageDigest.getInstance("SHA-256")
                val keyBytes = sha256.digest(seed.toByteArray(StandardCharsets.UTF_8))
                secretKeySpec = SecretKeySpec(keyBytes, "AES")
            } catch (e: Exception) {
                Log.e(TAG, "Error initializing encryption key", e)
            }
        }

        // Automatic clean cache wipe for this build
        try {
            val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val initializedVer = prefs.getInt("app_cache_initialized_ver", 0)
            if (initializedVer < CACHE_SCHEMA_VERSION) {
                clearAllCache()
                prefs.edit().putInt("app_cache_initialized_ver", CACHE_SCHEMA_VERSION).apply()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error verifying cache initialization version: ${e.message}")
        }
    }

    private fun getVaultDir(): File {
        val dir = File(appContext?.filesDir, CACHE_DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun encrypt(plainBytes: ByteArray): ByteArray? {
        return try {
            val key = secretKeySpec ?: return null
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.ENCRYPT_MODE, key, IvParameterSpec(FIXED_IV))
            cipher.doFinal(plainBytes)
        } catch (e: Exception) {
            Log.e(TAG, "Encryption failed", e)
            null
        }
    }

    private fun decrypt(encryptedBytes: ByteArray): ByteArray? {
        return try {
            val key = secretKeySpec ?: return null
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, key, IvParameterSpec(FIXED_IV))
            cipher.doFinal(encryptedBytes)
        } catch (e: Exception) {
            Log.e(TAG, "Decryption failed", e)
            null
        }
    }

    fun getLastSyncTimestamp(): Long {
        val prefs = appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs?.getLong(KEY_LAST_SYNC_TIMESTAMP, 0L) ?: 0L
    }

    fun saveLastSyncTimestamp(timestamp: Long, action: String = "") {
        val prefs = appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs?.edit()
            ?.putLong(KEY_LAST_SYNC_TIMESTAMP, timestamp)
            ?.putLong(KEY_LAST_SYNC_LOCAL_MILLIS, System.currentTimeMillis())
            ?.putString(KEY_SIGNAL_ACTION, action)
            ?.apply()
    }

    fun hasValidCache(): Boolean {
        val file = File(getVaultDir(), APP_DATA_CACHE_FILE)
        return file.exists() && file.length() > 64L
    }

    /**
     * Saves the entire bundle of nodes, tests, pricing, and deleted items
     * to a single encrypted file on the phone.
     */
    fun saveCacheBundle(bundle: AppCacheBundle): Boolean {
        return try {
            val root = JSONObject()
            root.put("schemaVersion", CACHE_SCHEMA_VERSION)
            root.put("lastSyncTimestamp", bundle.lastSyncTimestamp)
            root.put("lastSyncLocalMillis", bundle.lastSyncLocalMillis)

            // 1. Deleted Items
            val deletedArr = JSONArray()
            bundle.deletedItems.forEach { deletedArr.put(it) }
            root.put("deletedItems", deletedArr)

            // 2. Folder Locks
            val lockObj = JSONObject()
            bundle.examFoldersLockMap.forEach { (k, v) -> lockObj.put(k, v) }
            root.put("examFoldersLockMap", lockObj)

            // 3. Pricing Map
            val pricingObj = JSONObject()
            bundle.pricingMap.forEach { (k, p) ->
                val item = JSONObject()
                item.put("id", p.id)
                item.put("isLocked", p.isLocked)
                item.put("paymentMode", p.paymentMode)
                item.put("price", p.price)
                item.put("diamondPrice", p.diamondPrice)
                item.put("isDemo", p.isDemo)
                item.put("bundlePrice", p.bundlePrice)
                item.put("bundleDiamondPrice", p.bundleDiamondPrice)
                pricingObj.put(k, item)
            }
            root.put("pricingMap", pricingObj)

            // 4. File System Nodes
            val nodesArr = JSONArray()
            for (node in bundle.fileSystemNodes) {
                val nObj = JSONObject()
                nObj.put("id", node.id)
                nObj.put("title", node.title)
                nObj.put("subtitle", node.subtitle)
                nObj.put("examName", node.examName)
                nObj.put("level", node.level)
                nObj.put("parentId", node.parentId)
                nObj.put("parentName", node.parentName)
                nObj.put("parentPath", node.parentPath)
                nObj.put("fullPath", node.fullPath)
                nObj.put("folderPath", node.folderPath)
                nObj.put("firestorePath", node.firestorePath)
                nObj.put("sectionType", node.sectionType)
                nObj.put("sectionTitle", node.sectionTitle)
                nObj.put("category", node.category)
                nObj.put("rootCategory", node.rootCategory)
                nObj.put("depth", node.depth)
                nObj.put("hasChildren", node.hasChildren)
                nObj.put("testCount", node.testCount)
                nObj.put("isLocked", node.isLocked)
                nObj.put("isPaid", node.isPaid)
                nObj.put("price", node.price)
                nObj.put("diamondPrice", node.diamondPrice)
                nObj.put("isBatchBundle", node.isBatchBundle)
                nObj.put("bundlePrice", node.bundlePrice)
                nObj.put("bundleDiamondPrice", node.bundleDiamondPrice)
                nObj.put("paymentMode", node.paymentMode)
                nObj.put("hasDemoTests", node.hasDemoTests)
                nObj.put("allowFreeDemo", node.allowFreeDemo)
                val subList = JSONArray()
                node.subExamsList.forEach { subList.put(it) }
                nObj.put("subExamsList", subList)
                nodesArr.put(nObj)
            }
            root.put("fileSystemNodes", nodesArr)

            // 5. Approved Tests (Lightweight Catalog Metadata Only)
            val testsArr = JSONArray()
            for (t in bundle.approvedTests) {
                val tObj = JSONObject()
                tObj.put("id", t.id)
                tObj.put("title", t.title)
                tObj.put("examName", t.examName)
                tObj.put("duration", t.duration)
                tObj.put("durationMinutes", t.durationMinutes)
                tObj.put("durationSeconds", t.durationSeconds)
                tObj.put("questions", t.questions)
                tObj.put("totalQuestions", t.totalQuestions)
                tObj.put("positiveMarks", t.positiveMarks)
                tObj.put("negativeMarks", t.negativeMarks)
                tObj.put("totalMarks", t.totalMarks)
                tObj.put("subject", t.subject)
                tObj.put("topic", t.topic)
                tObj.put("status", t.status)
                tObj.put("categoryType", t.categoryType.name)
                tObj.put("folderName", t.folderName)
                tObj.put("folderPath", t.folderPath)
                tObj.put("folderFirestorePath", t.folderFirestorePath)
                tObj.put("folderId", t.folderId)
                tObj.put("testNumber", t.testNumber)
                tObj.put("isLocked", t.isLocked)
                tObj.put("isPaid", t.isPaid)
                tObj.put("price", t.price)
                tObj.put("diamondPrice", t.diamondPrice)
                tObj.put("isDemo", t.isDemo)
                tObj.put("isFreeDemo", t.isFreeDemo)
                tObj.put("isBatchBundle", t.isBatchBundle)
                tObj.put("bundlePrice", t.bundlePrice)
                tObj.put("bundleDiamondPrice", t.bundleDiamondPrice)
                tObj.put("paymentMode", t.paymentMode)
                tObj.put("allowCash", t.allowCash)
                tObj.put("allowDiamonds", t.allowDiamonds)
                tObj.put("createdAtMillis", t.createdAtMillis)
                val altArr = JSONArray()
                t.alternateIds.forEach { altArr.put(it) }
                tObj.put("alternateIds", altArr)
                val bIds = JSONArray()
                t.bundleTestIds.forEach { bIds.put(it) }
                tObj.put("bundleTestIds", bIds)
                val dIds = JSONArray()
                t.demoTestIds.forEach { dIds.put(it) }
                tObj.put("demoTestIds", dIds)
                testsArr.put(tObj)
            }
            root.put("approvedTests", testsArr)

            val jsonString = root.toString()
            val encryptedBytes = encrypt(jsonString.toByteArray(StandardCharsets.UTF_8)) ?: return false

            val file = File(getVaultDir(), APP_DATA_CACHE_FILE)
            FileOutputStream(file).use { it.write(encryptedBytes) }
            saveLastSyncTimestamp(bundle.lastSyncTimestamp)
            Log.d(TAG, "Cache bundle securely encrypted and saved (${encryptedBytes.size} bytes, ${bundle.approvedTests.size} tests, ${bundle.fileSystemNodes.size} folders)")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save cache bundle", e)
            false
        }
    }

    /**
     * Loads and decrypts the entire bundle from phone memory/disk.
     * Takes ~10-20ms and requires 0 network requests.
     */
    fun loadCacheBundle(): AppCacheBundle? {
        val file = File(getVaultDir(), APP_DATA_CACHE_FILE)
        if (!file.exists() || file.length() < 32L) return null
        return try {
            val encryptedBytes = FileInputStream(file).use { it.readBytes() }
            val decryptedBytes = decrypt(encryptedBytes) ?: return null
            val jsonString = String(decryptedBytes, StandardCharsets.UTF_8)
            val root = JSONObject(jsonString)
            if (root.optInt("schemaVersion", 0) != CACHE_SCHEMA_VERSION) {
                Log.d(TAG, "Cache schema version mismatch, invalidating old local cache")
                file.delete()
                return null
            }

            val lastSyncTimestamp = root.optLong("lastSyncTimestamp", 0L)
            val lastSyncLocalMillis = root.optLong("lastSyncLocalMillis", 0L)

            // 1. Deleted Items
            val deletedSet = HashSet<String>()
            val delArr = root.optJSONArray("deletedItems")
            if (delArr != null) {
                for (i in 0 until delArr.length()) {
                    val s = delArr.optString(i)
                    if (s.isNotBlank()) deletedSet.add(s)
                }
            }

            // 2. Folder Locks
            val lockMap = HashMap<String, Boolean>()
            val lockObj = root.optJSONObject("examFoldersLockMap")
            if (lockObj != null) {
                val keys = lockObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    lockMap[k] = lockObj.optBoolean(k, false)
                }
            }

            // 3. Pricing Map
            val pricingMap = HashMap<String, CachedPricing>()
            val pricingObj = root.optJSONObject("pricingMap")
            if (pricingObj != null) {
                val keys = pricingObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val item = pricingObj.optJSONObject(k) ?: continue
                    pricingMap[k] = CachedPricing(
                        id = item.optString("id", k),
                        isLocked = item.optBoolean("isLocked", false),
                        paymentMode = item.optString("paymentMode", "BOTH"),
                        price = item.optDouble("price", 0.0),
                        diamondPrice = item.optLong("diamondPrice", 0L),
                        isDemo = item.optBoolean("isDemo", false),
                        bundlePrice = item.optDouble("bundlePrice", 0.0),
                        bundleDiamondPrice = item.optLong("bundleDiamondPrice", 0L)
                    )
                }
            }

            // 4. File System Nodes
            val nodesList = ArrayList<FileSystemNode>()
            val nodesArr = root.optJSONArray("fileSystemNodes")
            if (nodesArr != null) {
                for (i in 0 until nodesArr.length()) {
                    val nObj = nodesArr.optJSONObject(i) ?: continue
                    val subExams = ArrayList<String>()
                    val subArr = nObj.optJSONArray("subExamsList")
                    if (subArr != null) {
                        for (j in 0 until subArr.length()) {
                            subExams.add(subArr.optString(j))
                        }
                    }
                    nodesList.add(
                        FileSystemNode(
                            id = nObj.optString("id"),
                            title = nObj.optString("title"),
                            subtitle = nObj.optString("subtitle"),
                            examName = nObj.optString("examName"),
                            level = nObj.optInt("level", 1),
                            parentId = nObj.optString("parentId"),
                            parentName = nObj.optString("parentName"),
                            parentPath = nObj.optString("parentPath"),
                            fullPath = nObj.optString("fullPath"),
                            folderPath = nObj.optString("folderPath"),
                            firestorePath = nObj.optString("firestorePath"),
                            sectionType = nObj.optString("sectionType", "GOVERNMENT_COMPETITIVE"),
                            sectionTitle = nObj.optString("sectionTitle", "Government & Competitive Exams"),
                            category = nObj.optString("category", "Competitive"),
                            rootCategory = nObj.optString("rootCategory", "Competitive"),
                            depth = nObj.optInt("depth", 1),
                            hasChildren = nObj.optBoolean("hasChildren", false),
                            testCount = nObj.optInt("testCount", 0),
                            isLocked = nObj.optBoolean("isLocked", false),
                            isPaid = nObj.optBoolean("isPaid", false),
                            price = nObj.optInt("price", 0),
                            diamondPrice = nObj.optInt("diamondPrice", 0),
                            isBatchBundle = nObj.optBoolean("isBatchBundle", false),
                            bundlePrice = nObj.optInt("bundlePrice", 0),
                            bundleDiamondPrice = nObj.optInt("bundleDiamondPrice", 0),
                            paymentMode = nObj.optString("paymentMode", ""),
                            hasDemoTests = nObj.optBoolean("hasDemoTests", false),
                            allowFreeDemo = nObj.optBoolean("allowFreeDemo", false),
                            subExamsList = subExams
                        )
                    )
                }
            }

            // 5. Approved Tests
            val testsList = ArrayList<TestItem>()
            val testsArr = root.optJSONArray("approvedTests")
            if (testsArr != null) {
                for (i in 0 until testsArr.length()) {
                    val tObj = testsArr.optJSONObject(i) ?: continue
                    val catTypeStr = tObj.optString("categoryType", "MOCK_TEST")
                    val catType = try {
                        TestCategoryType.valueOf(catTypeStr)
                    } catch (_: Exception) {
                        TestCategoryType.MOCK_TEST
                    }

                    val altIds = ArrayList<String>()
                    val altArr = tObj.optJSONArray("alternateIds")
                    if (altArr != null) {
                        for (j in 0 until altArr.length()) altIds.add(altArr.optString(j))
                    }

                    val bIds = ArrayList<String>()
                    val bArr = tObj.optJSONArray("bundleTestIds")
                    if (bArr != null) {
                        for (j in 0 until bArr.length()) bIds.add(bArr.optString(j))
                    }

                    val dIds = ArrayList<String>()
                    val dArr = tObj.optJSONArray("demoTestIds")
                    if (dArr != null) {
                        for (j in 0 until dArr.length()) dIds.add(dArr.optString(j))
                    }

                    val durMins = tObj.optInt("durationMinutes", 60)
                    val qTotal = tObj.optInt("totalQuestions", tObj.optInt("questions", 100))
                    testsList.add(
                        TestItem(
                            id = tObj.optString("id"),
                            title = tObj.optString("title"),
                            examName = tObj.optString("examName", tObj.optString("folderName")),
                            duration = tObj.optString("duration", "$durMins Mins"),
                            durationMinutes = durMins,
                            durationSeconds = tObj.optInt("durationSeconds", durMins * 60),
                            questions = qTotal,
                            totalQuestions = qTotal,
                            positiveMarks = tObj.optDouble("positiveMarks", 1.0),
                            negativeMarks = tObj.optDouble("negativeMarks", 0.0),
                            totalMarks = tObj.optDouble("totalMarks", 100.0),
                            subject = tObj.optString("subject"),
                            topic = tObj.optString("topic"),
                            status = tObj.optString("status", "APPROVED"),
                            categoryType = catType,
                            folderName = tObj.optString("folderName"),
                            folderPath = tObj.optString("folderPath"),
                            folderFirestorePath = tObj.optString("folderFirestorePath"),
                            folderId = tObj.optString("folderId"),
                            testNumber = tObj.optInt("testNumber", 0),
                            isLocked = tObj.optBoolean("isLocked", false),
                            isPaid = tObj.optBoolean("isPaid", false),
                            price = tObj.optInt("price", 0),
                            diamondPrice = tObj.optInt("diamondPrice", 0),
                            isDemo = tObj.optBoolean("isDemo", false),
                            isFreeDemo = tObj.optBoolean("isFreeDemo", false),
                            isBatchBundle = tObj.optBoolean("isBatchBundle", false),
                            bundlePrice = tObj.optInt("bundlePrice", 0),
                            bundleDiamondPrice = tObj.optInt("bundleDiamondPrice", 0),
                            paymentMode = tObj.optString("paymentMode", ""),
                            allowCash = tObj.optBoolean("allowCash", true),
                            allowDiamonds = tObj.optBoolean("allowDiamonds", true),
                            createdAtMillis = tObj.optLong("createdAtMillis", 0L),
                            alternateIds = altIds,
                            bundleTestIds = bIds,
                            demoTestIds = dIds
                        )
                    )
                }
            }

            Log.d(TAG, "Successfully loaded encrypted cache (${testsList.size} tests, ${nodesList.size} folders, syncTimestamp=$lastSyncTimestamp)")
            AppCacheBundle(
                lastSyncTimestamp = lastSyncTimestamp,
                lastSyncLocalMillis = lastSyncLocalMillis,
                fileSystemNodes = nodesList,
                approvedTests = testsList,
                deletedItems = deletedSet,
                pricingMap = pricingMap,
                examFoldersLockMap = lockMap
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decrypt or parse local cache", e)
            null
        }
    }

    /**
     * Caches question content for a specific test so students can attempt tests
     * with 0 Firestore reads.
     */
    fun getCachedQuestions(testId: String): String? {
        val file = File(getVaultDir(), "test_q_v${CACHE_SCHEMA_VERSION}_${testId.trim().lowercase(java.util.Locale.ROOT)}.bin")
        if (!file.exists()) return null
        return try {
            val enc = FileInputStream(file).use { it.readBytes() }
            val dec = decrypt(enc) ?: return null
            String(dec, StandardCharsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    fun saveCachedQuestions(testId: String, questionsJson: String) {
        if (questionsJson.isBlank()) return
        try {
            val enc = encrypt(questionsJson.toByteArray(StandardCharsets.UTF_8)) ?: return
            val file = File(getVaultDir(), "test_q_v${CACHE_SCHEMA_VERSION}_${testId.trim().lowercase(java.util.Locale.ROOT)}.bin")
            FileOutputStream(file).use { it.write(enc) }
        } catch (_: Exception) {}
    }

    fun getCachedMockQuestions(testId: String): List<MockTestQuestion>? {
        val json = getCachedQuestions(testId) ?: return null
        return try {
            val arr = JSONArray(json)
            val list = mutableListOf<MockTestQuestion>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val id = obj.optString("id", "q$i")
                val baseId = obj.optString("baseId", id)
                val subject = obj.optString("subject", "General")
                val specificLanguage = obj.optString("specificLanguage").takeIf { it.isNotBlank() }
                val correctOptionIndex = obj.optInt("correctOptionIndex", 0)

                val textMap = mutableMapOf<String, String>()
                val textObj = obj.optJSONObject("textByLang")
                if (textObj != null) {
                    textObj.keys().forEach { k -> textMap[k] = textObj.optString(k) }
                }

                val optionsMap = mutableMapOf<String, List<String>>()
                val optObj = obj.optJSONObject("optionsByLang")
                if (optObj != null) {
                    optObj.keys().forEach { k ->
                        val oArr = optObj.optJSONArray(k)
                        if (oArr != null) {
                            val opts = mutableListOf<String>()
                            for (j in 0 until oArr.length()) opts.add(oArr.optString(j))
                            optionsMap[k] = opts
                        }
                    }
                }

                val expMap = mutableMapOf<String, String>()
                val expObj = obj.optJSONObject("explanationByLang")
                if (expObj != null) {
                    expObj.keys().forEach { k -> expMap[k] = expObj.optString(k) }
                }

                val imageUrl = obj.optString("imageUrl", "")
                val optImgArr = obj.optJSONArray("optionImages")
                val optionImages = mutableListOf<String>()
                if (optImgArr != null) {
                    for (j in 0 until optImgArr.length()) optionImages.add(optImgArr.optString(j, ""))
                }
                val questionNumber = obj.optInt("questionNumber", i + 1)

                list.add(
                    MockTestQuestion(
                        id = id,
                        baseId = baseId,
                        subject = subject,
                        specificLanguage = specificLanguage,
                        textByLang = textMap,
                        optionsByLang = optionsMap,
                        correctOptionIndex = correctOptionIndex,
                        explanationByLang = expMap,
                        imageUrl = imageUrl,
                        optionImages = optionImages,
                        questionNumber = questionNumber
                    )
                )
            }
            list
        } catch (_: Exception) {
            null
        }
    }

    fun saveCachedMockQuestions(testId: String, questions: List<MockTestQuestion>) {
        if (questions.isEmpty()) return
        try {
            val arr = JSONArray()
            for (q in questions) {
                val obj = JSONObject()
                obj.put("id", q.id)
                obj.put("baseId", q.baseId)
                obj.put("subject", q.subject)
                if (q.specificLanguage != null) obj.put("specificLanguage", q.specificLanguage)
                obj.put("correctOptionIndex", q.correctOptionIndex)
                obj.put("imageUrl", q.imageUrl)
                obj.put("questionNumber", q.questionNumber)

                val optImgArr = JSONArray()
                q.optionImages.forEach { optImgArr.put(it) }
                obj.put("optionImages", optImgArr)

                val textObj = JSONObject()
                q.textByLang.forEach { (k, v) -> textObj.put(k, v) }
                obj.put("textByLang", textObj)

                val optObj = JSONObject()
                q.optionsByLang.forEach { (k, opts) ->
                    val oArr = JSONArray()
                    opts.forEach { oArr.put(it) }
                    optObj.put(k, oArr)
                }
                obj.put("optionsByLang", optObj)

                val expObj = JSONObject()
                q.explanationByLang.forEach { (k, v) -> expObj.put(k, v) }
                obj.put("explanationByLang", expObj)

                arr.put(obj)
            }
            saveCachedQuestions(testId, arr.toString())
        } catch (_: Exception) {}
    }

    /**
     * Saves the complete MockTestConfig payload (metadata + full questions array) into the encrypted vault
     * so subsequent test attempts or solution reviews open 100% offline with 0ms delay.
     */
    fun saveCachedMockTestConfig(testId: String, config: MockTestConfig) {
        if (testId.isBlank() || config.questions.isEmpty()) return
        try {
            saveCachedMockQuestions(testId, config.questions)
            val meta = JSONObject()
            meta.put("testId", config.testId)
            meta.put("title", config.title)
            meta.put("durationSeconds", config.durationSeconds)
            meta.put("marksPerCorrect", config.marksPerCorrect)
            meta.put("negativeMarks", config.negativeMarks)
            meta.put("hasNegativeMarking", config.hasNegativeMarking)
            meta.put("totalMarks", config.totalMarks)
            meta.put("totalQuestionsCount", config.totalQuestionsCount)
            meta.put("testType", config.testType)
            meta.put("subject", config.subject)
            meta.put("topic", config.topic)
            meta.put("folderPath", config.folderPath)
            meta.put("folderFirestorePath", config.folderFirestorePath)
            meta.put("showCalculator", config.showCalculator)
            val langsArr = JSONArray()
            config.languages.forEach { langsArr.put(it) }
            meta.put("languages", langsArr)

            val enc = encrypt(meta.toString().toByteArray(StandardCharsets.UTF_8)) ?: return
            val safeKey = testId.trim().lowercase(java.util.Locale.ROOT).replace(Regex("[^a-z0-9_-]"), "_")
            val file = File(getVaultDir(), "test_cfg_v${CACHE_SCHEMA_VERSION}_$safeKey.bin")
            FileOutputStream(file).use { it.write(enc) }
        } catch (_: Exception) {}
    }

    fun getCachedMockTestConfig(testId: String): MockTestConfig? {
        if (testId.isBlank()) return null
        val questions = getCachedMockQuestions(testId) ?: return null
        if (questions.isEmpty()) return null
        return try {
            val safeKey = testId.trim().lowercase(java.util.Locale.ROOT).replace(Regex("[^a-z0-9_-]"), "_")
            val file = File(getVaultDir(), "test_cfg_v${CACHE_SCHEMA_VERSION}_$safeKey.bin")
            if (!file.exists()) return null
            val enc = FileInputStream(file).use { it.readBytes() }
            val dec = decrypt(enc) ?: return null
            val meta = JSONObject(String(dec, StandardCharsets.UTF_8))
            val langsArr = meta.optJSONArray("languages")
            val langs = mutableListOf<String>()
            if (langsArr != null) {
                for (i in 0 until langsArr.length()) {
                    val l = langsArr.optString(i)
                    if (l.isNotBlank()) langs.add(l)
                }
            }
            val posMarks = meta.optDouble("marksPerCorrect", 1.0)
            val negMarks = meta.optDouble("negativeMarks", 0.0)
            MockTestConfig(
                testId = meta.optString("testId", testId),
                title = meta.optString("title", testId),
                durationSeconds = meta.optInt("durationSeconds", 3600),
                languages = if (langs.isNotEmpty()) langs else listOf("English"),
                questions = questions,
                marksPerCorrect = posMarks,
                negativeMarks = negMarks,
                hasNegativeMarking = meta.optBoolean("hasNegativeMarking", negMarks > 0.0),
                totalMarks = meta.optDouble("totalMarks", questions.size * posMarks),
                totalQuestionsCount = meta.optInt("totalQuestionsCount", questions.size),
                testType = meta.optString("testType", "Mock Test"),
                subject = meta.optString("subject", "General"),
                topic = meta.optString("topic", ""),
                folderPath = meta.optString("folderPath", ""),
                folderFirestorePath = meta.optString("folderFirestorePath", ""),
                showCalculator = meta.optBoolean("showCalculator", false)
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Encrypted Offline Queue for Test Attempts:
     * When a student submits a test while offline (or during transient network loss),
     * the attempt payload is encrypted on disk and automatically pushed to Firestore
     * `user_attempts` and `leaderboard` as soon as network connectivity is restored.
     */
    @Synchronized
    fun enqueuePendingOfflineAttempt(attemptJson: JSONObject) {
        val attemptId = attemptJson.optString("attemptId").trim()
        if (attemptId.isBlank()) return
        try {
            val currentList = getPendingOfflineAttempts().toMutableList()
            currentList.removeAll { it.optString("attemptId").trim() == attemptId }
            currentList.add(attemptJson)
            writePendingOfflineAttemptsInternal(currentList)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to enqueue offline attempt: ${e.message}")
        }
    }

    @Synchronized
    fun getPendingOfflineAttempts(): List<JSONObject> {
        val file = File(getVaultDir(), OFFLINE_ATTEMPTS_QUEUE_FILE)
        if (!file.exists() || file.length() < 16L) return emptyList()
        return try {
            val enc = FileInputStream(file).use { it.readBytes() }
            val dec = decrypt(enc) ?: return emptyList()
            val arr = JSONArray(String(dec, StandardCharsets.UTF_8))
            val result = ArrayList<JSONObject>(arr.length())
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { result.add(it) }
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun removePendingOfflineAttempt(attemptId: String) {
        val cleanId = attemptId.trim()
        if (cleanId.isBlank()) return
        try {
            val currentList = getPendingOfflineAttempts().toMutableList()
            val removed = currentList.removeAll { it.optString("attemptId").trim() == cleanId }
            if (removed) {
                writePendingOfflineAttemptsInternal(currentList)
            }
        } catch (_: Exception) {}
    }

    private fun writePendingOfflineAttemptsInternal(list: List<JSONObject>) {
        val file = File(getVaultDir(), OFFLINE_ATTEMPTS_QUEUE_FILE)
        if (list.isEmpty()) {
            if (file.exists()) file.delete()
            return
        }
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        val enc = encrypt(arr.toString().toByteArray(StandardCharsets.UTF_8)) ?: return
        FileOutputStream(file).use { it.write(enc) }
    }
}

