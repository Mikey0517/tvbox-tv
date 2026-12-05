package com.example.tvbox.data

import android.content.Context
import java.io.File

/**
 * 配置缓存：把上次成功解析过的配置 JSON 和它的 ETag 落在 filesDir。
 *
 * 目的：冷启动先用缓存秒开界面，再带 If-None-Match 回源校验；
 * 服务端返回 304（配置没变）就什么都不做——只有真变了才重新解析并写回缓存。
 */
object ConfigCache {

    private const val BODY = "config.cache.json"
    private const val ETAG = "config.cache.etag"

    private fun bodyFile(context: Context) = File(context.filesDir, BODY)
    private fun etagFile(context: Context) = File(context.filesDir, ETAG)

    /** 返回 (json, etag)；没有缓存返回 null。 */
    fun load(context: Context): Pair<String, String?>? {
        return runCatching {
            val body = bodyFile(context)
            if (!body.isFile || body.length() == 0L) return null
            val json = body.readText()
            if (json.isBlank()) return null
            json to runCatching { etagFile(context).takeIf { it.isFile }?.readText() }.getOrNull()
        }.getOrNull()
    }

    fun save(context: Context, json: String, etag: String?) {
        runCatching {
            bodyFile(context).writeText(json)
            val e = etagFile(context)
            if (etag.isNullOrBlank()) e.delete() else e.writeText(etag)
        }
    }

    fun clear(context: Context) {
        runCatching { bodyFile(context).delete() }
        runCatching { etagFile(context).delete() }
    }
}
