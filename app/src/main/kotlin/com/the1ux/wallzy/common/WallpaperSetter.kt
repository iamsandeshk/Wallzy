package com.the1ux.wallzy.common

import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import com.the1ux.wallzy.engine.service.DepthWallpaperService

/** Talks to Android's live wallpaper picker. Apps cannot set a live wallpaper without it. */
object WallpaperSetter {
    /** True when Wallzy is already the wallpaper, so new layers appear without asking again. */
    fun isActive(context: Context): Boolean {
        val manager = WallpaperManager.getInstance(context)
        if (manager.wallpaperInfo?.packageName == context.packageName) return true
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            manager.getWallpaperInfo(WallpaperManager.FLAG_LOCK)?.packageName == context.packageName
    }

    /** Returns false when the phone has no live wallpaper picker. */
    fun openPicker(context: Context): Boolean {
        val direct = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(
            WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
            ComponentName(context, DepthWallpaperService::class.java),
        )
        return listOf(direct, Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)).any { intent ->
            try {
                context.startActivity(intent)
                true
            } catch (_: ActivityNotFoundException) {
                false
            } catch (_: SecurityException) {
                false // Some manufacturers lock the direct route but keep the chooser.
            }
        }
    }
}
