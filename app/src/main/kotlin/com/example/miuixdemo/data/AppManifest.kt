package com.example.miuixdemo.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * 一份「应用清单」—— 这台手机装了什么，就是这份文件。
 *
 * 它跟 APK 文件是两回事：
 *   清单（manifest）：只记录包名、版本名、版本号，几 KB 到几十 KB，用来对比
 *   APK：安装包本体，动辄几百 MB，用来实际安装
 *
 * 两台手机之间先传清单做对比（快、小），确认哪些有差异后再决定要不要传 APK。
 */
data class AppManifest(
    /** 用户给这台手机起的名字，用于在对方手机上识别「这是谁的清单」 */
    val deviceName: String,
    /** 导出时间，方便判断新旧 */
    val exportedAt: Long,
    val entries: List<Entry>,
) {
    data class Entry(
        val packageName: String,
        val label: String,
        val versionName: String?,
        val versionCode: Long,
        val isSystem: Boolean,
    )

    /** 便于展示的版本字符串 */
    fun versionTextOf(e: Entry): String =
        if (e.versionName.isNullOrBlank()) "v${e.versionCode}"
        else "${e.versionName}(${e.versionCode})"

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
                },
            )
        }
        root.put("apps", arr)
        return root.toString(2)  // 缩进 2 格，方便人眼查看
    }

    companion object {
        const val FORMAT_VERSION = 1

        /** 清单文件的扩展名，扫描 MiShare 时按它识别 */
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
                    ),
                )
            }
            return AppManifest(
                deviceName = root.optString("device", "未知设备"),
                exportedAt = root.optLong("exportedAt", 0L),
                entries = list,
            )
        }

        /** 从本机扫描结果构造清单 */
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
                )
            },
        )
    }
}
