package com.example.data

import com.google.firebase.firestore.DocumentSnapshot
import java.text.SimpleDateFormat
import java.util.Locale

fun DocumentSnapshot.getSafeString(vararg keys: String): String? {
    for (k in keys) {
        val obj = try { get(k) } catch (_: Exception) { null } ?: continue
        when (obj) {
            is String -> if (obj.isNotBlank()) return obj.trim()
            is Number, is Boolean -> return obj.toString().trim()
            is List<*> -> {
                val nonNull = obj.mapNotNull { it?.toString() }.filter { it.isNotBlank() }
                if (nonNull.isNotEmpty()) return nonNull.joinToString(", ")
            }
            else -> {
                val s = obj.toString().trim()
                if (s.isNotBlank() && !s.startsWith("{") && !s.startsWith("[")) return s
            }
        }
    }
    return null
}

fun DocumentSnapshot.getSafeTimestampMillis(vararg keys: String): Long {
    for (k in keys) {
        val obj = try { get(k) } catch (_: Exception) { null } ?: continue
        when (obj) {
            is com.google.firebase.Timestamp -> return obj.toDate().time
            is java.util.Date -> return obj.time
            is Number -> return obj.toLong()
            is String -> {
                val cleaned = obj.trim()
                cleaned.toLongOrNull()?.let { return it }
                try {
                    val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
                    sdf.parse(cleaned)?.time?.let { return it }
                } catch (_: Exception) {}
            }
        }
    }
    return 0L
}

fun DocumentSnapshot.getSafeLong(vararg keys: String): Long? {
    for (k in keys) {
        val obj = try { get(k) } catch (_: Exception) { null } ?: continue
        when (obj) {
            is Number -> return obj.toLong()
            is String -> {
                val cleaned = obj.trim().lowercase(Locale.ROOT).replace(Regex("[^0-9.-]"), "")
                val l = cleaned.toLongOrNull() ?: cleaned.toDoubleOrNull()?.toLong()
                if (l != null) return l
            }
        }
    }
    return null
}

fun DocumentSnapshot.getSafeDouble(vararg keys: String): Double? {
    for (k in keys) {
        val obj = try { get(k) } catch (_: Exception) { null } ?: continue
        when (obj) {
            is Number -> return obj.toDouble()
            is String -> {
                val cleaned = obj.trim().lowercase(Locale.ROOT).replace(Regex("[^0-9.-]"), "")
                val d = cleaned.toDoubleOrNull()
                if (d != null) return d
            }
        }
    }
    return null
}
