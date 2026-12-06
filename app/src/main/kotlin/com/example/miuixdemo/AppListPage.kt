package com.example.miuixdemo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.example.miuixdemo.ui.AppIcon
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 应用列表页 —— UI 完全照搬 Mishka 的 AppProxyScreen.AppItem。
 *
 * 每一项的结构：
 *   Card（左右 12dp、底部 12dp 间距）
 *     └ BasicComponent
 *         ├ startAction: AppIcon 40dp，右边距 6dp
 *         ├ title:   应用名
 *         ├ summary: 包名
 *         ├ endActions: Checkbox（不是 Switch！用 ToggleableState）
 *         └ onClick: 整行点击也能切换
 *
 * 视觉上和 Mishka 的区别只有一处：它用「选中参与代理」，我们这里语义是「选中参与同步」，
 * 所以默认全选，未选中的不参与清单对比。
 */
@Composable
internal fun AppListPage(
    vm: SyncViewModel,
    contentPadding: PaddingValues,
) {
    val context = LocalContext.current

    if (vm.scanning) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            InfiniteProgressIndicator()
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding(),
        ),
    ) {
        // 标题：显示「已选 / 总数」，和 Mishka 的 app_list 标题一致
        item(key = "apps_title") {
            val selectedCount = remember(vm.apps) {
                vm.apps.count { !it.ignored }
            }
            SmallTitle(
                text = "应用列表（已选 $selectedCount / 共 ${vm.apps.size}）",
            )
        }

        items(
            items = vm.apps,
            key = { it.packageName },
            contentType = { "app" },
        ) { app ->
            AppItem(
                appName = app.label,
                packageName = app.packageName,
                isSelected = !app.ignored,
                onToggle = { vm.toggleIgnore(context, app.packageName) },
            )
        }

        item {
            Spacer(
                Modifier
                    .height(24.dp)
                    .navigationBarsPadding(),
            )
        }
    }
}

/**
 * 单个应用条目 —— 与 Mishka 的 AppItem 一一对应。
 *
 * 注意 Card 的 padding 位置：horizontal 12dp + bottom 12dp，
 * 这样相邻两项之间是 12dp，左右也是 12dp，视觉上和 Mishka 完全一致。
 */
@Composable
private fun AppItem(
    appName: String,
    packageName: String,
    isSelected: Boolean,
    onToggle: () -> Unit,
) {
    Card(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
    ) {
        BasicComponent(
            title = appName,
            summary = packageName,
            startAction = {
                AppIcon(
                    packageName = packageName,
                    modifier = Modifier.padding(end = 6.dp),
                    size = 40.dp,
                )
            },
            endActions = {
                Checkbox(
                    state = if (isSelected) ToggleableState.On else ToggleableState.Off,
                    onClick = onToggle,
                )
            },
            onClick = onToggle,
        )
    }
}
