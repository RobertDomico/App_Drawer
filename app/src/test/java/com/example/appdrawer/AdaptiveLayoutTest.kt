package com.example.appdrawer

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.appdrawer.ui.DrawerWindowWidthClass
import com.example.appdrawer.ui.computeDrawerLayoutSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveLayoutTest {

    @Test
    fun compactPhone_usesBaseColumnsAndSingleColumnPicker() {
        val spec4 = computeDrawerLayoutSpec(
            baseColumns = 4,
            windowWidth = 412.dp,
            windowHeight = 893.dp,
        )
        assertEquals(DrawerWindowWidthClass.COMPACT, spec4.widthClass)
        assertFalse(spec4.isUnfoldedOrLarge)
        assertEquals(4, spec4.gridColumns)
        assertEquals(60.dp, spec4.iconSize)
        assertEquals(Dp.Unspecified, spec4.searchBarMaxWidth)
        assertEquals(4, spec4.folderMaxColumns)
        assertEquals(1, spec4.pickerColumns)
        assertTrue(spec4.showFastScrollerOnHeight)

        val spec5 = computeDrawerLayoutSpec(
            baseColumns = 5,
            windowWidth = 412.dp,
            windowHeight = 893.dp,
        )
        assertEquals(5, spec5.gridColumns)
        assertEquals(56.dp, spec5.iconSize)
    }

    @Test
    fun unfoldedFoldable_expandsColumnsConstrainsSearchBarAndUsesTwoColumnPickers() {
        val spec4 = computeDrawerLayoutSpec(
            baseColumns = 4,
            windowWidth = 800.dp,
            windowHeight = 760.dp,
        )
        assertEquals(DrawerWindowWidthClass.MEDIUM, spec4.widthClass)
        assertTrue(spec4.isUnfoldedOrLarge)
        assertEquals(6, spec4.gridColumns)
        assertEquals(560.dp, spec4.searchBarMaxWidth)
        assertEquals(5, spec4.folderMaxColumns)
        assertEquals(2, spec4.pickerColumns)
        assertTrue(spec4.showFastScrollerOnHeight)

        val spec5 = computeDrawerLayoutSpec(
            baseColumns = 5,
            windowWidth = 800.dp,
            windowHeight = 760.dp,
        )
        assertEquals(7, spec5.gridColumns)
    }

    @Test
    fun expandedTabletOrLandscape_scalesColumnsAndHandlesShortHeight() {
        val tablet = computeDrawerLayoutSpec(
            baseColumns = 5,
            windowWidth = 1024.dp,
            windowHeight = 768.dp,
        )
        assertEquals(DrawerWindowWidthClass.EXPANDED, tablet.widthClass)
        assertTrue(tablet.isUnfoldedOrLarge)
        assertEquals(8, tablet.gridColumns)
        assertEquals(640.dp, tablet.searchBarMaxWidth)
        assertEquals(1040.dp, tablet.gridMaxWidth)
        assertEquals(5, tablet.folderMaxColumns)
        assertEquals(2, tablet.pickerColumns)
        assertTrue(tablet.showFastScrollerOnHeight)

        val landscapePhone = computeDrawerLayoutSpec(
            baseColumns = 4,
            windowWidth = 893.dp,
            windowHeight = 380.dp,
        )
        assertEquals(DrawerWindowWidthClass.EXPANDED, landscapePhone.widthClass)
        assertEquals(7, landscapePhone.gridColumns)
        assertFalse(landscapePhone.showFastScrollerOnHeight)
        assertTrue(landscapePhone.folderMaxGridHeight >= 260.dp)
    }

    @Test
    fun iconSizePercent_scalesIconsAndClampsToSafeBounds() {
        val smaller = computeDrawerLayoutSpec(
            baseColumns = 5,
            windowWidth = 412.dp,
            windowHeight = 893.dp,
            iconSizePercent = 85,
        )
        assertEquals(56.dp * 0.85f, smaller.iconSize)
        assertEquals(56.dp * 0.85f, smaller.folderIconSize)

        val larger = computeDrawerLayoutSpec(
            baseColumns = 5,
            windowWidth = 412.dp,
            windowHeight = 893.dp,
            iconSizePercent = 120,
        )
        assertTrue(larger.iconSize > 56.dp)
        assertTrue(larger.iconSize <= 70.dp)

        // Out-of-range values are safely clamped to 80%..120%
        val clampedLow = computeDrawerLayoutSpec(
            baseColumns = 5,
            windowWidth = 412.dp,
            windowHeight = 893.dp,
            iconSizePercent = 30,
        )
        assertEquals(56.dp * 0.80f, clampedLow.iconSize)
    }
}
