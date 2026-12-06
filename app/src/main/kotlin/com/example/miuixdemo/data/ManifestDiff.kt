package com.example.miuixdemo.data

/**
 * 两份清单的对比结果。
 *
 * 判定规则（以「本机」为基准）：
 *   OnlyLocal   —— 本机有，对方没有   → 需要推给对方
 *   OnlyRemote  —— 对方有，本机没有   → 需要从对方取
 *   LocalNewer  —— 都有，本机版本更高 → 可以推给对方更新
 *   RemoteNewer —— 都有，对方版本更高 → 需要从对方取更新
 *   Same        —— 完全一致（默认不展示）
 */
data class DiffResult(
    val localDevice: String,
    val remoteDevice: String,
    val remoteExportedAt: Long,
    val items: List<DiffItem>,
) {
    val onlyLocal get() = items.filter { it.kind == DiffKind.OnlyLocal }
    val onlyRemote get() = items.filter { it.kind == DiffKind.OnlyRemote }
    val localNewer get() = items.filter { it.kind == DiffKind.LocalNewer }
    val remoteNewer get() = items.filter { it.kind == DiffKind.RemoteNewer }

    /** 可以推给对方的（本机独有 + 本机更新） */
    val toSend get() = onlyLocal + localNewer

    /** 需要从对方取的（对方独有 + 对方更新） */
    val toReceive get() = onlyRemote + remoteNewer
}

enum class DiffKind {
    OnlyLocal,
    OnlyRemote,
    LocalNewer,
    RemoteNewer,
}

data class DiffItem(
    val packageName: String,
    val label: String,
    /** 本机版本，对方没有则为 null */
    val localVersionName: String?,
    val localVersionCode: Long?,
    /** 对方版本，本机没有则为 null */
    val remoteVersionName: String?,
    val remoteVersionCode: Long?,
    val kind: DiffKind,
) {
    val localVersionText: String
        get() = if (localVersionCode == null) "—"
        else if (localVersionName.isNullOrBlank()) "v$localVersionCode"
        else "$localVersionName($localVersionCode)"

    val remoteVersionText: String
        get() = if (remoteVersionCode == null) "—"
        else if (remoteVersionName.isNullOrBlank()) "v$remoteVersionCode"
        else "$remoteVersionName($remoteVersionCode)"
}

object ManifestDiff {

    fun compare(local: List<InstalledApp>, remote: AppManifest): DiffResult {
        val localMap = local.filterNot { it.ignored }.associateBy { it.packageName }
        val remoteMap = remote.entries.associateBy { it.packageName }

        val items = mutableListOf<DiffItem>()

        // 遍历两边的并集
        val allPkgs = (localMap.keys + remoteMap.keys)

        allPkgs.forEach { pkg ->
            val l = localMap[pkg]
            val r = remoteMap[pkg]

            when {
                l != null && r == null -> items += DiffItem(
                    packageName = pkg,
                    label = l.label,
                    localVersionName = l.versionName,
                    localVersionCode = l.versionCode,
                    remoteVersionName = null,
                    remoteVersionCode = null,
                    kind = DiffKind.OnlyLocal,
                )

                l == null && r != null -> items += DiffItem(
                    packageName = pkg,
                    label = r.label,
                    localVersionName = null,
                    localVersionCode = null,
                    remoteVersionName = r.versionName,
                    remoteVersionCode = r.versionCode,
                    kind = DiffKind.OnlyRemote,
                )

                l != null && r != null && l.versionCode != r.versionCode -> {
                    val kind = if (l.versionCode > r.versionCode) {
                        DiffKind.LocalNewer
                    } else {
                        DiffKind.RemoteNewer
                    }
                    items += DiffItem(
                        packageName = pkg,
                        label = l.label,
                        localVersionName = l.versionName,
                        localVersionCode = l.versionCode,
                        remoteVersionName = r.versionName,
                        remoteVersionCode = r.versionCode,
                        kind = kind,
                    )
                }

                // 版本码相同 → 视为一致，不列入差异
            }
        }

        return DiffResult(
            localDevice = "",
            remoteDevice = remote.deviceName,
            remoteExportedAt = remote.exportedAt,
            items = items.sortedWith(
                compareBy({ it.kind.ordinal }, { it.label.lowercase() }),
            ),
        )
    }
}
