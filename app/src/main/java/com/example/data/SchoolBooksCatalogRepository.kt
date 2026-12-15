package com.example.data

import android.content.Context
import android.util.Log
import com.example.ui.screens.TestItem
import org.json.JSONObject
import java.util.Locale

data class SchoolChapterItem(
    val chapterId: String,
    val number: Int,
    val isPoem: Boolean,
    val unitLabel: String,
    val title: String,
    val enTitle: String,
    val hiTitle: String,
    val enPdfAsset: String,
    val hiPdfAsset: String,
    val enPages: Int,
    val hiPages: Int
)

data class SchoolBookItem(
    val bookId: String,
    val slug: String,
    val title: String,
    val englishTitle: String,
    val subject: String,
    val coverAsset: String,
    val mediumMode: String,
    val chapterCount: Int,
    val chapters: List<SchoolChapterItem>
)

data class SchoolSubjectGroup(
    val subjectKey: String,
    val subjectHeader: String,
    val books: List<SchoolBookItem>
)

data class SchoolClassCatalog(
    val classNumber: Int,
    val classTitle: String,
    val bookCount: Int,
    val subjectGroups: List<SchoolSubjectGroup>
)

/**
 * Loads `assets/vault_media/school_books_catalog.json` once into RAM and resolves
 * bundled NCERT book covers, dual-medium PDF notes, and live chapter MCQ tests.
 */
object SchoolBooksCatalogRepository {
    private const val TAG = "SchoolBooksCatalog"
    private const val CATALOG_ASSET_PATH = "vault_media/school_books_catalog.json"

    @Volatile
    private var cachedClasses: Map<Int, SchoolClassCatalog>? = null

    fun parseClassNumber(rawName: String?): Int? {
        if (rawName.isNullOrBlank()) return null
        val match = Regex("""^Class\s+(\d{1,2})$""", RegexOption.IGNORE_CASE).find(rawName.trim())
            ?: Regex("""^school_class_(\d{1,2})$""", RegexOption.IGNORE_CASE).find(rawName.trim())
            ?: return null
        val num = match.groupValues[1].toIntOrNull() ?: return null
        return num.takeIf { it in 6..12 }
    }

    fun getCachedClassCatalog(classNumber: Int): SchoolClassCatalog? {
        return cachedClasses?.get(classNumber)
    }

    fun getClassCatalog(context: Context, classNumber: Int): SchoolClassCatalog? {
        val map = loadAllSync(context)
        return map[classNumber]
    }

    fun loadAllSync(context: Context): Map<Int, SchoolClassCatalog> {
        cachedClasses?.let { return it }
        synchronized(this) {
            cachedClasses?.let { return it }
            return try {
                val jsonText = context.applicationContext.assets.open(CATALOG_ASSET_PATH)
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
                val parsed = parseCatalog(JSONObject(jsonText))
                cachedClasses = parsed
                parsed
            } catch (t: Throwable) {
                Log.e(TAG, "Failed loading $CATALOG_ASSET_PATH: ${t.message}", t)
                emptyMap()
            }
        }
    }

    fun getTestsByChapterForBook(
        classNumber: Int,
        book: SchoolBookItem,
        allCachedTests: List<TestItem> = FolderStructureSyncService.cachedApprovedTestItems.value
    ): Map<String, List<TestItem>> {
        if (allCachedTests.isEmpty() || book.chapters.isEmpty()) return emptyMap()
        val cleanBookId = book.bookId.lowercase(Locale.ROOT)
        val cleanBookSlug = book.slug.lowercase(Locale.ROOT)
        val cleanBookEngTitle = book.englishTitle.lowercase(Locale.ROOT)
        val classExamTag = "class $classNumber"

        val chapterEntries = book.chapters.map { ch ->
            ch to Triple(
                ch.chapterId.lowercase(Locale.ROOT),
                Regex("""(?:^|[_\s-])ch(?:apter)?\s*0?${ch.number}(?:$|[_\s-])""", RegexOption.IGNORE_CASE),
                ch.number
            )
        }
        val grouped = LinkedHashMap<String, MutableList<TestItem>>(book.chapters.size)

        for (test in allCachedTests) {
            if (test.isPdf || test.type.equals(LocalModeConfig.NOTE_TYPE, ignoreCase = true)) continue
            val fid = test.folderId.trim().lowercase(Locale.ROOT)
            val tid = test.id.trim().lowercase(Locale.ROOT)
            val fPath = test.folderPath.trim().lowercase(Locale.ROOT)
            val exam = test.examName.trim().lowercase(Locale.ROOT)
            val matchesBook = (exam == classExamTag || fPath.contains(classExamTag)) &&
                (fid.contains(cleanBookSlug) || fPath.contains(cleanBookSlug) || fPath.contains(cleanBookEngTitle) || fid == cleanBookId)

            for ((chapter, meta) in chapterEntries) {
                val (cleanChapterId, chTokenRegex, chNum) = meta
                val belongs = when {
                    fid == cleanChapterId || fid == "${cleanChapterId}_tests" -> true
                    tid.startsWith("${cleanChapterId}_") -> true
                    matchesBook && (chTokenRegex.containsMatchIn(test.title) || chTokenRegex.containsMatchIn(tid) || test.testNumber == chNum) -> true
                    else -> false
                }
                if (belongs) {
                    grouped.getOrPut(chapter.chapterId) { mutableListOf() }.add(test)
                }
            }
        }
        return grouped
    }

    fun getTestsForChapter(
        classNumber: Int,
        book: SchoolBookItem,
        chapter: SchoolChapterItem,
        allCachedTests: List<TestItem> = FolderStructureSyncService.cachedApprovedTestItems.value
    ): List<TestItem> {
        if (allCachedTests.isEmpty()) return emptyList()
        val cleanChapterId = chapter.chapterId.lowercase(Locale.ROOT)
        val cleanBookId = book.bookId.lowercase(Locale.ROOT)
        val cleanBookSlug = book.slug.lowercase(Locale.ROOT)
        val classExamTag = "class $classNumber"
        val chTokenRegex = Regex("""(?:^|[_\s-])ch(?:apter)?\s*0?${chapter.number}(?:$|[_\s-])""", RegexOption.IGNORE_CASE)

        return allCachedTests.filter { test ->
            if (test.isPdf || test.type.equals(LocalModeConfig.NOTE_TYPE, ignoreCase = true)) {
                return@filter false
            }
            val fid = test.folderId.trim().lowercase(Locale.ROOT)
            val tid = test.id.trim().lowercase(Locale.ROOT)
            val fPath = test.folderPath.trim().lowercase(Locale.ROOT)
            val exam = test.examName.trim().lowercase(Locale.ROOT)

            when {
                fid == cleanChapterId || fid == "${cleanChapterId}_tests" -> true
                tid.startsWith("${cleanChapterId}_") -> true
                (exam == classExamTag || fPath.contains(classExamTag)) &&
                    (fid.contains(cleanBookSlug) || fPath.contains(cleanBookSlug) || fPath.contains(book.englishTitle.lowercase(Locale.ROOT)) || fid == cleanBookId) &&
                    (chTokenRegex.containsMatchIn(test.title) || chTokenRegex.containsMatchIn(tid) || test.testNumber == chapter.number) -> true
                else -> false
            }
        }
    }

    private fun parseCatalog(root: JSONObject): Map<Int, SchoolClassCatalog> {
        val result = LinkedHashMap<Int, SchoolClassCatalog>()
        val classesArr = root.optJSONArray("classes") ?: return result
        for (i in 0 until classesArr.length()) {
            val clsObj = classesArr.optJSONObject(i) ?: continue
            val classNumber = clsObj.optInt("classNumber", 0)
            if (classNumber !in 6..12) continue

            val groupsArr = clsObj.optJSONArray("subjectGroups")
            val subjectGroups = ArrayList<SchoolSubjectGroup>()
            if (groupsArr != null) {
                for (g in 0 until groupsArr.length()) {
                    val grpObj = groupsArr.optJSONObject(g) ?: continue
                    val booksArr = grpObj.optJSONArray("books")
                    val books = ArrayList<SchoolBookItem>()
                    if (booksArr != null) {
                        for (b in 0 until booksArr.length()) {
                            val bObj = booksArr.optJSONObject(b) ?: continue
                            val chArr = bObj.optJSONArray("chapters")
                            val chapters = ArrayList<SchoolChapterItem>()
                            if (chArr != null) {
                                for (c in 0 until chArr.length()) {
                                    val cObj = chArr.optJSONObject(c) ?: continue
                                    chapters.add(
                                        SchoolChapterItem(
                                            chapterId = cObj.optString("chapterId"),
                                            number = cObj.optInt("number", c + 1),
                                            isPoem = cObj.optBoolean("isPoem", false),
                                            unitLabel = cObj.optString("unitLabel", "Unit ${c + 1}"),
                                            title = cObj.optString("title"),
                                            enTitle = cObj.optString("enTitle"),
                                            hiTitle = cObj.optString("hiTitle"),
                                            enPdfAsset = cObj.optString("enPdfAsset"),
                                            hiPdfAsset = cObj.optString("hiPdfAsset"),
                                            enPages = cObj.optInt("enPages", 1),
                                            hiPages = cObj.optInt("hiPages", 1)
                                        )
                                    )
                                }
                            }
                            books.add(
                                SchoolBookItem(
                                    bookId = bObj.optString("bookId"),
                                    slug = bObj.optString("slug"),
                                    title = bObj.optString("title"),
                                    englishTitle = bObj.optString("englishTitle"),
                                    subject = bObj.optString("subject"),
                                    coverAsset = bObj.optString("coverAsset"),
                                    mediumMode = bObj.optString("mediumMode", "BOTH"),
                                    chapterCount = bObj.optInt("chapterCount", chapters.size),
                                    chapters = chapters
                                )
                            )
                        }
                    }
                    subjectGroups.add(
                        SchoolSubjectGroup(
                            subjectKey = grpObj.optString("subjectKey"),
                            subjectHeader = grpObj.optString("subjectHeader"),
                            books = books
                        )
                    )
                }
            }

            result[classNumber] = SchoolClassCatalog(
                classNumber = classNumber,
                classTitle = clsObj.optString("classTitle", "Class $classNumber"),
                bookCount = clsObj.optInt("bookCount", subjectGroups.sumOf { it.books.size }),
                subjectGroups = subjectGroups
            )
        }
        return result
    }
}
