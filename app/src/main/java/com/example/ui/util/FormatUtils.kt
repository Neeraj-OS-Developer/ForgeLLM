package com.example.ui.util

import java.util.Locale

object FormatUtils {
    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "—"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatMbCompact(mb: Long): String {
        return if (mb >= 1024L) {
            String.format(Locale.US, "%.1fG", mb / 1024.0)
        } else {
            "${mb}M"
        }
    }

    fun formatMbLong(mb: Long): String {
        return if (mb >= 1024L) {
            String.format(Locale.US, "%.2f GB", mb / 1024.0)
        } else {
            "$mb MB"
        }
    }

    fun formatSpeed(tokPerSec: Double): String {
        return if (tokPerSec <= 0.01) "0.0 t/s"
        else String.format(Locale.US, "%.1f t/s", tokPerSec)
    }

    fun formatRelativeTime(timestampMs: Long): String {
        val diffSec = ((System.currentTimeMillis() - timestampMs) / 1000L).coerceAtLeast(0L)
        return when {
            diffSec < 60 -> "Just now"
            diffSec < 3600 -> "${diffSec / 60}m ago"
            diffSec < 86400 -> "${diffSec / 3600}h ago"
            diffSec < 604800 -> "${diffSec / 86400}d ago"
            else -> "${diffSec / 604800}w ago"
        }
    }
}
