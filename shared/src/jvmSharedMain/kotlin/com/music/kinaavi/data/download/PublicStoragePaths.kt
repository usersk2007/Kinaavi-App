package com.music.kinaavi.data.download

import java.io.File

/**
 * PublicStoragePaths — zero hidden app-data locks.
 *
 * Every downloaded file (video, music, Spotify/RSS podcast episode, standalone
 * lyrics) is exported as a separate, user-accessible file into public phone
 * folders via Android MediaStore so users can access every file directly from
 * their phone's File Manager. No file is left in private app storage.
 *
 * The Android MediaStore insertion lives in `:app`; this pure module owns the
 * logical public directory constants and the target→folder mapping so both the
 * Android MediaStore writer and the JVM screenshot/tests share one source of
 * truth.
 */
object PublicStoragePaths {

    /** Root: Environment.DIRECTORY_DOWNLOADS/Kinaavi */
    const val DOWNLOADS_ROOT = "Kinaavi"

    /** Root: Environment.DIRECTORY_MUSIC/Kinaavi */
    const val MUSIC_ROOT = "Kinaavi"

    /** Root: Environment.DIRECTORY_MOVIES/Kinaavi */
    const val MOVIES_ROOT = "Kinaavi"

    /** Root: Environment.DIRECTORY_DOCUMENTS/Kinaavi/Lyrics */
    const val DOCUMENTS_ROOT = "Kinaavi/Lyrics"

    /** Sub-folder names inside each public root. */
    object Folders {
        const val VIDEO = "Video"
        const val AUDIO = "Audio"
        const val PODCASTS = "Podcasts"
        const val LYRICS = "Lyrics"
    }

    /** Maps a download target to its public sub-folder (relative to the root). */
    fun folderFor(target: DownloadTarget): String = when (target) {
        DownloadTarget.VIDEO -> Folders.VIDEO
        DownloadTarget.AUDIO -> Folders.AUDIO
        DownloadTarget.LYRICS_ONLY -> Folders.LYRICS
    }

    /**
     * Absolute-ish path segments for a target, e.g.
     * [DIRECTORY_DOWNLOADS, "Kinaavi", "Video"] for video.
     * The leading Environment.DIRECTORY_* constant is supplied by the caller
     * (Android-only); this returns the Kinaavi sub-path.
     */
    fun subPathFor(target: DownloadTarget): List<String> = listOf(DOWNLOADS_ROOT, folderFor(target))

    /**
     * Full public directory name for a target's MediaStore collection.
     * e.g. "Download/Kinaavi/Video" conceptually — the Android MediaStore
     * collection constant (Environment.DIRECTORY_DOWNLOADS etc.) is prepended
     * by the Android writer.
     */
    fun mediaStoreDirName(target: DownloadTarget): String = when (target) {
        DownloadTarget.VIDEO -> "${EnvironmentDirs.DOWNLOADS}/${DOWNLOADS_ROOT}/${Folders.VIDEO}"
        DownloadTarget.AUDIO -> "${EnvironmentDirs.MUSIC}/${MUSIC_ROOT}/${Folders.AUDIO}"
        DownloadTarget.LYRICS_ONLY -> "${EnvironmentDirs.DOCUMENTS}/${DOCUMENTS_ROOT}"
    }

    /**
     * Builds the on-disk File for a finished download. Pure helper so the
     * Android writer and JVM tests agree on naming.
     *   - lyrics-only files go under DOCUMENTS/Kinaavi/Lyrics
     *   - video under DOWNLOADS/Kinaavi/Video
     *   - audio/podcasts under MUSIC/Kinaavi/Audio and MUSIC/Kinaavi/Podcasts
     */
    fun outputFile(
        target: DownloadTarget,
        fileName: String,
        baseDir: File,
    ): File {
        val dir = when (target) {
            DownloadTarget.VIDEO -> File(baseDir, "${DOWNLOADS_ROOT}/${Folders.VIDEO}")
            DownloadTarget.AUDIO -> File(baseDir, "${MUSIC_ROOT}/${Folders.AUDIO}")
            DownloadTarget.LYRICS_ONLY -> File(baseDir, "${DOCUMENTS_ROOT}")
        }
        return File(dir, fileName)
    }

    /** Safely sanitize a file name: strip path separators and control chars. */
    fun sanitizeFileName(raw: String): String {
        val cleaned = raw
            .replace('/', '_')
            .replace('\\', '_')
            .replace(':', '_')
            .replace('*', '_')
            .replace('?', '_')
            .replace('"', '_')
            .replace('<', '_')
            .replace('>', '_')
            .replace('|', '_')
            .filter { it.isLetterOrDigit() || it == '.' || it == '-' || it == '_' || it == ' ' }
            .trim()
            .takeIf { it.any { ch -> ch.isLetterOrDigit() || ch == '-' } }
            ?: "download"
        return cleaned
    }

    /** Builds a unique file name (append -1, -2, … if the file exists). */
    fun uniqueFile(dir: File, baseName: String, extension: String): File {
        val cleanExt = extension.lowercase().trimStart('.')
        var candidate = File(dir, "$baseName.$cleanExt")
        if (!candidate.exists()) return candidate
        var i = 1
        while (true) {
            candidate = File(dir, "$baseName-$i.$cleanExt")
            if (!candidate.exists()) return candidate
            i++
        }
    }
}

/** Android Environment.DIRECTORY_* names (logical; the real constants live in :app). */
object EnvironmentDirs {
    const val DOWNLOADS = "Download"
    const val MUSIC = "Music"
    const val MOVIES = "Movies"
    const val DOCUMENTS = "Documents"
}
