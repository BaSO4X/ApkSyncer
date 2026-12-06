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
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 同步页：分享 / 接收 两条纯文件通道。
 *
 * 全部走系统分享 + MiShare 目录，不再起 HTTP 服务，也不用填 IP。
 *   A 手机：勾选应用 -> 打包 zip -> 系统分享 -> 选「小米互传」发出去
 *   B 手机：小米互传接收 -> 落到 Download/MiShare -> 本页扫描 -> 一键 root 静默安装
 */
@Composable
internal fun SyncPage(
    vm: SyncViewModel,
    contentPadding: PaddingValues,
) {
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        vm.checkRoot()
        vm.scanMiShare()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
        ),
    ) {
        // ---------- root 状态 ----------
        item {
            SmallTitle(text = "环境")
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                insideMargin = PaddingValues(16.dp),
                colors = CardDefaults.defaultColors(
                    color = if (vm.rootAvailable) {
                        MiuixTheme.colorScheme.surfaceContainer
                    } else {
                        MiuixTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                    },
                ),
            ) {
                Text(
                    text = if (vm.rootAvailable) {
                        "root 可用（KernelSU / Magisk）"
                    } else {
                        "root 不可用。接收端需要 root 才能读取 MiShare 并静默安装。"
                    },
                    style = MiuixTheme.textStyles.body2,
                    color = if (vm.rootAvailable) {
                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                    } else {
                        MiuixTheme.colorScheme.error
                    },
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "MiShare 目录权限是 0770，属主是分享方 App 的 uid，" +
                        "普通 App 读不到，只能靠 root 访问。",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }

        // ---------- 发送 ----------
        item {
            SmallTitle(text = "① 发送：打包本机应用")
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                insideMargin = PaddingValues(16.dp),
            ) {
                Text(
                    text = "把选中的应用打成 zip，调起系统分享，选「小米互传」发到另一台手机。",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        // 默认打包所有第三方非忽略应用
                        val pkgs = vm.apps
                            .filterNot { it.ignored || it.isSystem }
                            .map { it.packageName }
                            .take(30)
                        vm.sharePackages(context, pkgs)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text(text = "打包第三方应用并分享")
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "（当前实现取前 30 个第三方非忽略应用，避免一次打包过大）",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }

        // ---------- 接收 ----------
        item {
            SmallTitle(text = "② 接收：扫描 MiShare")
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                insideMargin = PaddingValues(16.dp),
            ) {
                Text(
                    text = "用小米互传收到 zip 后，它在 Download/MiShare 里。点下面扫描，再一键安装。",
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

        // ---------- 找到的 zip ----------
        if (vm.receivedZips.isNotEmpty()) {
            item { SmallTitle(text = "MiShare 里的 zip") }
            items(vm.receivedZips, key = { it.path }) { f ->
                SharedFileRow(
                    name = f.name,
                    sizeText = f.sizeText,
                    time = f.modifiedTime,
                    actionText = "解压并安装",
                    onAction = { vm.expandZip(context, f) },
                    onDelete = { vm.deleteShared(f) },
                )
            }
        }

        // ---------- 找到的 apk ----------
        if (vm.receivedApks.isNotEmpty()) {
            item { SmallTitle(text = "MiShare 里的 apk") }
            items(vm.receivedApks, key = { it.path }) { f ->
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
            Text(
                text = name,
                style = MiuixTheme.textStyles.headline2,
                maxLines = 2,
            )
            Spacer(Modifier.height(2.dp))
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
