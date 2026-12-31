package io.github.xavierchevalier.qc35tuner

import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith

/** Fails when a change or a library update widens what the app may do or exposes to other apps. */
@RunWith(AndroidJUnit4::class)
class ManifestTest {

    private val app = ApplicationProvider.getApplicationContext<TestApp>()

    private val manifest = app.packageManager.getPackageInfo(
        app.packageName,
        PackageManager.GET_PERMISSIONS or PackageManager.GET_ACTIVITIES or PackageManager.GET_RECEIVERS or
            PackageManager.GET_SERVICES or PackageManager.GET_PROVIDERS or PackageManager.MATCH_DISABLED_COMPONENTS
    )

    @Test
    fun `asks for nothing more than it needs`() {
        assertThat(manifest.requestedPermissions?.toList()).containsExactly(
            "android.permission.BLUETOOTH_CONNECT",
            // To update itself from GitHub.
            "android.permission.INTERNET",
            "android.permission.REQUEST_INSTALL_PACKAGES",
            // Merged by WorkManager, granted without asking.
            "android.permission.WAKE_LOCK",
            "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.FOREGROUND_SERVICE",
            "${app.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
        )
    }

    @Test
    fun `exposes nothing unprotected but the launcher screen and the Bluetooth receiver`() {
        val exposed = listOfNotNull(manifest.activities, manifest.receivers, manifest.services)
            .flatMap { it.toList() }
            .filter { component ->
                val permission = when (component) {
                    is ActivityInfo -> component.permission
                    is ServiceInfo -> component.permission
                    else -> null
                }
                component.exported && permission == null
            }
            .map { it.name.substringAfterLast('.') }

        assertThat(exposed - TEST_ONLY).containsExactly("MainActivity", "HeadphonesConnectionReceiver")
        assertThat(manifest.providers.orEmpty().filter { it.exported }).isEmpty()
    }

    /** WorkManager would switch it on and off, and each change makes Android draw the widget from scratch. */
    @Test
    fun `leaves the widget alone when some work starts or ends`() {
        assertThat(manifest.receivers.orEmpty().map { it.name.substringAfterLast('.') })
            .doesNotContain("RescheduleReceiver")
    }

    private companion object {
        /** Hosts Compose tests, in debug builds only. */
        val TEST_ONLY = setOf("ComponentActivity")
    }
}
