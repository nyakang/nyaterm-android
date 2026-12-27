package com.nyakang.nyaterm.ui.files

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CoPresent
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import com.nyakang.nyaterm.core.files.RemoteFileEntry
import com.nyakang.nyaterm.ui.components.NyaTermTextTone
import com.nyakang.nyaterm.ui.components.nyaTermTextColor
import java.text.DateFormat
import java.util.Date

internal fun fileSummary(entry: RemoteFileEntry): String {
    val modified = if (entry.modifiedTimeSeconds >= 0) runCatching {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
            .format(Date(entry.modifiedTimeSeconds * 1000L))
    }
        .getOrDefault("") else ""
    return if (entry.isDirectory) {
        modified
    } else {
        listOf(formatBytes(entry.sizeBytes), modified)
            .filter(String::isNotBlank)
            .joinToString(" · ")
    }
}

internal fun formatBytes(bytes: Long): String {
    if (bytes < 0) return ""
    if (bytes < 1024) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unitIndex = -1
    while (value >= 1024 && unitIndex < units.lastIndex) {
        value /= 1024
        unitIndex++
    }
    return if (value >= 10 || value % 1.0 == 0.0) {
        "%.0f %s".format(value, units[unitIndex])
    } else {
        "%.1f %s".format(value, units[unitIndex])
    }
}

internal fun permissionString(permissions: Int): String =
    if (permissions < 0) "—" else (permissions and 0x1FF).toString(8).padStart(3, '0')

internal fun remoteFileIcon(entry: RemoteFileEntry): ImageVector {
    if (entry.isSymbolicLink && entry.linkTargetIsDirectory != true) return Icons.Outlined.Link
    if (entry.isDirectory) return Icons.Outlined.Folder
    if (entry.isSymbolicLink && entry.linkTargetIsDirectory == true) return Icons.Outlined.Folder

    val baseName = entry.name.lowercase()
    val extension = baseName.takeIf { it.lastIndexOf('.') > 0 }?.substringAfterLast('.').orEmpty()

    if (baseName in shellFileNames) return Icons.Outlined.Terminal

    return when (extension) {
        "js",
        "jsx",
        "ts",
        "tsx",
        "html",
        "htm",
        "css",
        "scss",
        "less",
        "py",
        "pyc",
        "php",
        "rs",
        "go",
        "c",
        "h",
        "cpp",
        "hpp",
        "cc",
        "java",
        "kt",
        "kts",
        "swift",
        "dart" -> Icons.Outlined.Code

        "sh",
        "bash",
        "zsh",
        "fish",
        "bat",
        "cmd",
        "ps1" -> Icons.Outlined.Terminal

        "json",
        "jsonc",
        "yaml",
        "yml",
        "toml",
        "xml" -> Icons.Outlined.DataObject
        "ini",
        "env",
        "conf",
        "config",
        "properties" -> Icons.Outlined.Settings
        "sql",
        "db",
        "sqlite",
        "sqlite3" -> Icons.Outlined.Storage
        "md",
        "mdx",
        "txt",
        "rtf",
        "log" -> Icons.AutoMirrored.Outlined.Article
        "doc",
        "docx",
        "odt" -> Icons.Outlined.Description
        "pdf" -> Icons.Outlined.PictureAsPdf
        "xls",
        "xlsx",
        "ods",
        "csv",
        "tsv" -> Icons.Outlined.TableChart
        "ppt",
        "pptx",
        "odp" -> Icons.Outlined.CoPresent

        "png",
        "jpg",
        "jpeg",
        "gif",
        "webp",
        "svg",
        "ico",
        "bmp",
        "heic",
        "heif" -> Icons.Outlined.Image

        "mp4",
        "mkv",
        "avi",
        "mov",
        "webm",
        "m4v" -> Icons.Outlined.Movie
        "mp3",
        "wav",
        "ogg",
        "flac",
        "m4a",
        "aac" -> Icons.Outlined.AudioFile
        "zip",
        "rar",
        "7z",
        "tar",
        "gz",
        "bz2",
        "xz",
        "zst" -> Icons.Outlined.FolderZip
        "exe",
        "apk",
        "aab",
        "dmg",
        "iso",
        "appimage" -> Icons.Outlined.Apps
        "lock" -> Icons.Outlined.Lock

        else ->
            if (baseName.startsWith('.')) {
                Icons.Outlined.Settings
            } else {
                Icons.AutoMirrored.Outlined.InsertDriveFile
            }
    }
}

@Composable
internal fun remoteFileIconTint(entry: RemoteFileEntry): Color {
    val primary = nyaTermTextColor(NyaTermTextTone.PRIMARY)
    val secondary = nyaTermTextColor(NyaTermTextTone.SECONDARY)
    val darkTheme = primary.luminance() > 0.5f

    fun semantic(light: Long, dark: Long): Color = Color(if (darkTheme) dark else light)

    if (entry.isSymbolicLink && entry.linkTargetIsDirectory != true) {
        return semantic(
            light = 0xFF0087A8,
            dark = 0xFF67E8F9,
        )
    }
    if (entry.isDirectory || entry.linkTargetIsDirectory == true) {
        return semantic(0xFFF0A000, 0xFFFFC857)
    }

    val baseName = entry.name.lowercase()
    val extension = baseName.takeIf { it.lastIndexOf('.') > 0 }?.substringAfterLast('.').orEmpty()

    if (baseName in shellFileNames) {
        return semantic(0xFF15803D, 0xFF4ADE80)
    }

    return when (extension) {
        "js",
        "jsx",
        "ts",
        "tsx",
        "html",
        "htm",
        "css",
        "scss",
        "less",
        "py",
        "pyc",
        "php",
        "rs",
        "go",
        "c",
        "h",
        "cpp",
        "hpp",
        "cc",
        "java",
        "kt",
        "kts",
        "swift",
        "dart" -> semantic(0xFF2563EB, 0xFF60A5FA)

        "sh",
        "bash",
        "zsh",
        "fish",
        "bat",
        "cmd",
        "ps1" -> semantic(0xFF15803D, 0xFF4ADE80)

        "json",
        "jsonc",
        "yaml",
        "yml",
        "toml",
        "xml" -> semantic(0xFF7C3AED, 0xFFA78BFA)

        "ini",
        "env",
        "conf",
        "config",
        "properties" -> secondary
        "sql",
        "db",
        "sqlite",
        "sqlite3" -> semantic(0xFF64748B, 0xFF94A3B8)

        "md",
        "mdx",
        "txt",
        "rtf",
        "log" -> primary
        "doc",
        "docx",
        "odt" -> semantic(0xFF2563EB, 0xFF60A5FA)
        "pdf" -> semantic(0xFFDC2626, 0xFFF87171)
        "xls",
        "xlsx",
        "ods",
        "csv",
        "tsv" -> semantic(0xFF15803D, 0xFF4ADE80)
        "ppt",
        "pptx",
        "odp" -> semantic(0xFFC2410C, 0xFFFB923C)

        "png",
        "jpg",
        "jpeg",
        "gif",
        "webp",
        "svg",
        "ico",
        "bmp",
        "heic",
        "heif" -> semantic(0xFFDB2777, 0xFFF472B6)

        "mp4",
        "mkv",
        "avi",
        "mov",
        "webm",
        "m4v" -> semantic(0xFF7C3AED, 0xFFA78BFA)
        "mp3",
        "wav",
        "ogg",
        "flac",
        "m4a",
        "aac" -> semantic(0xFFB45309, 0xFFFBBF24)
        "zip",
        "rar",
        "7z",
        "tar",
        "gz",
        "bz2",
        "xz",
        "zst" -> semantic(0xFFB45309, 0xFFFBBF24)
        "exe",
        "apk",
        "aab",
        "dmg",
        "iso",
        "appimage" -> semantic(0xFF0F766E, 0xFF2DD4BF)

        "lock" -> secondary
        else -> if (baseName.startsWith('.')) secondary else primary
    }
}

private val shellFileNames =
    setOf(
        ".bashrc",
        ".bash_profile",
        ".profile",
        ".zshrc",
        ".zprofile",
        ".zlogin",
        ".zlogout",
    )
