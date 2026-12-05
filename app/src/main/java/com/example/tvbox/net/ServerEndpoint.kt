package com.example.tvbox.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 一次解析结果：实际在用的地址 + 该地址返回的版本信息。 */
data class ServerHit(
    val base: String,
    val info: UpdateInfo,
)

/**
 * 服务器地址自动检测。
 *
 * 规则（按顺序试，第一个能返回合法 /api/version 的就用）：
 *   1. 用户手填的地址（设置里填了就用它，留空则跳过）
 *   2. 上次成功的地址（换网络/换地方后仍然优先，省一次探测）
 *   3. 局域网  http://192.168.1.100:8002
 *   4. 公网    https://tvbox.mikeyxu.top:8443
 *
 * 现在默认优先公网（家里和外面用同一套地址），局域网只作为兜底。
 */
object ServerEndpoint {

    const val WAN_BASE = "https://tvbox.mikeyxu.top:8443"
    const val LAN_BASE = "http://192.168.1.100:8002"

    /** 公网配置文件地址：源和更新统一走它（家里/外面同一套地址） */
    const val PUBLIC_CONFIG = WAN_BASE + "/api/config"

    @Volatile
    private var lastGood: String? = null

    /** 候选地址（去重、保序）。 */
    fun candidates(manual: String = ""): List<String> {
        val list = ArrayList<String>(4)
        val manualBase = manual.trim().trimEnd('/')
        // 顺序：手填 > 公网 > 上次可用 > 局域网兜底
        if (manualBase.isNotBlank()) list += manualBase
        if (WAN_BASE !in list) list += WAN_BASE
        lastGood?.let { if (it !in list) list += it }
        if (LAN_BASE !in list) list += LAN_BASE
        return list
    }

    /** 逐个试候选地址，返回第一个可用的；都不可用返回 null。阻塞，内部切到 IO。 */
    suspend fun resolve(manual: String = ""): ServerHit? = withContext(Dispatchers.IO) {
        for (base in candidates(manual)) {
            val info = runCatching { UpdateChecker.fetch(base) }.getOrNull() ?: continue
            lastGood = base
            return@withContext ServerHit(base, info.copy(apkUrl = rebaseApkUrl(info.apkUrl, base)))
        }
        null
    }

    /** 给界面显示的短标签。 */
    fun label(base: String): String = when {
        base.isBlank() -> "未连接"
        base == LAN_BASE -> "局域网"
        base == WAN_BASE -> "公网"
        else -> "自定义"
    }

    /**
     * 局域网能连上时，服务器下发的 apkUrl 往往是对外公网地址（TVBOX_PUBLIC_BASE_URL），
     * 让电视绕公网下载既慢又可能被回环 NAT 挡住，这里把同源的 downloads/api 路径换回实际用的前缀。
     */
    private fun rebaseApkUrl(apkUrl: String, base: String): String {
        if (apkUrl.isBlank()) return apkUrl
        val rest = apkUrl.substringAfter("://", "")
        val path = rest.substringAfter('/', "")
        if (path.isBlank()) return apkUrl
        if (!path.startsWith("downloads/") && !path.startsWith("api/")) return apkUrl
        return base.trimEnd('/') + "/" + path
    }
}
