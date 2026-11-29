package com.apkorbit.store.system

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File

/**
 * Shares an installed app's APK straight from where Android keeps it, read-only, without
 * copying it first. content://<app>.apk/<package>/<display name>
 */
class ApkShareProvider : ContentProvider() {

    override fun onCreate() = true

    private fun apk(uri: Uri): File {
        val pkg = uri.pathSegments.firstOrNull() ?: throw IllegalArgumentException("No package")
        return File(context!!.packageManager.getApplicationInfo(pkg, 0).sourceDir)
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
        ParcelFileDescriptor.open(apk(uri), ParcelFileDescriptor.MODE_READ_ONLY)

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor {
        val columns = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val name = uri.pathSegments.getOrNull(1) ?: "app.apk"
        val size = apk(uri).length()
        return MatrixCursor(columns).apply {
            addRow(columns.map<String, Any?> { if (it == OpenableColumns.SIZE) size else if (it == OpenableColumns.DISPLAY_NAME) name else null }.toTypedArray())
        }
    }

    override fun getType(uri: Uri) = "application/vnd.android.package-archive"
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0

    companion object {
        fun uriFor(context: Context, packageName: String, displayName: String): Uri =
            Uri.Builder().scheme("content").authority(context.packageName + ".apk").appendPath(packageName).appendPath(displayName).build()
    }
}
