package io.github.sonothamin.freeken.data

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import io.github.sonothamin.freeken.camera.LogLevel
import io.github.sonothamin.freeken.camera.ProtocolLog
import java.io.IOException
import java.io.OutputStream

/** Writes into the gallery; a partial file is removed if [write] fails. */
fun saveToGallery(context: Context, name: String, isVideo: Boolean, write: (OutputStream) -> Unit) {
    val resolver = context.contentResolver
    val collection = if (isVideo) {
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
    } else {
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    }
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, name)
        put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/Freeken")
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val uri = resolver.insert(collection, values) ?: throw IOException("Cannot create $name")
    var done = false
    try {
        resolver.openOutputStream(uri)?.use(write) ?: throw IOException("Cannot write $name")
        resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        done = true
        ProtocolLog.add(LogLevel.INFO, "Saved $name to DCIM/Freeken")
    } finally {
        if (!done) {
            ProtocolLog.add(LogLevel.WARN, "Save of $name did not finish; removing the partial file")
            resolver.delete(uri, null, null)
        }
    }
}
