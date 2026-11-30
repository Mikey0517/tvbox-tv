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
 * 版本检查。服务器地址由用户在设置页填写（如 http://192.168.1.10:8080）。
 * 阻塞调用，调用方放 IO 线程。
 */
object UpdateChecker {

    fun check(serverUrl: String, currentVersionCode: Int): UpdateInfo? {
        if (serverUrl.isBlank()) return null
        val base = serverUrl.trim().trimEnd('/')
        val json = Http.get(base + "/api/version")
        val obj = JSONObject(json)
        val info = UpdateInfo(
            versionCode = obj.optInt("versionCode", 0),
            versionName = obj.optString("versionName"),
            apkUrl = obj.optString("apkUrl"),
            changelog = obj.optString("changelog"),
            forceUpdate = obj.optBoolean("forceUpdate", false),
        )
        return if (info.versionCode > currentVersionCode) info else null
    }
}
