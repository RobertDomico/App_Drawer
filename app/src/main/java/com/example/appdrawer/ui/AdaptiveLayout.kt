package com.example.appdrawer.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class DrawerWindowWidthClass {
    COMPACT,
    MEDIUM,
    EXPANDED,
}

@Immutable
data class DrawerLayoutSpec(
    val widthClass: DrawerWindowWidthClass,
    val windowWidth: Dp,
    val windowHeight: Dp,
    val gridColumns: Int,
    val iconSize: Dp,
    val searchBarMaxWidth: Dp,
    val gridMaxWidth: Dp,
    val horizontalPadding: Dp,
    val gridItemSpacing: Dp,
    val folderIconSize: Dp,
    val folderMaxColumns: Int,
    val folderMaxGridHeight: Dp,
    val pickerColumns: Int,
    val showFastScrollerOnHeight: Boolean,
) {
    val isUnfoldedOrLarge: Boolean
        get() = widthClass != DrawerWindowWidthClass.COMPACT
}

private val MEDIUM_WIDTH_BREAKPOINT = 600.dp
private val EXPANDED_WIDTH_BREAKPOINT = 840.dp
private val MIN_FAST_SCROLLER_HEIGHT = 420.dp

fun computeDrawerLayoutSpec(
    baseColumns: Int,
    windowWidth: Dp,
    windowHeight: Dp,
): DrawerLayoutSpec {
    val clampedBase = baseColumns.coerceIn(4, 5)
    val widthClass = when {
        windowWidth >= EXPANDED_WIDTH_BREAKPOINT -> DrawerWindowWidthClass.EXPANDED
        windowWidth >= MEDIUM_WIDTH_BREAKPOINT -> DrawerWindowWidthClass.MEDIUM
        else -> DrawerWindowWidthClass.COMPACT
    }
    val showFastScrollerOnHeight = windowHeight >= MIN_FAST_SCROLLER_HEIGHT

    return when (widthClass) {
        DrawerWindowWidthClass.COMPACT -> DrawerLayoutSpec(
            widthClass = widthClass,
            windowWidth = windowWidth,
            windowHeight = windowHeight,
            gridColumns = clampedBase,
            iconSize = if (clampedBase >= 5) 50.dp else 56.dp,
            searchBarMaxWidth = Dp.Unspecified,
            gridMaxWidth = Dp.Unspecified,
            horizontalPadding = 10.dp,
            gridItemSpacing = 2.dp,
            folderIconSize = 50.dp,
            folderMaxColumns = 4,
            folderMaxGridHeight = (windowHeight * 0.56f).coerceIn(220.dp, 420.dp),
            pickerColumns = 1,
            showFastScrollerOnHeight = showFastScrollerOnHeight,
        )

        DrawerWindowWidthClass.MEDIUM -> DrawerLayoutSpec(
            widthClass = widthClass,
            windowWidth = windowWidth,
            windowHeight = windowHeight,
            gridColumns = clampedBase + 2,
            iconSize = 56.dp,
            searchBarMaxWidth = 560.dp,
            gridMaxWidth = 840.dp,
            horizontalPadding = 24.dp,
            gridItemSpacing = 6.dp,
            folderIconSize = 54.dp,
            folderMaxColumns = 5,
            folderMaxGridHeight = (windowHeight * 0.62f).coerceIn(240.dp, 520.dp),
            pickerColumns = 2,
            showFastScrollerOnHeight = showFastScrollerOnHeight,
        )

        DrawerWindowWidthClass.EXPANDED -> DrawerLayoutSpec(
            widthClass = widthClass,
            windowWidth = windowWidth,
            windowHeight = windowHeight,
            gridColumns = clampedBase + 3,
            iconSize = 58.dp,
            searchBarMaxWidth = 640.dp,
            gridMaxWidth = 1040.dp,
            horizontalPadding = 32.dp,
            gridItemSpacing = 8.dp,
            folderIconSize = 56.dp,
            folderMaxColumns = 5,
            folderMaxGridHeight = (windowHeight * 0.64f).coerceIn(260.dp, 560.dp),
            pickerColumns = 2,
            showFastScrollerOnHeight = showFastScrollerOnHeight,
        )
    }
}

@Composable
fun rememberDrawerLayoutSpec(baseColumns: Int): DrawerLayoutSpec {
    val windowInfo = LocalWindowInfo.current
    val density = LocalDensity.current
    val containerDpSize = windowInfo.containerDpSize
    val windowWidth: Dp
    val windowHeight: Dp
    if (
        containerDpSize.width.value.isFinite() &&
        containerDpSize.height.value.isFinite() &&
        (containerDpSize.width > 0.dp) &&
        (containerDpSize.height > 0.dp)
    ) {
        windowWidth = containerDpSize.width
        windowHeight = containerDpSize.height
    } else {
        val pxSize = windowInfo.containerSize
        windowWidth = with(density) { pxSize.width.coerceAtLeast(1).toDp() }
        windowHeight = with(density) { pxSize.height.coerceAtLeast(1).toDp() }
    }

    return remember(baseColumns, windowWidth, windowHeight) {
        computeDrawerLayoutSpec(
            baseColumns = baseColumns,
            windowWidth = windowWidth,
            windowHeight = windowHeight,
        )
    }
}
