package com.example.tvbox.net

import org.json.JSONObject

/** 后端 /api/version 返回的版本信息。 */
data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val changelog: String,
    val forceUpdate: Boolean,
)

/**
 * 版本检查。服务器地址由 [ServerEndpoint] 自动探测（局域网优先，失败走公网）。
 * 阻塞调用，调用方放 IO 线程。
 */
object UpdateChecker {

    /** 探测超时：只走公网，DNS+TLS 首次握手偶尔要 3 秒以上，给到 6 秒避免误报「检查更新失败」。 */
    const val PROBE_TIMEOUT_MS = 6_000L

    /**
     * 拉取版本信息。连不上 / 返回不是 tvbox-server 的 JSON 都会抛异常，
     * 供 [ServerEndpoint] 逐个候选地址试。
     */
    fun fetch(serverUrl: String, timeoutMs: Long = PROBE_TIMEOUT_MS): UpdateInfo {
        val base = serverUrl.trim().trimEnd('/')
        require(base.isNotBlank()) { "服务器地址为空" }
        val json = Http.get(base + "/api/version", timeoutMs = timeoutMs)
        val obj = JSONObject(json)
        val code = obj.optInt("versionCode", 0)
        // 有些反代/网关会返回 200 + 一段 HTML，这里用它来判定"这个地址后面不是我们的服务"
        require(code > 0) { "返回里没有 versionCode" }
        return UpdateInfo(
            versionCode = code,
            versionName = obj.optString("versionName"),
            apkUrl = obj.optString("apkUrl"),
            changelog = obj.optString("changelog"),
            forceUpdate = obj.optBoolean("forceUpdate", false),
        )
    }

    /** 单地址检查（连不上就当没更新，不抛异常）。 */
    fun check(serverUrl: String, currentVersionCode: Int): UpdateInfo? {
        if (serverUrl.isBlank()) return null
        val info = runCatching { fetch(serverUrl) }.getOrNull() ?: return null
        return if (info.versionCode > currentVersionCode) info else null
    }
}
