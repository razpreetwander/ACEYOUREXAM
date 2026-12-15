package com.example.ui.screens.pdf

import java.io.File

data class PdfPageLinkRect(
    val leftFraction: Float,
    val topFraction: Float,
    val rightFraction: Float,
    val bottomFraction: Float,
    val uri: String
)

/**
 * Extracts clickable `/Subtype /Link` URI annotations from each PDF `/Page` object in normalized
 * `[0..1, 0..1]` top-left coordinates so rendered bitmaps inside `PdfViewerDialog` support tapping
 * embedded links (such as Instagram and YouTube buttons).
 */
object PdfLinkExtractor {

    private val OBJ_REGEX = Regex("""(\d+)\s+\d+\s+obj\b(.*?)\bendobj""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val PAGE_TYPE_REGEX = Regex("""/Type\s*/Page\b(?!s)""")
    private val KIDS_REGEX = Regex("""/Kids\s*\[(.*?)]""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val MEDIA_BOX_REGEX = Regex("""/MediaBox\s*\[\s*([-\d.]+)\s+([-\d.]+)\s+([-\d.]+)\s+([-\d.]+)\s*]""")
    private val ANNOTS_REGEX = Regex("""/Annots\s*\[(.*?)]""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val REF_REGEX = Regex("""(\d+)\s+\d+\s+R""")
    private val RECT_REGEX = Regex("""/Rect\s*\[\s*([-\d.]+)\s+([-\d.]+)\s+([-\d.]+)\s+([-\d.]+)\s*]""")
    private val URI_REGEX = Regex("""/URI\s*\((.*?)\)""", setOf(RegexOption.DOT_MATCHES_ALL))

    fun extractLinksByPage(pdfFile: File): Map<Int, List<PdfPageLinkRect>> {
        return try {
            val text = pdfFile.readBytes().toString(Charsets.ISO_8859_1)
            val objs = HashMap<Int, String>()
            for (m in OBJ_REGEX.findAll(text)) {
                val oid = m.groupValues[1].toIntOrNull() ?: continue
                // Skip heavy stream bodies past `stream` when scanning link dicts/pages
                val body = m.groupValues[2]
                val streamIdx = body.indexOf("stream")
                objs[oid] = if (streamIdx >= 0) body.substring(0, streamIdx) else body
            }

            // Collect ordered page object IDs via root /Pages /Kids traversal when possible
            val orderedPageIds = ArrayList<Int>()
            val pagesRootEntry = objs.entries.firstOrNull { (_, b) ->
                b.contains("/Type /Pages") || b.contains("/Type/Pages")
            }
            if (pagesRootEntry != null) {
                collectPagesInOrder(pagesRootEntry.key, objs, orderedPageIds, HashSet())
            }
            if (orderedPageIds.isEmpty()) {
                objs.entries
                    .filter { PAGE_TYPE_REGEX.containsMatchIn(it.value) }
                    .sortedBy { it.key }
                    .forEach { orderedPageIds.add(it.key) }
            }

            val result = HashMap<Int, List<PdfPageLinkRect>>()
            orderedPageIds.forEachIndexed { pageIndex, pageOid ->
                val pageBody = objs[pageOid] ?: return@forEachIndexed
                val mb = MEDIA_BOX_REGEX.find(pageBody)
                val xMin = mb?.groupValues?.get(1)?.toFloatOrNull() ?: 0f
                val yMin = mb?.groupValues?.get(2)?.toFloatOrNull() ?: 0f
                val xMax = mb?.groupValues?.get(3)?.toFloatOrNull() ?: 595.28f
                val yMax = mb?.groupValues?.get(4)?.toFloatOrNull() ?: 841.89f
                val pageW = (xMax - xMin).coerceAtLeast(1f)
                val pageH = (yMax - yMin).coerceAtLeast(1f)

                val annotsMatch = ANNOTS_REGEX.find(pageBody) ?: return@forEachIndexed
                val links = ArrayList<PdfPageLinkRect>()
                for (ref in REF_REGEX.findAll(annotsMatch.groupValues[1])) {
                    val annotOid = ref.groupValues[1].toIntOrNull() ?: continue
                    val annotBody = objs[annotOid] ?: continue
                    if (!annotBody.contains("/Link")) continue
                    val rectMatch = RECT_REGEX.find(annotBody) ?: continue
                    val uriRaw = extractUriFromAnnot(annotBody, objs) ?: continue
                    val rx1 = rectMatch.groupValues[1].toFloatOrNull() ?: continue
                    val ry1 = rectMatch.groupValues[2].toFloatOrNull() ?: continue
                    val rx2 = rectMatch.groupValues[3].toFloatOrNull() ?: continue
                    val ry2 = rectMatch.groupValues[4].toFloatOrNull() ?: continue

                    val left = ((minOf(rx1, rx2) - xMin) / pageW).coerceIn(0f, 1f)
                    val right = ((maxOf(rx1, rx2) - xMin) / pageW).coerceIn(0f, 1f)
                    // PDF Y origin is bottom-left; screen Y origin is top-left
                    val top = (1f - (maxOf(ry1, ry2) - yMin) / pageH).coerceIn(0f, 1f)
                    val bottom = (1f - (minOf(ry1, ry2) - yMin) / pageH).coerceIn(0f, 1f)

                    if (right > left && bottom > top) {
                        links.add(PdfPageLinkRect(left, top, right, bottom, uriRaw))
                    }
                }
                if (links.isNotEmpty()) {
                    result[pageIndex] = links
                }
            }
            result
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    private fun collectPagesInOrder(
        nodeOid: Int,
        objs: Map<Int, String>,
        out: MutableList<Int>,
        visited: MutableSet<Int>
    ) {
        if (!visited.add(nodeOid)) return
        val body = objs[nodeOid] ?: return
        val kidsMatch = KIDS_REGEX.find(body)
        if (kidsMatch != null) {
            for (ref in REF_REGEX.findAll(kidsMatch.groupValues[1])) {
                val kidId = ref.groupValues[1].toIntOrNull() ?: continue
                collectPagesInOrder(kidId, objs, out, visited)
            }
        } else if (PAGE_TYPE_REGEX.containsMatchIn(body)) {
            out.add(nodeOid)
        }
    }

    private fun extractUriFromAnnot(annotBody: String, objs: Map<Int, String>): String? {
        URI_REGEX.find(annotBody)?.groupValues?.get(1)?.let { return decodePdfString(it) }
        val actionRef = Regex("""/A\s+(\d+)\s+\d+\s+R""").find(annotBody)?.groupValues?.get(1)?.toIntOrNull()
        if (actionRef != null) {
            val actionBody = objs[actionRef].orEmpty()
            URI_REGEX.find(actionBody)?.groupValues?.get(1)?.let { return decodePdfString(it) }
        }
        return null
    }

    private fun decodePdfString(raw: String): String {
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == '\\' && i + 1 < raw.length) {
                val next = raw[i + 1]
                if (next in '0'..'7') {
                    val octEnd = minOf(i + 4, raw.length)
                    var j = i + 1
                    while (j < octEnd && raw[j] in '0'..'7') j++
                    val code = raw.substring(i + 1, j).toIntOrNull(8)
                    if (code != null) {
                        sb.append(code.toChar())
                        i = j
                        continue
                    }
                }
                val mapped = when (next) {
                    'n' -> '\n'
                    'r' -> '\r'
                    't' -> '\t'
                    '\\' -> '\\'
                    '(' -> '('
                    ')' -> ')'
                    else -> next
                }
                sb.append(mapped)
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString().trim()
    }
}
