package io.github.xavierchevalier.qc35tuner.widget

import android.app.Activity
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.os.Looper
import android.os.Parcel
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.annotation.LayoutRes
import androidx.core.util.SizeFCompat
import androidx.core.view.drawToBitmap
import io.github.xavierchevalier.qc35tuner.R
import io.github.xavierchevalier.qc35tuner.headphones.NoiseState
import java.time.Duration
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowViewGroup

/** Robolectric replaces the updates of the launcher by its own, which draw everything again. This brings Android's back. */
@Implements(AppWidgetHostView::class)
class RealAppWidgetHostView : ShadowViewGroup()

/** A home screen with one widget on it. Its clock only moves when a test asks. Needs [RealAppWidgetHostView]. */
class HomeScreen(private val size: SizeFCompat) {
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val host = LauncherHostView(activity)

    val panel: View get() = host.findViewById(android.R.id.background)

    /** The root of the layout of the widget. The launcher creates another one when it draws everything again. */
    val root: View get() = host.getChildAt(0)
    val width get() = host.width

    init {
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(FRAME))
        val wallpaper = FrameLayout(activity)
        wallpaper.background =
            GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF4A7BA8.toInt(), 0xFF8E6C88.toInt()))
        wallpaper.addView(host, FrameLayout.LayoutParams(dp(size.width), dp(size.height), Gravity.CENTER))
        activity.setContentView(wallpaper, FrameLayout.LayoutParams(dp(size.width + 24), dp(size.height + 24)))
        advance(100)
    }

    fun show(state: NoiseState) {
        val drawing = NoiseWidget.SIZES.last { it.width <= size.width && it.height <= size.height }
        host.receive(NoiseWidget(activity).draw(state, drawing))
        // While a frame is due, Android keeps the result of background work for after it.
        advance(FRAME)
    }

    /** What the launcher does with the layouts named in noise_widget_info.xml. */
    fun show(@LayoutRes layout: Int) {
        host.receive(RemoteViews(activity.packageName, layout))
        advance(FRAME)
    }

    /** Lets the time pass, frame by frame. */
    fun advance(milliseconds: Long) = repeat((milliseconds / FRAME).toInt()) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(FRAME))
    }

    fun settle() = advance(1_000)

    fun view(id: Int): View = host.findViewById(id)

    fun picture(): Bitmap = (host.parent as View).drawToBitmap()

    fun dp(value: Float): Int = (value * activity.resources.displayMetrics.density).toInt()

    companion object {
        const val FRAME = 16L
        val LEVELS = listOf(R.id.level_high, R.id.level_low, R.id.level_off)
    }
}

/** Updates widgets like the launcher of Android: prepared in the background, on a thread without a looper. */
private class LauncherHostView(context: Context) : AppWidgetHostView(context) {
    private val background = Executors.newSingleThreadExecutor()

    init {
        setExecutor(background)
        val receiver = ComponentName(context, NoiseWidgetReceiver::class.java)
        val info = AppWidgetProviderInfo().apply { provider = receiver }
        AppWidgetProviderInfo::class.java.getDeclaredField("providerInfo").apply { isAccessible = true }
            .set(info, context.packageManager.getReceiverInfo(receiver, 0))
        setAppWidget(1, info)
        setPadding(0, 0, 0, 0)
    }

    /** The parcel is what crosses from the process of the app to the launcher. */
    fun receive(views: RemoteViews) {
        val parcel = Parcel.obtain()
        try {
            views.writeToParcel(parcel, 0)
            parcel.setDataPosition(0)
            updateAppWidget(RemoteViews.CREATOR.createFromParcel(parcel))
        } finally {
            parcel.recycle()
        }
        background.submit { }.get(10, TimeUnit.SECONDS)
        shadowOf(Looper.getMainLooper()).idle()
    }
}
