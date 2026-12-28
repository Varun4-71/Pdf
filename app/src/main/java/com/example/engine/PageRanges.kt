package com.example.engine

/** Parses user-typed page selections such as "1-3, 5, 8-" or "2-last" into 0-based indices. */
object PageRanges {

    /**
     * Keeps the order the user typed and drops duplicates.
     * Throws IllegalArgumentException with a readable message when the text is not understood.
     */
    fun parse(text: String, total: Int, allowBlank: Boolean = true): List<Int> {
        if (total <= 0) {
            throw IllegalArgumentException("This PDF has no pages.")
        }
        if (text.isBlank()) {
            if (allowBlank) return (0 until total).toList()
            throw IllegalArgumentException("Enter at least one page or range (e.g. 1-3, 5).")
        }
        val result = LinkedHashSet<Int>()
        val rawParts = text.split(',', ';')
        for ((idx, raw) in rawParts.withIndex()) {
            val trimmed = raw.trim()
            val part = trimmed.replace(" ", "").lowercase()
            if (part.isEmpty()) {
                // Reject empty segments like "1,,3" or ",2"; allow a single trailing separator only if other pages exist
                val isOnlyTrailing = idx == rawParts.lastIndex && result.isNotEmpty()
                if (isOnlyTrailing) continue
                throw IllegalArgumentException("Page range contains an empty entry. Use commas between valid pages (e.g. 1-3, 5).")
            }
            if (part.contains('-')) {
                val dashCount = part.count { it == '-' }
                if (dashCount != 1) {
                    throw IllegalArgumentException("\"$trimmed\" is not a valid page range.")
                }
                val startText = part.substringBefore('-')
                val endText = part.substringAfter('-')
                // Reject negative page numbers like "-2" or lone "-"
                if (startText.isEmpty()) {
                    throw IllegalArgumentException("\"$trimmed\" is not a valid page range. Ranges must start with a page number (e.g. 1-3 or 4-).")
                }
                val start = toPage(startText, total, 1)
                    ?: throw IllegalArgumentException("\"$trimmed\" is not a valid page range.")
                val end = toPage(endText, total, total)
                    ?: throw IllegalArgumentException("\"$trimmed\" is not a valid page range.")
                if (start < 1) {
                    throw IllegalArgumentException("Page $start is not valid. Pages start at 1 (1-$total).")
                }
                if (end < 1) {
                    throw IllegalArgumentException("Page $end is not valid. Pages start at 1 (1-$total).")
                }
                if (start > total) {
                    throw IllegalArgumentException("Page $start is outside this document (1-$total).")
                }
                if (end > total) {
                    throw IllegalArgumentException("Page $end is outside this document (1-$total).")
                }
                if (start > end) {
                    throw IllegalArgumentException("Page range $start-$end is reversed. Use $end-$start instead.")
                }
                for (p in start..end) result.add(p - 1)
            } else {
                val page = toPage(part, total, 1)
                    ?: throw IllegalArgumentException("\"$trimmed\" is not a valid page number.")
                if (page < 1) {
                    throw IllegalArgumentException("Page $page is not valid. Pages start at 1 (1-$total).")
                }
                if (page > total) {
                    throw IllegalArgumentException("Page $page is outside this document (1-$total).")
                }
                result.add(page - 1)
            }
        }
        if (result.isEmpty()) {
            throw IllegalArgumentException("Enter at least one page.")
        }
        return result.toList()
    }

    /** Same as [parse] but returns an empty list instead of throwing. */
    fun parseOrEmpty(text: String, total: Int, allowBlank: Boolean = true): List<Int> {
        return try {
            parse(text, total, allowBlank)
        } catch (e: IllegalArgumentException) {
            emptyList()
        }
    }

    /** Splits a typed list such as "1-3, 4-6, 7-" into separate groups (one output file each). */
    fun parseGroups(text: String, total: Int): List<List<Int>> {
        if (text.isBlank()) throw IllegalArgumentException("Enter at least one range.")
        val groups = ArrayList<List<Int>>()
        val rawParts = text.split(',', ';')
        for ((idx, raw) in rawParts.withIndex()) {
            if (raw.isBlank()) {
                val isOnlyTrailing = idx == rawParts.lastIndex && groups.isNotEmpty()
                if (isOnlyTrailing) continue
                throw IllegalArgumentException("Page range contains an empty entry. Use commas between valid ranges.")
            }
            groups.add(parse(raw, total, allowBlank = false))
        }
        if (groups.isEmpty()) throw IllegalArgumentException("Enter at least one range.")
        return groups
    }

    private fun toPage(text: String, total: Int, ifEmpty: Int): Int? {
        if (text.isEmpty()) return ifEmpty
        if (text == "end" || text == "last") return total
        if (text == "first") return 1
        return text.toIntOrNull()
    }

    /** "1-3, 5" style summary for status messages. */
    fun describe(indices: List<Int>): String {
        if (indices.isEmpty()) return "none"
        val sorted = indices.sorted()
        val parts = ArrayList<String>()
        var start = sorted[0]
        var prev = sorted[0]
        for (i in 1 until sorted.size) {
            val cur = sorted[i]
            if (cur == prev + 1) {
                prev = cur
            } else {
                parts.add(if (start == prev) "${start + 1}" else "${start + 1}-${prev + 1}")
                start = cur
                prev = cur
            }
        }
        parts.add(if (start == prev) "${start + 1}" else "${start + 1}-${prev + 1}")
        return parts.joinToString(", ")
    }
}
