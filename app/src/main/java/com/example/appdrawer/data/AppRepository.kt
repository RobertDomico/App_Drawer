package com.example.appdrawer.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.Settings
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.get
import com.example.appdrawer.model.AppEntry
import com.example.appdrawer.model.IconShape
import com.example.appdrawer.model.createAndroidPath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator
import kotlin.math.roundToInt

class AppRepository(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager

    fun getCachedApps(): List<AppEntry> = cachedApps

    suspend fun loadInstalledApps(): List<AppEntry> = withContext(Dispatchers.IO) {
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = packageManager.queryIntentActivities(
            launcherIntent,
            PackageManager.ResolveInfoFlags.of(0),
        )

        val selfPackage = context.packageName
        val collator = Collator.getInstance().apply {
            strength = Collator.PRIMARY
        }

        val seenKeys = HashSet<String>(resolveInfos.size)
        val apps = ArrayList<AppEntry>(resolveInfos.size)

        for (info in resolveInfos) {
            val activityInfo = info.activityInfo ?: continue
            val pkg = activityInfo.packageName ?: continue
            if (pkg == selfPackage) continue
            val activityName = activityInfo.name ?: continue
            val key = "$pkg/$activityName"
            if (!seenKeys.add(key)) continue

            val label = info.loadLabel(packageManager).toString().trim()
                .takeIf { it.isNotEmpty() }
                ?: pkg

            apps.add(
                AppEntry(
                    key = key,
                    packageName = pkg,
                    activityName = activityName,
                    label = label,
                ),
            )
        }

        apps.sortWith { a, b ->
            val cmp = collator.compare(a.label, b.label)
            if (cmp != 0) cmp else a.key.compareTo(b.key)
        }
        cachedApps = apps
        apps
    }

    private fun cacheKey(appKey: String, iconShape: IconShape): String = "${iconShape.name}:$appKey"

    fun getCachedIcon(appKey: String, iconShape: IconShape): ImageBitmap? =
        iconCache[cacheKey(appKey, iconShape)]

    suspend fun loadIcon(app: AppEntry, iconShape: IconShape, sizePx: Int): ImageBitmap? {
        val key = cacheKey(app.key, iconShape)
        iconCache[key]?.let { return it }
        return withContext(Dispatchers.IO) {
            iconCache[key]?.let { return@withContext it }
            val drawable = runCatching {
                packageManager.getActivityIcon(ComponentName(app.packageName, app.activityName))
            }.getOrNull() ?: runCatching {
                packageManager.getApplicationIcon(app.packageName)
            }.getOrNull() ?: return@withContext null

            val bitmap = renderShapedIconBitmap(
                drawable = drawable.mutate(),
                iconShape = iconShape,
                sizePx = sizePx.coerceIn(96, 192),
            )
            iconCache.put(key, bitmap)
            bitmap
        }
    }

    fun clearIconCache() {
        iconCache.evictAll()
    }

    fun launchApp(app: AppEntry): Boolean {
        val explicitIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            component = ComponentName(app.packageName, app.activityName)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
        }
        val launched = runCatching {
            context.startActivity(explicitIntent)
            true
        }.getOrDefault(defaultValue = false)

        if (launched) return true

        val fallback = packageManager.getLaunchIntentForPackage(app.packageName) ?: return false
        fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return runCatching {
            context.startActivity(fallback)
            true
        }.getOrDefault(defaultValue = false)
    }

    fun openAppInfo(packageName: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun uninstallApp(packageName: String) {
        val intent = Intent(Intent.ACTION_DELETE).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    /**
     * Forces every icon (both AdaptiveIconDrawable and legacy non-adaptive Drawables)
     * into the uniform Pixel icon shape with anti-aliased edges, matching Pixel Launcher.
     */
    private fun renderShapedIconBitmap(
        drawable: Drawable,
        iconShape: IconShape,
        sizePx: Int,
    ): ImageBitmap {
        val output = createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val maskPath = iconShape.createAndroidPath(sizePx.toFloat())

        // 1. Draw anti-aliased destination mask
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawPath(maskPath, maskPaint)

        // 2. Composite icon content inside mask using SRC_IN for smooth anti-aliased edges
        val srcInPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        }
        val saveCount = canvas.saveLayer(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), srcInPaint)

        if (drawable is AdaptiveIconDrawable) {
            // Draw white fallback backing in case an adaptive icon omits or has transparent background
            canvas.drawColor(Color.WHITE)
            // Adaptive icon layers span 108dp while visible mask spans 72dp (25% extra bleed per side)
            val extra = (sizePx * AdaptiveIconDrawable.getExtraInsetFraction()).roundToInt()
            drawable.background?.let { bg ->
                bg.setBounds(-extra, -extra, sizePx + extra, sizePx + extra)
                bg.draw(canvas)
            }
            drawable.foreground?.let { fg ->
                fg.setBounds(-extra, -extra, sizePx + extra, sizePx + extra)
                fg.draw(canvas)
            }
        } else {
            drawWrappedLegacyIcon(canvas, drawable, sizePx)
        }

        canvas.restoreToCount(saveCount)
        return output.asImageBitmap()
    }

    /**
     * Wraps legacy (non-adaptive) icons inside a uniform shaped plate just like Pixel Launcher's
     * BaseIconFactory: full-bleed opaque icons fill the shape edge-to-edge, while transparent
     * custom-shaped icons are centered cleanly on a solid backing plate.
     */
    private fun drawWrappedLegacyIcon(
        canvas: Canvas,
        drawable: Drawable,
        sizePx: Int,
    ) {
        val raw = drawable.toBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val isFullBleed = isOpaqueFullBleed(raw)

        if (isFullBleed) {
            canvas.drawBitmap(raw, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            return
        }

        // Choose a clean white backing (or subtle dark backing if the legacy icon is nearly pure white)
        val backingColor = if (isMostlyWhiteIcon(raw)) Color.rgb(44, 47, 51) else Color.WHITE
        canvas.drawColor(backingColor)

        // Scale non-adaptive artwork cleanly into the safe zone (~70% of visible icon diameter)
        val inset = (sizePx * 0.15f).roundToInt()
        drawable.setBounds(inset, inset, sizePx - inset, sizePx - inset)
        drawable.draw(canvas)
    }

    private fun isOpaqueFullBleed(bitmap: Bitmap): Boolean {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 8 || h < 8) return false
        val margin = (minOf(w, h) * 0.08f).roundToInt().coerceAtLeast(1)
        val samplePoints = arrayOf(
            margin to margin,
            (w - 1 - margin) to margin,
            margin to (h - 1 - margin),
            (w - 1 - margin) to (h - 1 - margin),
        )
        return samplePoints.all { (x, y) -> Color.alpha(bitmap[x, y]) >= 245 }
    }

    private fun isMostlyWhiteIcon(bitmap: Bitmap): Boolean {
        val step = (bitmap.width / 16).coerceAtLeast(1)
        var opaqueCount = 0
        var brightCount = 0
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val pixel = bitmap[x, y]
                if (Color.alpha(pixel) > 128) {
                    opaqueCount++
                    val lum = (0.299f * Color.red(pixel) +
                        0.587f * Color.green(pixel) +
                        0.114f * Color.blue(pixel)) / 255f
                    if (lum > 0.88f) brightCount++
                }
                x += step
            }
            y += step
        }
        return opaqueCount > 0 && (brightCount.toFloat() / opaqueCount) > 0.85f
    }

    companion object {
        private const val MAX_CACHE_BYTES = 24 * 1024 * 1024

        @Volatile
        private var cachedApps: List<AppEntry> = emptyList()

        private val iconCache = object : LruCache<String, ImageBitmap>(MAX_CACHE_BYTES) {
            override fun sizeOf(key: String, value: ImageBitmap): Int {
                return value.width * value.height * 4
            }
        }
    }
}
