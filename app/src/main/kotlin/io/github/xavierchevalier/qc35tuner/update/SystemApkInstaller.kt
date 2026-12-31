package io.github.xavierchevalier.qc35tuner.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/** Opens the screen of Android that installs an app. It also asks to allow this source, the first time. */
class SystemApkInstaller(private val context: Context) : ApkInstaller {

    override fun install(apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        )
    }

    companion object {
        /** The only folder that update_paths.xml opens. */
        fun apkFile(context: Context): File = context.cacheDir.resolve("updates/qc35-tuner.apk")
    }
}
