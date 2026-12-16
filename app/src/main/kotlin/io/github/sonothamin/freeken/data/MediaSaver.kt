package io.github.sonothamin.freeken.data

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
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
    } finally {
        if (!done) resolver.delete(uri, null, null)
    }
}
