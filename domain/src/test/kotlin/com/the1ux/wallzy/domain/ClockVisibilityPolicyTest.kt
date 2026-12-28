package com.the1ux.wallzy.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClockVisibilityPolicyTest {
    @Test
    fun `home clock is hidden on the lock screen only`() {
        assertTrue(ClockVisibility.HOME.isVisibleOn(WallpaperSurface.HOME))
        assertTrue(ClockVisibility.HOME.isVisibleOn(WallpaperSurface.PREVIEW))
        assertFalse(ClockVisibility.HOME.isVisibleOn(WallpaperSurface.LOCK))
    }

    @Test
    fun `lock clock is hidden on the home screen only`() {
        assertFalse(ClockVisibility.LOCK.isVisibleOn(WallpaperSurface.HOME))
        assertTrue(ClockVisibility.LOCK.isVisibleOn(WallpaperSurface.LOCK))
    }

    @Test
    fun `a dedicated home engine ignores the keyguard`() {
        assertEquals(WallpaperSurface.HOME, resolveSurface(false, homeFlag = true, lockFlag = false, keyguardLocked = true))
    }

    @Test
    fun `a shared engine follows the keyguard`() {
        assertEquals(WallpaperSurface.LOCK, resolveSurface(false, true, true, keyguardLocked = true))
        assertEquals(WallpaperSurface.HOME, resolveSurface(false, true, true, keyguardLocked = false))
        assertEquals(WallpaperSurface.HOME, resolveSurface(false, false, false, keyguardLocked = false))
    }
}
