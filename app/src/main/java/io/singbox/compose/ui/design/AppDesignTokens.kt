package io.singbox.compose.ui.design

import androidx.compose.ui.unit.dp

/**
 * Shared spacing scale (4dp base) plus semantic aliases for shared chrome.
 *
 * Existing names and values stay intact because pages reference them directly and
 * rely on their exact dimensions. New code should prefer the semantic aliases so a
 * future adjustment happens in one place instead of spreading raw dp literals.
 */
object AppSpacing {
    val None = 0.dp
    val Xs = 4.dp
    val Sm = 8.dp
    val Md = 12.dp
    val Lg = 16.dp
    val Xl = 20.dp
    val Xxl = 24.dp
    val Screen = 16.dp
    val Card = 14.dp

    // Compatibility / semantic aliases. Values match the legacy literals they replace.
    val ScreenHorizontal = Screen
    val BannerHorizontal = Screen
    val BannerInnerHorizontal = Card
    val BannerInnerVertical = 9.dp
    val CardHorizontal = Lg
    val CardVertical = Card
    val DialogHorizontal = Xxl
    val DialogPadding = Xl
    val DialogSectionGap = Sm
    val DialogHeaderGap = Card
    val DialogHeaderTop = 9.dp
    val DialogBottom = 18.dp
    val DialogActionGap = 5.dp
    val DialogStackGap = 6.dp
    val DialogTitleStart = 10.dp
    val CapsuleHorizontal = 10.dp
    val CapsuleVertical = Xs
    val BottomBarHorizontal = 17.dp
    val BottomBarVertical = 6.dp
    val BottomBarInset = 5.dp
    val BottomBarItemVertical = Xs
}

object AppRadii {
    val Badge = 10.dp
    val Chip = 14.dp
    val Card = 16.dp
    val CardLarge = 20.dp
    val Sheet = 24.dp
    val Pill = 999.dp

    /** Shared chrome corners (kept here so dialogs and navigation stay in sync). */
    val Dialog = 28.dp
    val BottomBar = 25.dp
    val BottomBarItem = 19.dp
}

/**
 * Shared chrome baselines. These are minimums: text and actions may grow past
 * them when the user scales the system font instead of being clipped to a fixed height.
 */
object AppControlSizes {
    val CapsuleMinHeight = 34.dp
    val DialogHeaderMinHeight = 42.dp
    val BottomBarMinHeight = 64.dp
    val BottomBarItemMinHeight = 54.dp
}
