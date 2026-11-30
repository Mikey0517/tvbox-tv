package com.example.tvbox.spider

import com.example.tvbox.net.Http
import org.json.JSONObject

/**
 * 给远程 spider jar 用的宿主桥。
 *
 * 为什么需要它：spider jar 里编译时就依赖宿主提供的一批类（com.github.catvod.*）。
 * 我们的 App 里这些类由自己实现（见 app/src/main/java/com/github/catvod/），
 * 它们只做转手，真正的网络/JSON 能力落在这里，省得每个 shim 类各写一遍。
 */
object HostBridge {

    @JvmStatic
    fun httpString(url: String, headers: Map<String, String>?): String = Http.get(url, headers)

    @JvmStatic
    fun httpPost(url: String, body: String?, contentType: String?): String = Http.post(url, body, contentType)

    @JvmStatic
    fun jsonGetString(json: String?, key: String): String =
        runCatching { JSONObject(json.orEmpty()).optString(key) }.getOrDefault("")
}
