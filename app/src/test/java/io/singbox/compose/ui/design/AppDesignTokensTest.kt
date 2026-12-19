package io.singbox.compose.ui.design

import androidx.compose.ui.unit.dp
import io.singbox.compose.ui.AppDimens
import io.singbox.compose.ui.shouldStackInlineActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppDesignTokensTest {
    @Test
    fun spacingScaleKeepsLegacyValuesAndSemanticAliases() {
        assertEquals(0.dp, AppSpacing.None)
        assertEquals(4.dp, AppSpacing.Xs)
        assertEquals(8.dp, AppSpacing.Sm)
        assertEquals(12.dp, AppSpacing.Md)
        assertEquals(16.dp, AppSpacing.Lg)
        assertEquals(20.dp, AppSpacing.Xl)
        assertEquals(24.dp, AppSpacing.Xxl)
        assertEquals(16.dp, AppSpacing.Screen)
        assertEquals(14.dp, AppSpacing.Card)

        assertEquals(AppSpacing.Screen, AppSpacing.ScreenHorizontal)
        assertEquals(16.dp, AppSpacing.BannerHorizontal)
        assertEquals(AppSpacing.Lg, AppSpacing.CardHorizontal)
        assertEquals(AppSpacing.Card, AppSpacing.CardVertical)
        assertEquals(AppSpacing.Xxl, AppSpacing.DialogHorizontal)
        assertEquals(AppSpacing.Xl, AppSpacing.DialogPadding)
        assertEquals(AppSpacing.Sm, AppSpacing.DialogSectionGap)
        assertEquals(AppSpacing.Card, AppSpacing.DialogHeaderGap)
        assertEquals(5.dp, AppSpacing.DialogActionGap)
        assertEquals(5.dp, AppSpacing.BottomBarInset)
    }

    @Test
    fun radiiKeepLegacyValuesAndSharedChromeCorners() {
        assertEquals(10.dp, AppRadii.Badge)
        assertEquals(14.dp, AppRadii.Chip)
        assertEquals(16.dp, AppRadii.Card)
        assertEquals(20.dp, AppRadii.CardLarge)
        assertEquals(24.dp, AppRadii.Sheet)
        assertEquals(999.dp, AppRadii.Pill)
        assertEquals(28.dp, AppRadii.Dialog)
        assertEquals(25.dp, AppRadii.BottomBar)
        assertEquals(19.dp, AppRadii.BottomBarItem)
        assertTrue(AppRadii.Badge < AppRadii.Chip)
        assertTrue(AppRadii.Chip < AppRadii.Card)
        assertTrue(AppRadii.Card < AppRadii.CardLarge)
        assertTrue(AppRadii.CardLarge < AppRadii.Sheet)
        assertTrue(AppRadii.Sheet < AppRadii.Dialog)
    }

    @Test
    fun legacyAppDimensDelegateToSharedTokensWithoutApiChanges() {
        assertEquals(AppSpacing.Screen, AppDimens.ScreenHorizontal)
        assertEquals(AppSpacing.Md, AppDimens.SectionSpacing)
        assertEquals(AppSpacing.Xs, AppDimens.ListSpacing)
        assertEquals(AppRadii.Card, AppDimens.CardCorner)
        assertEquals(AppRadii.CardLarge, AppDimens.LargeCardCorner)
        assertEquals(AppRadii.Chip, AppDimens.ChipCorner)
        assertEquals(AppRadii.Badge, AppDimens.BadgeCorner)
        assertEquals(AppRadii.Dialog, AppDimens.DialogCorner)
        assertEquals(AppSpacing.DialogPadding, AppDimens.DialogPadding)
        assertEquals(AppSpacing.DialogHorizontal, AppDimens.DialogHorizontalPadding)
        assertEquals(AppRadii.BottomBar, AppDimens.BottomBarCorner)
        assertEquals(AppRadii.BottomBarItem, AppDimens.BottomBarItemCorner)
        assertEquals(1.dp, AppDimens.BorderWidth)
        assertEquals(2.dp, AppDimens.CardElevation)
    }

    @Test
    fun sharedControlMinimumsKeepLegacyDefaultSizes() {
        assertEquals(34.dp, AppControlSizes.CapsuleMinHeight)
        assertEquals(42.dp, AppControlSizes.DialogHeaderMinHeight)
        assertEquals(64.dp, AppControlSizes.BottomBarMinHeight)
        assertTrue(AppControlSizes.DialogHeaderMinHeight >= AppControlSizes.CapsuleMinHeight)
        assertTrue(AppControlSizes.BottomBarMinHeight > AppControlSizes.DialogHeaderMinHeight)
    }

    @Test
    fun inlineActionsStayInlineAtDefaultScaleAndNormalPhoneWidth() {
        // 360dp phone minus 16dp dialog side padding = 328dp content width.
        assertFalse(shouldStackInlineActions(328.dp, fontScale = 1f, minInlineWidth = 280.dp))
        // 320dp phone minus 32dp side padding = 288dp, still above the dialog threshold.
        assertFalse(shouldStackInlineActions(288.dp, fontScale = 1f, minInlineWidth = 280.dp))
        // 360dp phone banner content: 360 - 2*16 outer - 2*14 inner = 300dp.
        assertFalse(shouldStackInlineActions(300.dp, fontScale = 1f, minInlineWidth = 240.dp))
    }

    @Test
    fun inlineActionsStackAtLargeFontScaleOrNarrowWidth() {
        assertFalse(shouldStackInlineActions(328.dp, fontScale = 1.2f, minInlineWidth = 280.dp))
        assertTrue(shouldStackInlineActions(328.dp, fontScale = 1.21f, minInlineWidth = 280.dp))
        assertTrue(shouldStackInlineActions(279.dp, fontScale = 1f, minInlineWidth = 280.dp))
        assertTrue(shouldStackInlineActions(239.dp, fontScale = 1f, minInlineWidth = 240.dp))
        assertTrue(shouldStackInlineActions(300.dp, fontScale = 2f, minInlineWidth = 240.dp))
    }
}
