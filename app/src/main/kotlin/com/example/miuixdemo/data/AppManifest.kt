package com.example.miuixdemo.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * 一份「应用清单」。
 *
 * 相比上一版，这次按要求补充了两个时间字段：
 *   - exportedAt：导出时刻，用于判断快照新旧
 *   - 每个应用的 firstInstallTime / lastUpdateTime：安装时间和更新时间
 */
data class AppManifest(
    /** 用户给这台手机起的名字 */
    val deviceName: String,
    /** 快照导出时间戳（毫秒） */
    val exportedAt: Long,
    val entries: List<Entry>,
) {
    data class Entry(
        val packageName: String,
        val label: String,
        val versionName: String?,
        val versionCode: Long,
        val isSystem: Boolean,
        /** 首次安装时间（毫秒） */
        val firstInstallTime: Long,
        /** 最后更新时间（毫秒） */
        val lastUpdateTime: Long,
    ) {
        val versionText: String
            get() = if (versionName.isNullOrBlank()) "v$versionCode" else "$versionName($versionCode)"
    }

    fun toJson(): String {
        val root = JSONObject()
        root.put("format", FORMAT_VERSION)
        root.put("device", deviceName)
        root.put("exportedAt", exportedAt)
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("pkg", e.packageName)
                    put("label", e.label)
                    put("versionName", e.versionName ?: JSONObject.NULL)
                    put("versionCode", e.versionCode)
                    put("system", e.isSystem)
                    put("firstInstallTime", e.firstInstallTime)
                    put("lastUpdateTime", e.lastUpdateTime)
                },
            )
        }
        root.put("apps", arr)
        return root.toString(2)
    }

    companion object {
        const val FORMAT_VERSION = 2
        const val FILE_SUFFIX = ".apklist.json"

        fun fromJson(text: String): AppManifest {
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
                        isSystem = o.optBoolean("system", false),
                        firstInstallTime = o.optLong("firstInstallTime", 0L),
                        lastUpdateTime = o.optLong("lastUpdateTime", 0L),
                    ),
                )
            }
            return AppManifest(
                deviceName = root.optString("device", "未知设备"),
                exportedAt = root.optLong("exportedAt", 0L),
                entries = list,
            )
        }

        fun fromApps(deviceName: String, apps: List<InstalledApp>): AppManifest = AppManifest(
            deviceName = deviceName,
            exportedAt = System.currentTimeMillis(),
            entries = apps.filterNot { it.ignored }.map {
                Entry(
                    packageName = it.packageName,
                    label = it.label,
                    versionName = it.versionName,
                    versionCode = it.versionCode,
                    isSystem = it.isSystem,
                    firstInstallTime = it.firstInstallTime,
                    lastUpdateTime = it.lastUpdateTime,
                )
            },
        )
    }
}
