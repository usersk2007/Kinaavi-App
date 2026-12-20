package com.music.kinaavi.data.download

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.io.InputStream

/**
 * Writes downloaded files to public MediaStore collections
 * (Music/Kinaavi, Download/Kinaavi, Movies/Kinaavi, Documents/Kinaavi/Lyrics)
 * so every file is user-visible in the phone's File Manager.
 *
 * Uses [RELATIVE_PATH] on API 29+ with [IS_PENDING] toggling so the file is
 * only scannable once fully written. Buffered [OutputStream] for zero-copy-ish
 * writes.
 *
 * Folder paths mirror [PublicStoragePaths] (shared) so both modules agree on
 * one source of truth. Strings are duplicated here because :shared's
 * jvmSharedMain source set is not visible to the Android app module.
 */
class MediaStoreWriter private constructor(
    private val context: Context,
    private val resolver: ContentResolver = context.contentResolver,
) {

    companion object {
        /** Music/Kinaavi/Audio — matches PublicStoragePaths.mediaStoreDirName(AUDIO). */
        private const val REL_PATH_AUDIO = "Music/Kinaavi/Audio"
        /** Download/Kinaavi/Video — matches PublicStoragePaths.mediaStoreDirName(VIDEO). */
        private const val REL_PATH_VIDEO = "Download/Kinaavi/Video"
        /** Documents/Kinaavi/Lyrics — matches PublicStoragePaths.mediaStoreDirName(LYRICS_ONLY). */
        private const val REL_PATH_LYRICS = "Documents/Kinaavi/Lyrics"

        fun create(context: Context): MediaStoreWriter = MediaStoreWriter(context)
    }

    /**
     * Writes [sourceStream] bytes into the public collection for [target],
     * under [displayName] with [mimeType]. Returns the MediaStore URI on
     * success, null on failure (file is cleaned up).
     */
    fun write(
        target: DownloadTarget,
        displayName: String,
        mimeType: String,
        sourceStream: () -> InputStream,
    ): Uri? {
        val contentUri: Uri
        val relativePath: String
        when (target) {
            DownloadTarget.VIDEO -> {
                contentUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                relativePath = REL_PATH_VIDEO
            }
            DownloadTarget.AUDIO -> {
                contentUri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                relativePath = REL_PATH_AUDIO
            }
            DownloadTarget.LYRICS_ONLY -> {
                contentUri = MediaStore.Downloads.EXTERNAL_CONTENT_URI
                relativePath = REL_PATH_LYRICS
            }
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            }
        }

        val uri = resolver.insert(contentUri, values) ?: return null

        return try {
            resolver.openOutputStream(uri)?.buffered()?.use { out ->
                sourceStream().use { input ->
                    input.copyTo(out, 8192)
                }
            } ?: run {
                resolver.delete(uri, null, null)
                null
            }
            // Clear pending so MediaScanner/pickers can see the file.
            resolver.update(uri, ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }, null, null)
            uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            null
        }
    }
}