package com.example.miuixdemo

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 首页：已安装应用列表（对标 LibChecker 的列表观感）。
 *
 * 每条显示：应用名 / 包名 / 版本，右侧一个 Switch 用来标记「忽略」——
 * 被忽略的包不参与同步对比。
 */
@Composable
internal fun AppListPage(
    vm: SyncViewModel,
    contentPadding: PaddingValues,
) {
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 4.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
        ),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "已安装 " + vm.apps.size + " 个",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.weight(1f),
                )
                if (vm.scanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                }
            }
        }

        if (vm.apps.isEmpty() && !vm.scanning) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    insideMargin = PaddingValues(16.dp),
                    colors = CardDefaults.defaultColors(
                        color = MiuixTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                    ),
                ) {
                    Text(
                        text = "一个应用都没扫到。",
                        style = MiuixTheme.textStyles.headline2,
                        color = MiuixTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "QUERY_ALL_PACKAGES 是普通权限，安装后自动生效、不会弹窗，所以这不是「忘了申请」。\n\n" +
                            "如果这里一直是空的，通常是系统对这个权限做了限制。" +
                            "请到 系统设置 → 应用 → APK 同步器，确认权限没有被关掉；" +
                            "部分系统还需要在「特殊应用权限」里单独允许。",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = com.example.miuixdemo.permission.PackageVisibility.describe(context),
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }

        items(vm.apps, key = { it.packageName }) { app ->
            AppRow(
                label = app.label,
                packageName = app.packageName,
                version = app.versionName ?: app.versionCode.toString(),
                isSystem = app.isSystem,
                ignored = app.ignored,
                onToggleIgnore = { vm.toggleIgnore(context, app.packageName) },
            )
        }
    }
}

@Composable
private fun AppRow(
    label: String,
    packageName: String,
    version: String,
    isSystem: Boolean,
    ignored: Boolean,
    onToggleIgnore: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp),
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        colors = CardDefaults.defaultColors(
            // 被忽略的条目变暗，一眼能看出来
            color = if (ignored) {
                MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.45f)
            } else {
                MiuixTheme.colorScheme.surfaceContainer
            },
        ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = label,
                        style = MiuixTheme.textStyles.headline2,
                        color = if (ignored) {
                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                        } else {
                            MiuixTheme.colorScheme.onSurface
                        },
                    )
                    if (isSystem) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "系统",
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = packageName,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Text(
                    text = "v" + version,
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Switch(
                    checked = ignored,
                    onCheckedChange = { onToggleIgnore() },
                )
                Text(
                    text = "忽略",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}
