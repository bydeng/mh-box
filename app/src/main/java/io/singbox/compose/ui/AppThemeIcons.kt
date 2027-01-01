package io.singbox.compose.ui

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import io.singbox.compose.R
import io.singbox.compose.data.AppThemeStyle

/**
 * Signal 主题图标映射：CLASSIC 主题原样返回旧资源，SIGNAL_DESK 主题改用 ic_signal_* 新图标。
 * 旗帜、服务品牌图标、启动图标等不在映射表中，会原样返回。
 */
private val SignalIconOverrides: Map<Int, Int> = mapOf(
    R.drawable.ic_nav_home to R.drawable.ic_signal_nav_home,
    R.drawable.ic_page_home to R.drawable.ic_signal_page_home,
    R.drawable.ic_power to R.drawable.ic_signal_power,
    R.drawable.ic_power_connecting to R.drawable.ic_signal_power_connecting,
    R.drawable.ic_restart to R.drawable.ic_signal_restart,
    R.drawable.ic_sync to R.drawable.ic_signal_sync,
    R.drawable.ic_speed to R.drawable.ic_signal_speed,
    R.drawable.ic_import_config to R.drawable.ic_signal_import_config,
    R.drawable.ic_arrow_up to R.drawable.ic_signal_arrow_up,
    R.drawable.ic_arrow_down to R.drawable.ic_signal_arrow_down,
    R.drawable.ic_arrow_right to R.drawable.ic_signal_arrow_right,
    R.drawable.ic_arrow_forward to R.drawable.ic_signal_arrow_forward,
    R.drawable.ic_arrow_back to R.drawable.ic_signal_arrow_back,
    R.drawable.ic_eye to R.drawable.ic_signal_eye,
    R.drawable.ic_eye_off to R.drawable.ic_signal_eye_off,
    R.drawable.ic_globe to R.drawable.ic_signal_globe,
    R.drawable.ic_ip to R.drawable.ic_signal_ip,
    R.drawable.ic_nav_connections to R.drawable.ic_signal_nav_connections,
    R.drawable.ic_page_link to R.drawable.ic_signal_page_link,
    R.drawable.ic_unlink to R.drawable.ic_signal_unlink,
    R.drawable.ic_nav_nodes to R.drawable.ic_signal_nav_nodes,
    R.drawable.ic_page_nodes to R.drawable.ic_signal_page_nodes,
    R.drawable.ic_nav_routing to R.drawable.ic_signal_nav_routing,
    R.drawable.ic_page_routing to R.drawable.ic_signal_page_routing,
    R.drawable.ic_check to R.drawable.ic_signal_check,
    R.drawable.ic_nav_settings to R.drawable.ic_signal_nav_settings,
    R.drawable.ic_page_settings to R.drawable.ic_signal_page_settings,
    R.drawable.ic_theme_auto to R.drawable.ic_signal_theme_auto,
    R.drawable.ic_theme_light to R.drawable.ic_signal_theme_light,
    R.drawable.ic_theme_dark to R.drawable.ic_signal_theme_dark,
    R.drawable.ic_app_proxy to R.drawable.ic_signal_app_proxy,
    R.drawable.ic_direct to R.drawable.ic_signal_direct,
    R.drawable.ic_network to R.drawable.ic_signal_network,
    R.drawable.ic_wifi to R.drawable.ic_signal_wifi,
    R.drawable.ic_block to R.drawable.ic_signal_block,
    R.drawable.ic_cache to R.drawable.ic_signal_cache,
    R.drawable.ic_delete to R.drawable.ic_signal_delete,
    R.drawable.ic_more to R.drawable.ic_signal_more,
    R.drawable.ic_search to R.drawable.ic_signal_search,
    R.drawable.ic_add to R.drawable.ic_signal_add,
    R.drawable.ic_close to R.drawable.ic_signal_close,
)

@Composable
@ReadOnlyComposable
fun appIconRes(@DrawableRes classicRes: Int): Int {
    val style = LocalAppThemeStyle.current
    if (style != AppThemeStyle.SIGNAL_DESK &&
        style != AppThemeStyle.OBSIDIAN_GLASS &&
        style != AppThemeStyle.SKY_LAVENDER
    ) {
        return classicRes
    }
    return SignalIconOverrides[classicRes] ?: classicRes
}
