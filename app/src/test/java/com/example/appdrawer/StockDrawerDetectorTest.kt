package com.example.appdrawer

import com.example.appdrawer.data.AccessibilityNodeSnapshot
import com.example.appdrawer.data.StockDrawerTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StockDrawerDetectorTest {

    private val screenW = 1080
    private val screenH = 2400
    private val statusBarH = 120

    @Test
    fun resourceEntryName_extractsLowercasedIdAfterDelimiter() {
        assertEquals(
            "apps_view",
            StockDrawerTracker.resourceEntryName("com.google.android.apps.nexuslauncher:id/apps_view"),
        )
        assertEquals(
            "apps_list_view",
            StockDrawerTracker.resourceEntryName("com.google.android.apps.nexuslauncher:id/APPS_LIST_VIEW"),
        )
        assertNull(StockDrawerTracker.resourceEntryName(null))
        assertNull(StockDrawerTracker.resourceEntryName("com.example.launcher"))
    }

    @Test
    fun inspect_tracksRisingPixelDrawerMidSwipeAndMarksNotSettled() {
        val nodes = listOf(
            AccessibilityNodeSnapshot(
                viewIdResourceName = "com.google.android.apps.nexuslauncher:id/apps_view",
                className = "android.widget.RelativeLayout",
                isVisibleToUser = true,
                isFocused = false,
                left = 0,
                top = 1200,
                right = screenW,
                bottom = screenH,
            ),
            AccessibilityNodeSnapshot(
                viewIdResourceName = "com.google.android.apps.nexuslauncher:id/apps_list_view",
                className = "androidx.recyclerview.widget.RecyclerView",
                isVisibleToUser = true,
                isFocused = false,
                left = 0,
                top = 1520,
                right = screenW,
                bottom = screenH,
            ),
        )

        val sample = StockDrawerTracker.inspect(nodes, screenW, screenH, statusBarH)
        assertTrue(sample.isVisible)
        assertEquals(1200, sample.estimatedTopPx)
        assertFalse(sample.isSettledOpen)
    }

    @Test
    fun inspect_detectsSettledOpenWhenPixelContainerReachesTop() {
        val nodes = listOf(
            AccessibilityNodeSnapshot(
                viewIdResourceName = "com.google.android.apps.nexuslauncher:id/apps_view",
                className = "android.widget.RelativeLayout",
                isVisibleToUser = true,
                isFocused = false,
                left = 0,
                top = 0,
                right = screenW,
                bottom = screenH,
            ),
            AccessibilityNodeSnapshot(
                viewIdResourceName = "com.google.android.apps.nexuslauncher:id/apps_list_view",
                className = "androidx.recyclerview.widget.RecyclerView",
                isVisibleToUser = true,
                isFocused = false,
                left = 0,
                top = 340,
                right = screenW,
                bottom = screenH,
            ),
        )

        val sample = StockDrawerTracker.inspect(nodes, screenW, screenH, statusBarH)
        assertTrue(sample.isVisible)
        assertEquals(0, sample.estimatedTopPx)
        assertTrue(sample.isSettledOpen)
    }

    @Test
    fun inspect_fallsBackToListEstimateWhenContainerIsStaticZeroWhileListIsAtBottom() {
        val nodes = listOf(
            AccessibilityNodeSnapshot(
                viewIdResourceName = "com.google.android.apps.nexuslauncher:id/apps_view",
                className = "android.widget.RelativeLayout",
                isVisibleToUser = true,
                isFocused = false,
                left = 0,
                top = 0,
                right = screenW,
                bottom = screenH,
            ),
            AccessibilityNodeSnapshot(
                viewIdResourceName = "com.google.android.apps.nexuslauncher:id/apps_list_view",
                className = "androidx.recyclerview.widget.RecyclerView",
                isVisibleToUser = true,
                isFocused = false,
                left = 0,
                top = 2000,
                right = screenW,
                bottom = screenH,
            ),
        )

        val sample = StockDrawerTracker.inspect(nodes, screenW, screenH, statusBarH)
        assertTrue(sample.isVisible)
        assertTrue(sample.estimatedTopPx > 1400)
        assertFalse(sample.isSettledOpen)
    }

    @Test
    fun inspect_returnsHiddenOnHomeScreenOrWhenRecentsIsOpen() {
        val homeScreenOnlyContainer = listOf(
            AccessibilityNodeSnapshot(
                viewIdResourceName = "com.google.android.apps.nexuslauncher:id/apps_view",
                className = "android.widget.RelativeLayout",
                isVisibleToUser = true,
                isFocused = false,
                left = 0,
                top = 0,
                right = screenW,
                bottom = screenH,
            ),
        )
        assertFalse(StockDrawerTracker.inspect(homeScreenOnlyContainer, screenW, screenH, statusBarH).isVisible)

        // Rising apps_view at bottom of screen catches frame 1 of swipe-up immediately
        val risingContainer = listOf(
            AccessibilityNodeSnapshot(
                viewIdResourceName = "com.google.android.apps.nexuslauncher:id/apps_view",
                className = "android.widget.RelativeLayout",
                isVisibleToUser = true,
                isFocused = false,
                left = 0,
                top = screenH - 40,
                right = screenW,
                bottom = screenH,
            ),
        )
        val risingSample = StockDrawerTracker.inspect(risingContainer, screenW, screenH, statusBarH)
        assertTrue(risingSample.isVisible)
        assertEquals(screenH - 40, risingSample.estimatedTopPx)
        assertFalse(risingSample.isSettledOpen)

        val recentsNodes = listOf(
            AccessibilityNodeSnapshot(
                viewIdResourceName = "com.google.android.apps.nexuslauncher:id/overview_panel",
                className = "android.view.ViewGroup",
                isVisibleToUser = true,
                isFocused = false,
                left = 0,
                top = 200,
                right = screenW,
                bottom = 2000,
            ),
            AccessibilityNodeSnapshot(
                viewIdResourceName = "com.google.android.apps.nexuslauncher:id/apps_list_view",
                className = "androidx.recyclerview.widget.RecyclerView",
                isVisibleToUser = true,
                isFocused = false,
                left = 0,
                top = 280,
                right = screenW,
                bottom = screenH,
            ),
        )
        assertFalse(StockDrawerTracker.inspect(recentsNodes, screenW, screenH, statusBarH).isVisible)
    }

    @Test
    fun overlayPredictionAndFastFlickCommit_leadAheadOfBinderLag() {
        val leadPx = 160f
        val predicted = StockDrawerTracker.computeOverlayTargetTopPx(
            estimatedTopPx = 1000,
            upwardSpeedPxPerMs = 2.5f,
            topCoverLeadPx = leadPx,
            velocityLeadMs = 38f,
        )
        assertEquals(1000f - 160f - 95f, predicted, 0.5f)
        assertEquals(
            0f,
            StockDrawerTracker.computeOverlayTargetTopPx(
                estimatedTopPx = 100,
                upwardSpeedPxPerMs = 3f,
                topCoverLeadPx = leadPx,
            ),
            0.01f,
        )

        assertTrue(
            StockDrawerTracker.shouldCommitFastFlick(
                estimatedTopPx = 1400,
                screenHeightPx = screenH,
                upwardSpeedPxPerMs = 0f,
                isFirstFrame = true,
            ),
        )
        assertFalse(
            StockDrawerTracker.shouldCommitFastFlick(
                estimatedTopPx = 2100,
                screenHeightPx = screenH,
                upwardSpeedPxPerMs = 0.5f,
                isFirstFrame = false,
            ),
        )
        assertTrue(
            StockDrawerTracker.shouldCommitFastFlick(
                estimatedTopPx = 1900,
                screenHeightPx = screenH,
                upwardSpeedPxPerMs = 2.2f,
                isFirstFrame = false,
            ),
        )
    }
}
