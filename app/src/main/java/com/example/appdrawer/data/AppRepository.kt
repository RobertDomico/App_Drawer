package com.example.appdrawer.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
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
import com.example.appdrawer.model.ThemedIconPalette
import com.example.appdrawer.model.createAndroidPath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator
import kotlin.math.abs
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
        val installTimeByPackage = HashMap<String, Long>(resolveInfos.size)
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
            val isSystemApp =
                (activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val firstInstallTime = if (isSystemApp) {
                0L
            } else {
                installTimeByPackage.getOrPut(pkg) {
                    runCatching {
                        packageManager.getPackageInfo(
                            pkg,
                            PackageManager.PackageInfoFlags.of(0),
                        ).firstInstallTime
                    }.getOrDefault(0L)
                }
            }

            apps.add(
                AppEntry(
                    key = key,
                    packageName = pkg,
                    activityName = activityName,
                    label = label,
                    firstInstallTime = firstInstallTime,
                    isSystemApp = isSystemApp,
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

    private fun cacheKey(
        appKey: String,
        iconShape: IconShape,
        themedPalette: ThemedIconPalette?,
    ): String {
        return if (themedPalette != null) {
            "${iconShape.name}:T:${themedPalette.backgroundColor}:${themedPalette.foregroundColor}:$appKey"
        } else {
            "${iconShape.name}:$appKey"
        }
    }

    fun getCachedIcon(
        appKey: String,
        iconShape: IconShape,
        themedPalette: ThemedIconPalette? = null,
    ): ImageBitmap? = iconCache[cacheKey(appKey, iconShape, themedPalette)]

    suspend fun loadIcon(
        app: AppEntry,
        iconShape: IconShape,
        sizePx: Int,
        themedPalette: ThemedIconPalette? = null,
    ): ImageBitmap? {
        val key = cacheKey(app.key, iconShape, themedPalette)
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
                themedPalette = themedPalette,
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

    fun uninstallActionLabel(packageName: String): String? {
        return runCatching {
            val flags = packageManager.getApplicationInfo(
                packageName,
                PackageManager.ApplicationInfoFlags.of(0),
            ).flags
            when {
                (flags and ApplicationInfo.FLAG_SYSTEM) == 0 -> "Uninstall"
                (flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0 -> "Uninstall updates"
                else -> null
            }
        }.getOrNull()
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
     * When [themedPalette] is non-null, renders the native Material You monochrome layer
     * if provided or generates a contrast-aware monochrome fallback matching Pixel's themed icons.
     */
    private fun renderShapedIconBitmap(
        drawable: Drawable,
        iconShape: IconShape,
        sizePx: Int,
        themedPalette: ThemedIconPalette?,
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

        if (themedPalette != null) {
            drawThemedIconContent(canvas, drawable, sizePx, themedPalette)
        } else {
            drawStandardIconContent(canvas, drawable, sizePx)
        }

        canvas.restoreToCount(saveCount)
        return output.asImageBitmap()
    }

    private fun drawStandardIconContent(
        canvas: Canvas,
        drawable: Drawable,
        sizePx: Int,
    ) {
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
    }

    private fun drawThemedIconContent(
        canvas: Canvas,
        drawable: Drawable,
        sizePx: Int,
        palette: ThemedIconPalette,
    ) {
        val monochrome = (drawable as? AdaptiveIconDrawable)?.monochrome
        if (monochrome != null) {
            canvas.drawColor(palette.backgroundColor)
            val extra = (sizePx * AdaptiveIconDrawable.getExtraInsetFraction()).roundToInt()
            val tinted = monochrome.mutate()
            tinted.colorFilter = PorterDuffColorFilter(palette.foregroundColor, PorterDuff.Mode.SRC_IN)
            tinted.setBounds(-extra, -extra, sizePx + extra, sizePx + extra)
            tinted.draw(canvas)
            return
        }

        // Auto-themed monochrome fallback for apps without a native monochrome layer
        val source = createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val sourceCanvas = Canvas(source)
        drawStandardIconContent(sourceCanvas, drawable, sizePx)

        val pixels = IntArray(sizePx * sizePx)
        source.getPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)

        // Sample the outer ring inside the icon mask to detect the icon's background luminance/color
        val margin = (sizePx * 0.08f).roundToInt().coerceAtLeast(1)
        val ringEnd = (sizePx - 1 - margin).coerceAtLeast(margin)
        var edgeR = 0L
        var edgeG = 0L
        var edgeB = 0L
        var edgeCount = 0

        fun sampleEdge(x: Int, y: Int) {
            val px = pixels[(y * sizePx) + x]
            if (Color.alpha(px) > 128) {
                edgeR += Color.red(px)
                edgeG += Color.green(px)
                edgeB += Color.blue(px)
                edgeCount++
            }
        }

        val ringStep = (sizePx / 24).coerceAtLeast(1)
        var i = margin
        while (i <= ringEnd) {
            sampleEdge(i, margin)
            sampleEdge(i, ringEnd)
            sampleEdge(margin, i)
            sampleEdge(ringEnd, i)
            i += ringStep
        }

        val avgEdgeR = if (edgeCount > 0) (edgeR / edgeCount).toFloat() else 255f
        val avgEdgeG = if (edgeCount > 0) (edgeG / edgeCount).toFloat() else 255f
        val avgEdgeB = if (edgeCount > 0) (edgeB / edgeCount).toFloat() else 255f
        val edgeLum = (0.299f * avgEdgeR + 0.587f * avgEdgeG + 0.114f * avgEdgeB) / 255f

        val center = sizePx / 2f
        val maxRadiusSq = (sizePx * 0.48f) * (sizePx * 0.48f)
        var minLum = 1f
        var maxLum = 0f
        var maxColorDist = 0f

        for (y in 0 until sizePx) {
            val dy = y - center
            val rowOffset = y * sizePx
            for (x in 0 until sizePx) {
                val dx = x - center
                if (dx * dx + dy * dy > maxRadiusSq) continue
                val px = pixels[rowOffset + x]
                val r = Color.red(px)
                val g = Color.green(px)
                val b = Color.blue(px)
                val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                if (lum < minLum) minLum = lum
                if (lum > maxLum) maxLum = lum
                val colorDist = maxOf(
                    abs(r - avgEdgeR),
                    abs(g - avgEdgeG),
                    abs(b - avgEdgeB),
                ) / 255f
                if (colorDist > maxColorDist) maxColorDist = colorDist
            }
        }

        val upSpan = (maxLum - edgeLum).coerceAtLeast(0f)
        val downSpan = (edgeLum - minLum).coerceAtLeast(0f)
        val useLuminance = maxOf(upSpan, downSpan) >= 0.18f
        val brightIsForeground = upSpan >= downSpan
        val lumSpan = (if (brightIsForeground) upSpan else downSpan).coerceAtLeast(0.18f)
        val safeColorSpan = maxColorDist.coerceAtLeast(0.18f)

        val bgR = Color.red(palette.backgroundColor)
        val bgG = Color.green(palette.backgroundColor)
        val bgB = Color.blue(palette.backgroundColor)
        val fgR = Color.red(palette.foregroundColor)
        val fgG = Color.green(palette.foregroundColor)
        val fgB = Color.blue(palette.foregroundColor)

        for (idx in pixels.indices) {
            val px = pixels[idx]
            val r = Color.red(px)
            val g = Color.green(px)
            val b = Color.blue(px)
            val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
            val colorDist = maxOf(
                abs(r - avgEdgeR),
                abs(g - avgEdgeG),
                abs(b - avgEdgeB),
            ) / 255f

            val rawT = if (useLuminance) {
                val lumT = if (brightIsForeground) {
                    (lum - edgeLum) / lumSpan
                } else {
                    (edgeLum - lum) / lumSpan
                }
                maxOf(lumT, (colorDist / safeColorSpan) * 0.85f)
            } else {
                colorDist / safeColorSpan
            }

            val t = ((rawT - 0.08f) / 0.78f).coerceIn(0f, 1f)
            val outR = (bgR + (fgR - bgR) * t).roundToInt().coerceIn(0, 255)
            val outG = (bgG + (fgG - bgG) * t).roundToInt().coerceIn(0, 255)
            val outB = (bgB + (fgB - bgB) * t).roundToInt().coerceIn(0, 255)
            pixels[idx] = Color.rgb(outR, outG, outB)
        }

        source.setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
        canvas.drawBitmap(source, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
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
