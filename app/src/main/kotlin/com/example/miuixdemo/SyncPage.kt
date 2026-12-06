package com.example.miuixdemo

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.miuixdemo.data.DiffItem
import com.example.miuixdemo.data.DiffKind
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 同步页：清单对比 + APK 传输（两个独立功能）。
 *
 * 主流程（清单对比，轻量）：
 *   A 导出清单 -> 系统分享 -> 小米互传
 *   B 收到 .apklist.json -> 扫描 MiShare -> 对比 -> 列出所有差异
 *
 * 次要功能（APK 传输，保留）：
 *   按需打包 APK 成 zip 分享，收到后 root 静默安装
 */
@Composable
internal fun SyncPage(
    vm: SyncViewModel,
    contentPadding: PaddingValues,
) {
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        vm.checkRoot()
        vm.loadDeviceName(context)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
        ),
    ) {
        // ---------- 设备名 ----------
        item {
            SmallTitle(text = "① 这台手机叫什么")
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                insideMargin = PaddingValues(16.dp),
            ) {
                Text(
                    text = "给这台手机起个名字。导出清单时会把名字写进去，" +
                        "对方的对比结果里就能看出这是谁的清单。",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(10.dp))
                TextField(
                    value = vm.deviceName,
                    onValueChange = { vm.setDeviceName(context, it) },
                    label = "例如：我的 15 Pro",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                )
            }
        }

        // ---------- 导出清单 ----------
        item {
            SmallTitle(text = "② 导出清单并分享")
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                insideMargin = PaddingValues(16.dp),
            ) {
                Text(
                    text = "清单只含包名、版本名、版本号，几十 KB。" +
                        "导出后用小米互传发到另一台手机。",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { vm.exportManifest(context) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text(text = "导出并分享清单")
                }
            }
        }

        // ---------- 接收清单并对比 ----------
        item {
            SmallTitle(text = "③ 接收清单并对比")
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                insideMargin = PaddingValues(16.dp),
            ) {
                Text(
                    text = "对方发来的 .apklist.json 会落在 Download/MiShare。" +
                        "扫描后点它就能对比。",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(12.dp))
                Row {
                    Button(
                        onClick = { vm.scanMiShare() },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColorsPrimary(),
                    ) {
                        Text(text = "扫描 MiShare")
                    }
                    if (vm.diff != null) {
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { vm.clearDiff() },
                            modifier = Modifier.width(88.dp),
                            colors = ButtonDefaults.buttonColors(),
                        ) {
                            Text(text = "清除结果")
                        }
                    }
                }

                if (vm.statusText.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = vm.statusText,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                if (vm.progress > 0f && vm.progress < 1f) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { vm.progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                vm.errorText?.let { err ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = err,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.error,
                    )
                }
            }
        }

        // ---------- 找到的清单 ----------
        if (vm.receivedManifests.isNotEmpty()) {
            item { SmallTitle(text = "MiShare 里的清单") }
            items(vm.receivedManifests, key = { it.path }) { f ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 3.dp),
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    colors = CardDefaults.defaultColors(
                        color = MiuixTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                    ),
                    onClick = { vm.compareWith(context, f) },
                ) {
                    Text(
                        text = f.name,
                        style = MiuixTheme.textStyles.headline2,
                        maxLines = 2,
                    )
                    Text(
                        text = f.sizeText + "  ·  " + f.modifiedTime,
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "点击对比",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.primary,
                    )
                }
            }
        }

        // ---------- 对比结果 ----------
        vm.diff?.let { result ->
            item {
                SmallTitle(text = "对比结果")
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    insideMargin = PaddingValues(16.dp),
                ) {
                    Text(
                        text = "本机：${vm.deviceName}",
                        style = MiuixTheme.textStyles.headline2,
                    )
                    Text(
                        text = "对方：${result.remoteDevice}",
                        style = MiuixTheme.textStyles.headline2,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "共 ${result.items.size} 处差异",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(10.dp))
                    DiffSummaryRow("本机独有", result.onlyLocal.size, MiuixTheme.colorScheme.primary)
                    DiffSummaryRow("对方独有", result.onlyRemote.size, MiuixTheme.colorScheme.error)
                    DiffSummaryRow("本机版本更高", result.localNewer.size, MiuixTheme.colorScheme.primary)
                    DiffSummaryRow("对方版本更高", result.remoteNewer.size, MiuixTheme.colorScheme.error)
                }
            }

            if (result.items.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        insideMargin = PaddingValues(16.dp),
                    ) {
                        Text(
                            text = "两台手机的应用完全一致，没有差异。",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }

            items(result.items, key = { it.packageName + it.kind.name }) { d ->
                DiffRow(d)
            }

            // APK 打包入口（基于对比结果）
            if (result.toSend.isNotEmpty()) {
                item {
                    SmallTitle(text = "把差异打成 APK 包")
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        insideMargin = PaddingValues(16.dp),
                    ) {
                        Text(
                            text = "可以推给对方的：${result.toSend.size} 个" +
                                "（本机独有 + 本机版本更高）",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = {
                                vm.shareApkZip(context, result.toSend.map { it.packageName })
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColorsPrimary(),
                        ) {
                            Text(text = "打包这些 APK 并分享")
                        }
                    }
                }
            }
        }

        // ---------- 已收到的 APK 包（保留功能） ----------
        if (vm.receivedZips.isNotEmpty() || vm.receivedApks.isNotEmpty()) {
            item { SmallTitle(text = "MiShare 里的安装包") }
            items(vm.receivedZips, key = { it.path }) { f ->
                SharedFileRow(
                    name = f.name,
                    sizeText = f.sizeText,
                    time = f.modifiedTime,
                    actionText = "解压并安装",
                    onAction = { vm.expandZipAndInstall(context, f) },
                    onDelete = { vm.deleteShared(f) },
                )
            }
            items(vm.receivedApks, key = { "apk_" + it.path }) { f ->
                SharedFileRow(
                    name = f.name,
                    sizeText = f.sizeText,
                    time = f.modifiedTime,
                    actionText = "安装",
                    onAction = { vm.installApk(f) },
                    onDelete = { vm.deleteShared(f) },
                )
            }
        }
    }
}

@Composable
private fun DiffSummaryRow(label: String, count: Int, color: androidx.compose.ui.graphics.Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = count.toString(),
            style = MiuixTheme.textStyles.footnote1,
            color = if (count > 0) color else MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

@Composable
private fun DiffRow(d: DiffItem) {
    val (tag, color) = when (d.kind) {
        DiffKind.OnlyLocal -> "本机独有" to MiuixTheme.colorScheme.primary
        DiffKind.OnlyRemote -> "对方独有" to MiuixTheme.colorScheme.error
        DiffKind.LocalNewer -> "本机更新" to MiuixTheme.colorScheme.primary
        DiffKind.RemoteNewer -> "对方更新" to MiuixTheme.colorScheme.error
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp),
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        colors = CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = d.label, style = MiuixTheme.textStyles.headline2)
                Text(
                    text = d.packageName,
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "本机 ${d.localVersionText}  ·  对方 ${d.remoteVersionText}",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            Text(text = tag, style = MiuixTheme.textStyles.footnote1, color = color)
        }
    }
}

@Composable
private fun SharedFileRow(
    name: String,
    sizeText: String,
    time: String,
    actionText: String,
    onAction: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp),
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        colors = CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column {
            Text(text = name, style = MiuixTheme.textStyles.headline2, maxLines = 2)
            Text(
                text = sizeText + "  ·  " + time,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = onAction,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text(text = actionText)
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onDelete,
                    modifier = Modifier.width(80.dp),
                    colors = ButtonDefaults.buttonColors(),
                ) {
                    Text(text = "删除")
                }
            }
        }
    }
}
