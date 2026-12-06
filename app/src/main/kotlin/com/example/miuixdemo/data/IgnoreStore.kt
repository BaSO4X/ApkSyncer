package com.example.miuixdemo.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * 忽略规则的存储。
 *
 * 两种粒度：
 *   GLOBAL —— 全局忽略，任何机型对比时都不显示这个包
 *   DEVICE —— 只对某个机型忽略；只有对方快照来自该机型时才隐藏
 *             （key 用对方清单里的 deviceName）
 *
 * 之所以要区分：有些包只在特定机型上没意义（比如某台设备专属的系统组件），
 * 但对别的机型可能确实需要同步。
 */
object IgnoreStore {

    private const val PREFS = "apk_sync_ignore"
    private const val KEY_RULES = "rules"

    /** 一条忽略规则 */
    data class Rule(
        val packageName: String,
        /** 全局忽略时为 null */
        val deviceName: String?,
    ) {
        val isGlobal: Boolean get() = deviceName == null
    }

    /** 内存中的规则集合，key = 包名，value = 机型集合（空集表示全局） */
    private var globalIgnored = mutableSetOf<String>()
    private var deviceIgnored = mutableMapOf<String, MutableSet<String>>()

    fun load(context: Context) {
        globalIgnored = mutableSetOf()
        deviceIgnored = mutableMapOf()
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_RULES, null) ?: return
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val pkg = o.getString("pkg")
                if (o.isNull("device")) {
                    globalIgnored.add(pkg)
                } else {
                    deviceIgnored.getOrPut(pkg) { mutableSetOf() }.add(o.getString("device"))
                }
            }
        }
    }

    private fun save(context: Context) {
        val arr = JSONArray()
        globalIgnored.forEach { pkg ->
            arr.put(JSONObject().apply { put("pkg", pkg); put("device", JSONObject.NULL) })
        }
        deviceIgnored.forEach { (pkg, devices) ->
            devices.forEach { dev ->
                arr.put(JSONObject().apply { put("pkg", pkg); put("device", dev) })
            }
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_RULES, arr.toString()).apply()
    }

    // ---------- 查询 ----------

    /** 是否被全局忽略 */
    fun isGloballyIgnored(pkg: String): Boolean = pkg in globalIgnored

    /** 是否只对某机型忽略 */
    fun isIgnoredForDevice(pkg: String, deviceName: String): Boolean =
        deviceIgnored[pkg]?.contains(deviceName) == true

    /**
     * 在给定的对方机型下，这个包是否应被隐藏。
     */
    fun isIgnored(pkg: String, remoteDevice: String?): Boolean {
        if (pkg in globalIgnored) return true
        if (remoteDevice == null) return false
        return deviceIgnored[pkg]?.contains(remoteDevice) == true
    }

    /** 当前是否对某个机型有忽略（用于界面标记） */
    fun ignoreKindOf(pkg: String): IgnoreKind = when {
        pkg in globalIgnored -> IgnoreKind.Global
        deviceIgnored[pkg]?.isNotEmpty() == true -> IgnoreKind.PerDevice
        else -> IgnoreKind.None
    }

    /** 该包针对的机型列表 */
    fun devicesOf(pkg: String): List<String> =
        deviceIgnored[pkg]?.toList() ?: emptyList()

    // ---------- 修改 ----------

    /** 全局忽略（永远忽略） */
    fun setGlobal(context: Context, pkg: String) {
        globalIgnored.add(pkg)
        deviceIgnored.remove(pkg)  // 全局优先级更高，清掉分机型规则
        save(context)
    }

    /** 仅对当前对比的机型忽略 */
    fun setPerDevice(context: Context, pkg: String, deviceName: String) {
        if (pkg in globalIgnored) return  // 已经全局忽略了
        deviceIgnored.getOrPut(pkg) { mutableSetOf() }.add(deviceName)
        save(context)
    }

    /** 取消忽略（两种粒度一起清除） */
    fun clear(context: Context, pkg: String) {
        globalIgnored.remove(pkg)
        deviceIgnored.remove(pkg)
        save(context)
    }

    /** 所有被忽略的包名（用于在「忽略」分类里列出） */
    fun allIgnoredPackages(): Set<String> = globalIgnored + deviceIgnored.keys
}

enum class IgnoreKind {
    None,
    /** 对当前机型忽略 */
    PerDevice,
    /** 全局忽略，永远不显示 */
    Global,
}
