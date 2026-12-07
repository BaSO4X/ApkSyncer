package com.example.miuixdemo.data

/** 差异类型 */
enum class DiffKind {
    /** 仅本机有 */
    OnlyLocal,

    /** 仅对方有 */
    OnlyRemote,

    /** 都有，本机版本更高 */
    LocalNewer,

    /** 都有，对方版本更高 */
    RemoteNewer,
}

/** 一条差异 */
data class DiffItem(
    val packageName: String,
    val label: String,
    val localVersionName: String?,
    val localVersionCode: Long?,
    val remoteVersionName: String?,
    val remoteVersionCode: Long?,
    val kind: DiffKind,
    /** 本机安装时间，用于排序；本机没有则为 0 */
    val firstInstallTime: Long,
    /** 本机更新时间，用于排序；本机没有则为 0 */
    val lastUpdateTime: Long,
) {
    /** 选中状态用的唯一键（同一包名在不同分类下算不同条目） */
    val uniqueKey: String
        get() = packageName + "|" + kind.name

    val localVersionText: String
        get() = if (localVersionCode == null) "—"
        else if (localVersionName.isNullOrBlank()) "v$localVersionCode"
        else "$localVersionName($localVersionCode)"

    val remoteVersionText: String
        get() = if (remoteVersionCode == null) "—"
        else if (remoteVersionName.isNullOrBlank()) "v$remoteVersionCode"
        else "$remoteVersionName($remoteVersionCode)"
}

/** 对比结果 */
data class DiffResult(
    val localDevice: String,
    val remoteDevice: String,
    val localExportedAt: Long,
    val remoteExportedAt: Long,
    val items: List<DiffItem>,
)

/**
 * 列表筛选：显示哪一类。
 *
 * 顺序按要求调整为：全部 → 本机更新 → 对方更新 → 本机独有 → 对方独有 → 忽略
 */
enum class DiffFilter(val label: String) {
    All("全部"),
    LocalNewer("本机更新"),
    RemoteNewer("对方更新"),
    OnlyLocal("本机独有"),
    OnlyRemote("对方独有"),
    Ignored("忽略"),
}

/**
 * 排序方式 —— 对齐图片里的四项 + 倒序开关。
 *
 *   ApplicationName 应用名
 *   PackageName     包名
 *   InstallTime     安装时间
 *   UpdateTime      更新时间
 *
 * 倒序是独立开关，不占一项。
 */
enum class SortOrder(val label: String) {
    ApplicationName("应用名"),
    PackageName("包名"),
    InstallTime("安装时间"),
    UpdateTime("更新时间"),
}

object ManifestDiff {

    fun compare(
        localDeviceName: String,
        localApps: List<InstalledApp>,
        remote: AppManifest,
    ): DiffResult {
        val localMap = localApps.filterNot { it.ignored }.associateBy { it.packageName }
        val remoteMap = remote.entries.associateBy { it.packageName }

        val items = mutableListOf<DiffItem>()
        val allPkgs = localMap.keys + remoteMap.keys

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
                    firstInstallTime = l.firstInstallTime,
                    lastUpdateTime = l.lastUpdateTime,
                )

                l == null && r != null -> items += DiffItem(
                    packageName = pkg,
                    label = r.label,
                    localVersionName = null,
                    localVersionCode = null,
                    remoteVersionName = r.versionName,
                    remoteVersionCode = r.versionCode,
                    kind = DiffKind.OnlyRemote,
                    firstInstallTime = r.firstInstallTime,
                    lastUpdateTime = r.lastUpdateTime,
                )

                l != null && r != null && l.versionCode != r.versionCode -> items += DiffItem(
                    packageName = pkg,
                    label = l.label,
                    localVersionName = l.versionName,
                    localVersionCode = l.versionCode,
                    remoteVersionName = r.versionName,
                    remoteVersionCode = r.versionCode,
                    kind = if (l.versionCode > r.versionCode) {
                        DiffKind.LocalNewer
                    } else {
                        DiffKind.RemoteNewer
                    },
                    firstInstallTime = l.firstInstallTime,
                    lastUpdateTime = l.lastUpdateTime,
                )

                // 版本码相同 → 一致，不列入差异
            }
        }

        return DiffResult(
            localDevice = localDeviceName,
            remoteDevice = remote.deviceName,
            localExportedAt = System.currentTimeMillis(),
            remoteExportedAt = remote.exportedAt,
            items = items,
        )
    }

    /**
     * 按筛选条件 + 排序方式整理成最终展示列表。
     *
     * 「全部」和各分类都不包含被忽略的条目（忽略有自己单独的分类）。
     */
    fun apply(
        items: List<DiffItem>,
        filter: DiffFilter,
        order: SortOrder,
        reversed: Boolean = false,
        ignoredPackages: Set<String> = emptySet(),
    ): List<DiffItem> {
        val visible = items.filterNot { it.packageName in ignoredPackages }
        val ignored = items.filter { it.packageName in ignoredPackages }

        val filtered = when (filter) {
            DiffFilter.All -> visible
            DiffFilter.LocalNewer -> visible.filter { it.kind == DiffKind.LocalNewer }
            DiffFilter.RemoteNewer -> visible.filter { it.kind == DiffKind.RemoteNewer }
            DiffFilter.OnlyLocal -> visible.filter { it.kind == DiffKind.OnlyLocal }
            DiffFilter.OnlyRemote -> visible.filter { it.kind == DiffKind.OnlyRemote }
            DiffFilter.Ignored -> ignored
        }
        val sorted = when (order) {
            SortOrder.ApplicationName -> filtered.sortedBy { it.label.lowercase() }
            SortOrder.PackageName -> filtered.sortedBy { it.packageName.lowercase() }
            // 时间类默认新的在前
            SortOrder.InstallTime -> filtered.sortedByDescending { it.firstInstallTime }
            SortOrder.UpdateTime -> filtered.sortedByDescending { it.lastUpdateTime }
        }
        return if (reversed) sorted.reversed() else sorted
    }
}






