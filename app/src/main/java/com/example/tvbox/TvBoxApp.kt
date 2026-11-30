package com.example.tvbox

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.example.tvbox.net.Http

/**
 * 全局 Coil ImageLoader。
 *
 * 为什么要自己造 ImageLoader：默认的 OkHttp fetcher 不带 Referer，
 * 豆瓣图床（`*.doubanio.com`）会回 418，海报全是占位首字。
 * 这里换成带 Referer/UA 的客户端（见 Http.imageClient）。
 */
class TvBoxApp : Application(), SingletonImageLoader.Factory {

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { Http.imageClient })) }
            .crossfade(true)
            .apply {
                // debug 包打开 Coil 日志：海报加载失败时 logcat 里能直接看到 URL 与错误码
                if (BuildConfig.DEBUG) logger(coil3.util.DebugLogger())
            }
            .build()
}
