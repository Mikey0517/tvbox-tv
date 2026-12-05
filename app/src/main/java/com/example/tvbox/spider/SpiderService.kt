package com.example.tvbox.spider

import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.util.Log
import com.example.tvbox.data.TvBoxConfig
import com.example.tvbox.data.TvBoxSite
import org.json.JSONObject
import java.util.concurrent.Executors

/**
 * 跑在独立进程（:spider）里的 Spider 执行器。
 *
 * 为什么必须独立进程：这套聚合源用的是 WexGuard 加固包（壳 dex + native 解密），
 * 第三方加固代码一旦自旋/崩 native，主进程会被一起拖到 ANR 甚至被杀。
 * 隔到子进程后：子进程卡住 -> 主进程按超时返回可读错误；子进程被杀 -> 主界面照常可用。
 */
class SpiderService : Service() {

    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var messenger: Messenger

    override fun onCreate() {
        super.onCreate()
        val handler = Handler(Looper.getMainLooper()) { msg: Message ->
            val replyTo = msg.replyTo
            val requestJson = msg.data?.getString(SpiderProtocol.KEY_REQUEST).orEmpty()
            executor.execute {
                val started = System.currentTimeMillis()
                val response = runCatching { handle(requestJson) }
                    .getOrElse { e ->
                        Log.e(TAG, "spider call failed", e)
                        runCatching {
                            Log.e(TAG, "DUMP Init: " + SpiderRuntime.dumpType("com.github.catvod.spider.Init"))
                            Log.e(
                                TAG,
                                "DUMP BaseSpiderGuard: " +
                                    SpiderRuntime.dumpType("com.github.catvod.spider.BaseSpiderGuard"),
                            )
                        }
                        SpiderProtocol.error(e)
                    }
                Log.d(TAG, "spider call took " + (System.currentTimeMillis() - started) + "ms")
                runCatching {
                    replyTo?.send(
                        Message.obtain(null, msg.what).apply {
                            data = Bundle().apply { putString(SpiderProtocol.KEY_RESPONSE, response) }
                        },
                    )
                }
            }
            true
        }
        messenger = Messenger(handler)
    }

    override fun onBind(intent: Intent?): IBinder = messenger.binder

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }

    private fun handle(requestJson: String): String {
        val request = JSONObject(requestJson)
        val config = TvBoxConfig(
            sites = emptyList(),
            lives = emptyList(),
            livesUrl = "",
            parses = emptyList(),
            spider = request.optString("spider"),
            wallpaper = "",
            logo = "",
            flags = emptyList(),
            rawJson = "",
        )
        val site = TvBoxSite(
            key = request.optString("siteKey"),
            name = request.optString("siteKey"),
            type = 3,
            api = request.optString("api"),
            groups = emptyList(),
            jar = "",
            ext = request.optString("ext"),
            playerType = "",
            searchable = false,
            quickSearch = false,
            filterable = false,
            rawJson = "{}",
        )
        val data = when (request.optString("op")) {
            SpiderProtocol.OP_HOME -> SpiderRuntime.homeJson(this, config, site)
            SpiderProtocol.OP_DETAIL -> {
                val vodId = request.optString("vodId")
                val name = request.optString("name")
                var raw = SpiderRuntime.detailJson(this, config, site, vodId)
                if (raw.isBlank() && name.isNotBlank()) {
                    // 这批豆瓣系加固包的 detailContent 对 "msearch:xxx" 直接返回空串，
                    // 兜底：用片名走一次 searchContent，拿到真实 vod_id 再取详情。
                    val searched = SpiderRuntime.searchJson(this, config, site, name)
                    val foundId = runCatching {
                        org.json.JSONObject(searched).optJSONArray("list")?.optJSONObject(0)
                            ?.optString("vod_id")
                    }.getOrNull().orEmpty()
                    Log.d(TAG, "detail blank, search fallback id=" + foundId)
                    if (foundId.isNotBlank() && foundId != vodId) {
                        raw = SpiderRuntime.detailJson(this, config, site, foundId)
                    }
                }
                raw
            }
            SpiderProtocol.OP_CATEGORY -> SpiderRuntime.categoryJson(
                this,
                config,
                site,
                request.optString("tid"),
                request.optString("pg", "1"),
                parseExtend(request.optJSONObject("extend")),
            )
            SpiderProtocol.OP_SEARCH -> {
                // 搜索会同时问很多站点：没初始化过的一律跳过，避免每个站都弹一次加固包的 Toast
                if (request.optBoolean("reuseOnly") && !SpiderRuntime.hasInstance(site)) {
                    Log.d(TAG, "search skipped (cold spider): " + site.key)
                    "{\"list\":[]}"
                } else {
                    SpiderRuntime.searchJson(this, config, site, request.optString("name"))
                }
            }
            SpiderProtocol.OP_PLAYER -> SpiderRuntime.playerContent(
                this,
                config,
                site,
                request.optString("flag"),
                request.optString("url"),
            )
            else -> throw IllegalArgumentException("未知操作：" + request.optString("op"))
        }
        return SpiderProtocol.ok(data)
    }

    /** {"year":"2024","area":"大陆"} -> Map */
    private fun parseExtend(json: JSONObject?): Map<String, String> {
        if (json == null) return emptyMap()
        val out = HashMap<String, String>()
        json.keys().forEach { key ->
            val value = json.optString(key)
            if (value.isNotBlank()) out[key] = value
        }
        return out
    }

    private companion object {
        const val TAG = "TvBoxSpider"
    }
}
