package com.example.data

import android.content.Context
import android.util.Log
import com.example.ui.screens.TestCategoryType
import com.example.ui.screens.TestItem
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Loads the encrypted APK catalog (`assets/vault/catalog_index.bin`) into RAM on startup.
 * Stores only folder nodes and lightweight test/note metadata (zero heavy question payloads at boot).
 */
object LocalVaultCatalogLoader {
    private const val TAG = "LocalVaultCatalog"

    data class VaultCatalogBundle(
        val examCategories: List<ExamCategory>,
        val subjectCategories: List<SubjectCategory>,
        val schoolClasses: List<ExamCategory>,
        val skillsCategories: List<ExamCategory>,
        val collegeDegrees: List<ExamCategory>,
        val nodes: List<FileSystemNode>,
        val tests: List<TestItem>,
        val pricingMap: Map<String, LocalEncryptedCacheManager.CachedPricing>,
        val assetPathById: Map<String, String>
    )

    @Volatile
    private var cachedBundle: VaultCatalogBundle? = null
    private val assetPathLookup = ConcurrentHashMap<String, String>()

    fun getCachedBundle(): VaultCatalogBundle? = cachedBundle

    fun resolveAssetPath(idOrTitle: String): String? {
        val clean = idOrTitle.trim()
        if (clean.isEmpty()) return null
        return assetPathLookup[clean] ?: assetPathLookup[clean.lowercase(Locale.ROOT)]
    }

    fun loadSync(context: Context): VaultCatalogBundle? {
        cachedBundle?.let { return it }
        synchronized(this) {
            cachedBundle?.let { return it }
            return try {
                val jsonText = LocalVaultCrypto.readAssetUtf8(
                    context.applicationContext,
                    LocalModeConfig.CATALOG_INDEX_ASSET
                ) ?: return null
                val root = JSONObject(jsonText)
                val bundle = parseCatalogJson(root)
                assetPathLookup.clear()
                assetPathLookup.putAll(bundle.assetPathById)
                cachedBundle = bundle
                FolderStructureSyncService.updateCachedTests(bundle.tests)
                Log.i(TAG, "Loaded local vault catalog: ${bundle.nodes.size} nodes, ${bundle.tests.size} tests/notes")
                bundle
            } catch (t: Throwable) {
                Log.e(TAG, "Failed loading local catalog_index.bin: ${t.message}", t)
                null
            }
        }
    }

    private fun parseCatalogJson(root: JSONObject): VaultCatalogBundle {
        val examCategories = parseExamCategoryArray(root.optJSONArray("examCategories"))
        val subjectCategories = parseSubjectCategoryArray(root.optJSONArray("subjectCategories"))

        val schoolClassNames = root.optJSONArray("schoolClasses")?.let { arr ->
            List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
        } ?: (6..12).map { "Class $it" }

        val schoolClasses = schoolClassNames.mapIndexed { idx, name ->
            val grade = name.filter { it.isDigit() }.toIntOrNull() ?: (6 + idx)
            ExamCategory(
                id = "school_class_$grade",
                name = name,
                subtitle = "CBSE & PSEB • Chapters & Notes",
                iconType = "school",
                questionCount = 70,
                timeMinutes = 45
            )
        }

        val skillsCategories = parseExamCategoryArray(
            root.optJSONArray("skillsCategories"),
            defaultQuestionCount = 20,
            defaultTimeMinutes = 15
        )
        val collegeDegrees = parseExamCategoryArray(
            root.optJSONArray("collegeDegrees"),
            defaultQuestionCount = 500,
            defaultTimeMinutes = 60
        )

        val nodes = parseNodesArray(root.optJSONArray("nodes"))
        val assetMap = HashMap<String, String>()
        val pricingMap = LinkedHashMap<String, LocalEncryptedCacheManager.CachedPricing>()
        val tests = parseTestsArray(root.optJSONArray("tests"), assetMap, pricingMap)

        nodes.forEach { n ->
            if (n.isPaid || n.isLocked || n.price > 0 || n.diamondPrice > 0) {
                pricingMap[n.id] = LocalEncryptedCacheManager.CachedPricing(
                    id = n.id,
                    isLocked = n.isLocked,
                    paymentMode = n.resolvedPaymentMode,
                    price = n.price.toDouble(),
                    diamondPrice = n.diamondPrice.toLong(),
                    isDemo = n.allowFreeDemo,
                    bundlePrice = n.bundlePrice.toDouble(),
                    bundleDiamondPrice = n.bundleDiamondPrice.toLong()
                )
            }
        }

        return VaultCatalogBundle(
            examCategories = examCategories,
            subjectCategories = subjectCategories,
            schoolClasses = schoolClasses,
            skillsCategories = skillsCategories,
            collegeDegrees = collegeDegrees,
            nodes = nodes,
            tests = tests,
            pricingMap = pricingMap,
            assetPathById = assetMap
        )
    }

    private fun parseExamCategoryArray(
        arr: JSONArray?,
        defaultQuestionCount: Int = 100,
        defaultTimeMinutes: Int = 90
    ): List<ExamCategory> {
        if (arr == null) return emptyList()
        val out = ArrayList<ExamCategory>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id").trim()
            val name = o.optString("name").trim()
            if (id.isEmpty() || name.isEmpty()) continue
            out.add(
                ExamCategory(
                    id = id,
                    name = name,
                    subtitle = o.optString("subtitle", ""),
                    iconType = o.optString("iconType", "shield"),
                    questionCount = o.optInt("questionCount", defaultQuestionCount),
                    timeMinutes = o.optInt("timeMinutes", defaultTimeMinutes)
                )
            )
        }
        return out
    }

    private fun parseSubjectCategoryArray(arr: JSONArray?): List<SubjectCategory> {
        if (arr == null) return emptyList()
        val out = ArrayList<SubjectCategory>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id").trim()
            val name = o.optString("name").trim()
            if (id.isEmpty() || name.isEmpty()) continue
            out.add(
                SubjectCategory(
                    id = id,
                    name = name,
                    iconType = o.optString("iconType", "book"),
                    topicCount = o.optInt("topicCount", 12),
                    studiedMinutes = o.optInt("studiedMinutes", 30)
                )
            )
        }
        return out
    }

    private fun parseNodesArray(arr: JSONArray?): List<FileSystemNode> {
        if (arr == null) return emptyList()
        val out = ArrayList<FileSystemNode>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id").trim()
            val title = o.optString("title").trim()
            if (id.isEmpty() || title.isEmpty()) continue
            val fullPath = o.optString("fullPath", o.optString("folderPath", ""))
            val segs = o.optJSONArray("pathSegments")?.let { a ->
                List(a.length()) { idx -> a.optString(idx) }.filter { it.isNotBlank() }
            } ?: fullPath.split("/").map { it.trim() }.filter { it.isNotEmpty() }
            val subNames = o.optJSONArray("subfolderNames")?.let { a ->
                List(a.length()) { idx -> a.optString(idx) }.filter { it.isNotBlank() }
            } ?: emptyList()
            val demoIds = o.optJSONArray("demoTestIds")?.let { a ->
                List(a.length()) { idx -> a.optString(idx) }.filter { it.isNotBlank() }
            } ?: emptyList()
            val level = o.optInt("level", 2)
            out.add(
                FileSystemNode(
                    id = id,
                    category = o.optString("category", "Competitive"),
                    title = title,
                    subtitle = o.optString("subtitle", ""),
                    examName = o.optString("examName", title),
                    level = level,
                    parentId = o.optString("parentId", ""),
                    subExamsList = subNames,
                    iconType = o.optString("iconType", "shield"),
                    iconName = o.optString("iconType", "shield"),
                    badgeText = o.optString("badgeText", ""),
                    sortOrder = o.optInt("sortOrder", i + 1),
                    folderPath = fullPath,
                    fullPath = fullPath,
                    parentPath = o.optString("parentPath", ""),
                    parentName = o.optString("parentName", ""),
                    sectionType = o.optString("sectionType", "GOVERNMENT_COMPETITIVE"),
                    sectionTitle = o.optString("sectionTitle", o.optString("category", "Competitive")),
                    rootCategory = o.optString("rootCategory", o.optString("category", "Competitive")),
                    depth = o.optInt("depth", level),
                    pathSegments = segs,
                    hasChildren = o.optBoolean("hasChildren", subNames.isNotEmpty()),
                    subfolderNames = subNames,
                    status = o.optString("status", "ACTIVE"),
                    isLocked = o.optBoolean("isLocked", false),
                    isPaid = o.optBoolean("isPaid", false),
                    price = o.optInt("price", 0),
                    diamondPrice = o.optInt("diamondPrice", 0),
                    hasDemoTests = o.optBoolean("hasDemoTests", false),
                    allowFreeDemo = o.optBoolean("allowFreeDemo", false),
                    demoTestIds = demoIds,
                    bundlePrice = o.optInt("bundlePrice", o.optInt("price", 0)),
                    bundleDiamondPrice = o.optInt("bundleDiamondPrice", o.optInt("diamondPrice", 0)),
                    paymentMode = o.optString("paymentMode", "BOTH")
                )
            )
        }
        return out
    }

    private fun parseTestsArray(
        arr: JSONArray?,
        assetMap: MutableMap<String, String>,
        pricingMap: MutableMap<String, LocalEncryptedCacheManager.CachedPricing>
    ): List<TestItem> {
        if (arr == null) return emptyList()
        val out = ArrayList<TestItem>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id").trim()
            val title = o.optString("title").trim()
            if (id.isEmpty() || title.isEmpty()) continue
            val assetPath = o.optString("assetPath", "").trim()
            if (assetPath.isNotEmpty()) {
                assetMap[id] = assetPath
                assetMap[id.lowercase(Locale.ROOT)] = assetPath
                assetMap[title.lowercase(Locale.ROOT)] = assetPath
            }
            val typeStr = o.optString("type", "Mock Test")
            val pdfUrl = o.optString("pdfUrl", "")
            val catStr = o.optString("categoryType", "MOCK_TEST")
            val categoryType = try {
                TestCategoryType.valueOf(catStr)
            } catch (_: Exception) {
                when {
                    typeStr.equals(LocalModeConfig.NOTE_TYPE, ignoreCase = true) -> TestCategoryType.CUSTOM_FOLDER
                    typeStr.equals("PYQ", ignoreCase = true) -> TestCategoryType.PYQ
                    catStr.contains("PRACTICE", ignoreCase = true) -> TestCategoryType.PRACTICE_TEST
                    else -> TestCategoryType.MOCK_TEST
                }
            }
            val durMins = o.optInt("durationMinutes", 60).coerceAtLeast(1)
            val qCount = o.optInt("questions", 10).coerceAtLeast(1)
            val posMarks = o.optDouble("positiveMarks", 1.0)
            val negMarks = o.optDouble("negativeMarks", 0.0)
            val isDemo = o.optBoolean("isDemo", false) || o.optBoolean("isFreeDemo", false)
            val isPaid = !isDemo && o.optBoolean("isPaid", false)
            val price = if (isDemo) 0 else o.optInt("price", 0)
            val dPrice = if (isDemo) 0 else o.optInt("diamondPrice", 0)
            val bPrice = if (isDemo) 0 else o.optInt("bundlePrice", price)
            val bDPrice = if (isDemo) 0 else o.optInt("bundleDiamondPrice", dPrice)

            val item = TestItem(
                id = id,
                title = title,
                duration = o.optString("duration", "$durMins mins"),
                durationMinutes = durMins,
                questions = qCount,
                totalQuestions = o.optInt("totalQuestions", qCount),
                examName = o.optString("examName", ""),
                status = "APPROVED",
                isLocked = !isDemo && o.optBoolean("isLocked", isPaid),
                type = typeStr,
                subject = o.optString("subject", ""),
                topic = o.optString("topic", ""),
                year = o.optString("year", ""),
                positiveMarks = posMarks,
                negativeMarks = negMarks,
                totalMarks = o.optDouble("totalMarks", qCount * posMarks),
                categoryType = categoryType,
                folderPath = o.optString("folderPath", ""),
                folderId = o.optString("folderId", ""),
                batch = o.optString("batch", ""),
                pyqBadge = o.optString("pyqBadge", "").ifBlank { null },
                testNumber = i + 1,
                isPaid = isPaid,
                isFree = !isPaid,
                price = price,
                diamondPrice = dPrice,
                isDemo = isDemo,
                isFreeDemo = isDemo,
                isBatchBundle = o.optBoolean("isBatchBundle", false),
                bundlePrice = bPrice,
                bundleDiamondPrice = bDPrice,
                paymentMode = o.optString("paymentMode", if (isPaid) "BOTH" else "FREE"),
                allowCash = o.optBoolean("allowCash", true),
                allowDiamonds = o.optBoolean("allowDiamonds", true),
                pdfUrl = pdfUrl,
                isPdf = o.optBoolean("isPdf", pdfUrl.isNotBlank() || typeStr.equals(LocalModeConfig.NOTE_TYPE, true))
            )
            out.add(item)
            if (isPaid || item.isLocked || price > 0 || dPrice > 0) {
                pricingMap[id] = LocalEncryptedCacheManager.CachedPricing(
                    id = id,
                    isLocked = item.isLocked,
                    paymentMode = item.paymentMode,
                    price = price.toDouble(),
                    diamondPrice = dPrice.toLong(),
                    isDemo = isDemo,
                    bundlePrice = bPrice.toDouble(),
                    bundleDiamondPrice = bDPrice.toLong()
                )
            }
        }
        return out
    }
}
