package io.singbox.compose.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.singbox.compose.R
import io.singbox.compose.data.UiSnapshot

/** Configuration library: complete remote mihomo profiles are the only source. */
@Composable
fun NodesScreen(
    snapshot: UiSnapshot,
    externalProfiles: @Composable () -> Unit,
    onOpenExternalImport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 26.dp),
    ) {
        item(key = "config-header") {
            Column(modifier = Modifier.padding(horizontal = AppDimens.ScreenHorizontal)) {
                Spacer(Modifier.height(9.dp))
                ScreenHeader(
                    title = "配置",
                    iconRes = R.drawable.ic_page_nodes,
                    subtitle = if (snapshot.mihomoProfiles.isEmpty()) {
                        "完整 mihomo 配置"
                    } else {
                        "${snapshot.mihomoProfiles.size} 个完整配置"
                    },
                    actions = {
                        HeaderCapsuleButton(
                            text = "导入完整配置",
                            onClick = onOpenExternalImport,
                            iconRes = R.drawable.ic_add,
                            primary = true,
                        )
                    },
                )
                Spacer(Modifier.height(12.dp))
            }
        }
        item(key = "config-profiles") {
            Box(
                modifier = Modifier.padding(horizontal = AppDimens.ScreenHorizontal),
            ) {
                externalProfiles()
            }
        }
    }
}
