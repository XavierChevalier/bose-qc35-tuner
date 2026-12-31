package io.github.xavierchevalier.qc35tuner.update

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import io.github.xavierchevalier.qc35tuner.TestApp
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class SystemApkInstallerTest {
    private val app = ApplicationProvider.getApplicationContext<TestApp>()

    @Test
    fun `lets Android read the downloaded app, and nothing else`() {
        val apk = SystemApkInstaller.apkFile(app)
        apk.parentFile?.mkdirs()
        apk.writeText("app")

        SystemApkInstaller(app).install(apk)

        val intent = shadowOf(app).nextStartedActivity
        assertThat(intent.type).isEqualTo("application/vnd.android.package-archive")
        assertThat(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION).isNotEqualTo(0)
        val content = intent.data?.let(app.contentResolver::openInputStream)?.use { it.reader().readText() }
        assertThat(content).isEqualTo("app")
    }
}
