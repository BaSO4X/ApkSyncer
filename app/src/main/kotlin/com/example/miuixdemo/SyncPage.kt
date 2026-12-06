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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.miuixdemo.data.DiffItem
import com.example.miuixdemo.permission.LocalNetworkPermission
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 同步页：三块内容
 *   1. 本机服务端：开启后对方能连过来
 *   2. 连接对方：填 IP -> 拉清单 -> 对比
 *   3. 差异列表：分类展示，并提供下载 / 打包分享
 */
@Composable
internal fun SyncPage(
    vm: SyncViewModel,
    contentPadding: PaddingValues,
) {
    val context = LocalContext.current

    // Android 17 的局域网权限申请器
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val granted = result.values.all { it } || result.isEmpty()
        vm.onPermissionResult(
            LocalNetworkPermission.isGranted(context) || granted,
        )
    }

    // 进页面时刷新一次权限状态
    LaunchedEffect(Unit) {
        vm.refreshPermissionState(context)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
        ),
    ) {
        // ---------- 0. 局域网权限（Android 17 必需） ----------
        if (LocalNetworkPermission.isRequired) {
            item {
                SmallTitle(text = "局域网权限")
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    insideMargin = PaddingValues(16.dp),
                    colors = CardDefaults.defaultColors(
                        color = if (vm.localNetworkGranted) {
                            MiuixTheme.colorScheme.surfaceContainer
                        } else {
                            MiuixTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
                        },
                    ),
                ) {
                    Text(
                        text = if (vm.localNetworkGranted) {
                            "已获得局域网权限，可以正常同步。"
                        } else {
                            "Android 17 起，App 默认被禁止访问局域网。" +
                                "没有这个权限，起服务和对端连接都会被系统拦掉。"
                        },
                        style = MiuixTheme.textStyles.body2,
                        color = if (vm.localNetworkGranted) {
                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                        } else {
                            MiuixTheme.colorScheme.error
                        },
                    )
                    if (!vm.localNetworkGranted) {
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = {
                                permissionLauncher.launch(
                                    LocalNetworkPermission.permissionArray(),
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColorsPrimary(),
                        ) {
                            Text(text = "申请局域网权限")
                        }
                    }
                }
            }
        }

        // ---------- 1. 本机服务端 ----------
        item {
            SmallTitle(text = "① 本机作为发送端")
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                insideMargin = PaddingValues(16.dp),
            ) {
                Text(
                    text = if (vm.serverRunning) {
                        "服务已开启，让对方填这个地址："
                    } else {
                        "开启后，另一台手机可以连过来拉清单和 APK。"
                    },
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                if (vm.serverRunning && vm.serverIp != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = vm.serverIp + ":" + vm.serverPort,
                        style = MiuixTheme.textStyles.title3,
                        color = MiuixTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "两台手机必须在同一个 WiFi 下",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        if (vm.serverRunning) vm.stopServer() else vm.startServer(context)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = if (vm.serverRunning) {
                        ButtonDefaults.buttonColors()
                    } else {
                        ButtonDefaults.buttonColorsPrimary()
                    },
                ) {
                    Text(text = if (vm.serverRunning) "停止服务" else "开启服务")
                }
            }
        }

        // ---------- 2. 连接对方 ----------
        item {
            SmallTitle(text = "② 连接另一台手机")
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                insideMargin = PaddingValues(16.dp),
            ) {
                Text(
                    text = "填对方开启服务后显示的 IP",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(8.dp))
                TextField(
                    value = vm.targetHost,
                    onValueChange = { vm.targetHost = it },
                    label = "对方 IP，例如 192.168.1.23",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                Spacer(Modifier.height(12.dp))
                Row {
                    Button(
                        onClick = {
                            if (vm.apps.isEmpty()) vm.refreshApps(context)
                            vm.syncFrom(context, vm.targetHost.trim())
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColorsPrimary(),
                    ) {
                        Text(text = "对比差异")
                    }
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        text = "重扫本机",
                        onClick = { vm.refreshApps(context) },
                        modifier = Modifier.width(88.dp),
                    )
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

        // ---------- 3. 差异结果 ----------
        if (vm.diffItems.isNotEmpty()) {
            item {
                SmallTitle(text = "③ 差异 " + vm.diffItems.size + " 处")
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    insideMargin = PaddingValues(16.dp),
                ) {
                    Text(
                        text = vm.remoteDevice?.let { "对方：$it" } ?: "",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row {
                        val missingCount =
                            vm.diffItems.count { it.kind == DiffItem.Kind.OnlyRemote }
                        val extraCount =
                            vm.diffItems.count { it.kind == DiffItem.Kind.OnlyLocal }

                        Button(
                            onClick = { vm.downloadMissing(context, vm.targetHost.trim()) },
                            modifier = Modifier.weight(1f),
                            enabled = missingCount > 0,
                            colors = ButtonDefaults.buttonColorsPrimary(),
                        ) {
                            Text(text = "下载对方独有($missingCount)")
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { vm.packAndShare(context) },
                            modifier = Modifier.weight(1f),
                            enabled = extraCount > 0,
                            colors = ButtonDefaults.buttonColors(),
                        ) {
                            Text(text = "打包本机独有($extraCount)")
                        }
                    }
                    if (vm.downloaded.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "已下载 " + vm.downloaded.size + " 个 APK 到缓存，可在下方点击安装",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                }
            }

            items(vm.diffItems, key = { it.packageName + it.kind.name }) { d ->
                DiffRow(d)
            }
        }

        // ---------- 已下载可安装 ----------
        if (vm.downloaded.isNotEmpty()) {
            item { SmallTitle(text = "已下载，点击安装") }
            items(vm.downloaded, key = { it.first }) { (pkg, path) ->
                DownloadedRow(
                    packageName = pkg,
                    onClick = {
                        com.example.miuixdemo.sync.ApkPacker
                            .installApk(context, java.io.File(path))
                    },
                )
            }
        }
    }
}

@Composable
private fun DiffRow(d: DiffItem) {
    val (tag, tagColor) = when (d.kind) {
        DiffItem.Kind.OnlyRemote -> "对方有" to MiuixTheme.colorScheme.primary
        DiffItem.Kind.OnlyLocal -> "本机有" to MiuixTheme.colorScheme.onSurfaceVariantSummary
        DiffItem.Kind.VersionMismatch -> "版本不同" to MiuixTheme.colorScheme.error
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
                Text(
                    text = d.label,
                    style = MiuixTheme.textStyles.headline2,
                )
                Text(
                    text = d.packageName,
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "本机 " + d.localVersion + "  ·  对方 " + d.remoteVersion,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            Text(
                text = tag,
                style = MiuixTheme.textStyles.footnote1,
                color = tagColor,
            )
        }
    }
}

@Composable
private fun DownloadedRow(packageName: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp),
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        colors = CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
        ),
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = packageName,
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "安装",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.primary,
            )
        }
    }
}
