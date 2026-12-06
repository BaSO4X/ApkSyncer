package com.example.miuixdemo.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * 两台手机之间交换的清单格式。
 *
 * 用极简 JSON，不引序列化库，方便你直接看懂和手改。
 */
data class AppList(
    /** 设备标识，用于界面显示"这是谁的清单" */
    val deviceName: String,
    val apps: List<Entry>,
) {
    data class Entry(
        val packageName: String,
        val label: String,
        val versionName: String?,
        val versionCode: Long,
    )

    fun toJson(): String {
        val root = JSONObject()
        root.put("device", deviceName)
        root.put("version", 1)
        val arr = JSONArray()
        apps.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("pkg", e.packageName)
                    put("label", e.label)
                    put("versionName", e.versionName ?: JSONObject.NULL)
                    put("versionCode", e.versionCode)
                },
            )
        }
        root.put("apps", arr)
        return root.toString()
    }

    companion object {
        fun fromJson(text: String): AppList {
            val root = JSONObject(text)
            val arr = root.optJSONArray("apps") ?: JSONArray()
            val list = ArrayList<Entry>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    Entry(
                        packageName = o.getString("pkg"),
                        label = o.optString("label", o.getString("pkg")),
                        versionName = if (o.isNull("versionName")) null else o.optString("versionName"),
                        versionCode = o.optLong("versionCode", 0L),
                    ),
                )
            }
            return AppList(
                deviceName = root.optString("device", "unknown"),
                apps = list,
            )
        }

        fun fromApps(deviceName: String, apps: List<InstalledApp>): AppList = AppList(
            deviceName = deviceName,
            apps = apps.filterNot { it.ignored }.map {
                Entry(it.packageName, it.label, it.versionName, it.versionCode)
            },
        )
    }
}

/** 对比结果里的一条差异 */
data class DiffItem(
    val label: String,
    val packageName: String,
    val localVersion: String,
    val remoteVersion: String,
    val kind: Kind,
) {
    enum class Kind {
        /** 只在对方有，本机没装 —— 需要从对方取过来 */
        OnlyRemote,

        /** 只在本地有，对方没装 —— 可以推给对方 */
        OnlyLocal,

        /** 都有但版本不同 */
        VersionMismatch,
    }

    val isNewerRemotely: Boolean
        get() = kind == Kind.VersionMismatch
}

/** 对比两边的清单 */
object DiffEngine {

    /**
     * @param local 本机扫描结果
     * @param remote 对方清单
     * @return 所有差异条目
     */
    fun diff(local: List<InstalledApp>, remote: AppList): List<DiffItem> {
        val localMap = local.filterNot { it.ignored }.associateBy { it.packageName }
        val remoteMap = remote.apps.associateBy { it.packageName }

        val result = mutableListOf<DiffItem>()

        // 对方有、本地没有
        remoteMap.forEach { (pkg, r) ->
            if (pkg !in localMap) {
                result += DiffItem(
                    label = r.label,
                    packageName = pkg,
                    localVersion = "—",
                    remoteVersion = r.versionName ?: r.versionCode.toString(),
                    kind = DiffItem.Kind.OnlyRemote,
                )
            }
        }

        // 本地有、对方没有
        localMap.forEach { (pkg, l) ->
            if (pkg !in remoteMap) {
                result += DiffItem(
                    label = l.label,
                    packageName = pkg,
                    localVersion = l.versionName ?: l.versionCode.toString(),
                    remoteVersion = "—",
                    kind = DiffItem.Kind.OnlyLocal,
                )
            }
        }

        // 都有但版本码不同
        localMap.forEach { (pkg, l) ->
            val r = remoteMap[pkg] ?: return@forEach
            if (r.versionCode != l.versionCode) {
                result += DiffItem(
                    label = l.label,
                    packageName = pkg,
                    localVersion = "${l.versionName ?: ""}(${l.versionCode})",
                    remoteVersion = "${r.versionName ?: ""}(${r.versionCode})",
                    kind = DiffItem.Kind.VersionMismatch,
                )
            }
        }

        return result.sortedWith(
            compareBy({ it.kind.ordinal }, { it.label.lowercase() }),
        )
    }
}
