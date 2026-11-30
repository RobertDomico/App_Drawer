package com.example.appdrawer.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.Settings
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import com.example.appdrawer.model.AppEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator

class AppRepository(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager

    private val iconCache = object : LruCache<String, ImageBitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            return value.width * value.height * 4
        }
    }

    suspend fun loadInstalledApps(): List<AppEntry> = withContext(Dispatchers.IO) {
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = packageManager.queryIntentActivities(
            launcherIntent,
            PackageManager.ResolveInfoFlags.of(0)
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
                    label = label
                )
            )
        }

        apps.sortWith { a, b ->
            val cmp = collator.compare(a.label, b.label)
            if (cmp != 0) cmp else a.key.compareTo(b.key)
        }
        apps
    }

    fun getCachedIcon(appKey: String): ImageBitmap? = iconCache.get(appKey)

    suspend fun loadIcon(app: AppEntry, sizePx: Int): ImageBitmap? {
        iconCache.get(app.key)?.let { return it }
        return withContext(Dispatchers.IO) {
            iconCache.get(app.key)?.let { return@withContext it }
            val drawable = runCatching {
                packageManager.getActivityIcon(ComponentName(app.packageName, app.activityName))
            }.getOrNull() ?: runCatching {
                packageManager.getApplicationIcon(app.packageName)
            }.getOrNull() ?: return@withContext null

            val bitmap = renderIconBitmap(drawable, sizePx.coerceIn(72, 192))
            iconCache.put(app.key, bitmap)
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
        }.getOrDefault(false)

        if (launched) return true

        val fallback = packageManager.getLaunchIntentForPackage(app.packageName) ?: return false
        fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return runCatching {
            context.startActivity(fallback)
            true
        }.getOrDefault(false)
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

    private fun renderIconBitmap(drawable: Drawable, sizePx: Int): ImageBitmap {
        if (drawable is AdaptiveIconDrawable) {
            val bitmap = createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val mask = Path(drawable.iconMask)
            val scaleMatrix = Matrix().apply {
                setScale(sizePx / ADAPTIVE_MASK_SIZE, sizePx / ADAPTIVE_MASK_SIZE)
            }
            mask.transform(scaleMatrix)
            canvas.clipPath(mask)
            drawable.setBounds(0, 0, sizePx, sizePx)
            drawable.draw(canvas)
            return bitmap.asImageBitmap()
        }
        return drawable.toBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    companion object {
        private const val MAX_CACHE_BYTES = 24 * 1024 * 1024
        private const val ADAPTIVE_MASK_SIZE = 100f
    }
}
