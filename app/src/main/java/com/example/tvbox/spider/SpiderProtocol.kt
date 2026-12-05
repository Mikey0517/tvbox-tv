package com.example.tvbox.spider

import org.json.JSONObject

/**
 * 主进程 <-> Spider 子进程的消息协议。
 * 统一用 JSON 字符串传参，避免 Parcelable 样板代码，也方便打日志。
 */
object SpiderProtocol {

    const val MSG_CALL = 1
    const val KEY_REQUEST = "request"
    const val KEY_RESPONSE = "response"

    const val OP_HOME = "home"
    const val OP_DETAIL = "detail"
    const val OP_PLAYER = "player"
    const val OP_CATEGORY = "category"
    const val OP_SEARCH = "search"

    fun request(
        op: String,
        spider: String,
        siteKey: String,
        api: String,
        ext: String,
        vodId: String = "",
        name: String = "",
        tid: String = "",
        pg: String = "1",
        flag: String = "",
        url: String = "",
        /** 分类筛选：categoryContent 的第 4 个参数 */
        extend: Map<String, String> = emptyMap(),
        /**
         * 只复用已经初始化过的 spider 实例：搜索这种要同时问很多站点的场景，
         * 新建实例会让加固包弹「本接口免费分享」的 Toast，一堆站点就是一堆 Toast。
         */
        reuseOnly: Boolean = false,
    ): JSONObject = JSONObject().apply {
        put("op", op)
        put("spider", spider)
        put("siteKey", siteKey)
        put("api", api)
        put("ext", ext)
        put("vodId", vodId)
        put("name", name)
        put("tid", tid)
        put("pg", pg)
        put("extend", JSONObject(extend as Map<*, *>))
        put("flag", flag)
        put("url", url)
        put("reuseOnly", reuseOnly)
    }

    fun ok(json: String): String = JSONObject().apply {
        put("ok", true)
        put("data", json)
    }.toString()

    fun error(e: Throwable): String = JSONObject().apply {
        put("ok", false)
        put("error", describe(e))
    }.toString()

    fun describe(e: Throwable): String {
        var cause: Throwable = e
        var guard = 0
        while (cause.cause != null && cause.cause !== cause && guard < 8) {
            cause = cause.cause!!
            guard++
        }
        return when (cause) {
            is NoClassDefFoundError -> "宿主缺少类 " + cause.message
            is ClassNotFoundException -> "找不到类 " + cause.message
            is UnsatisfiedLinkError -> "原生库加载失败：" + cause.message
            is OutOfMemoryError -> "Spider 内存溢出"
            else -> (cause.javaClass.simpleName + ": " + (cause.message ?: "")).take(240)
        }
    }
}
