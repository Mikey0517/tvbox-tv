package com.example.tvbox.spider

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import kotlin.coroutines.resume

/**
 * 主进程侧的 Spider 调用客户端：绑定 :spider 进程的 SpiderService，带超时。
 * 子进程挂了 / 卡死 / 崩 native，这里都会得到一个可读错误，主界面不受影响。
 */
object SpiderClient {

    private const val DEFAULT_TIMEOUT_MS = 25_000L

    suspend fun call(
        context: Context,
        request: JSONObject,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    ): Result<String> {
        val response = withTimeoutOrNull(timeoutMs) { bindAndSend(context, request.toString()) }
            ?: return Result.failure(
                IllegalStateException(
                    "Spider 执行超时（>" + (timeoutMs / 1000) + " 秒）：这个加固包可能在子进程里卡住了",
                ),
            )
        return runCatching {
            val json = JSONObject(response)
            if (!json.optBoolean("ok")) {
                throw IllegalStateException(json.optString("error").ifBlank { "Spider 执行失败" })
            }
            json.optString("data")
        }
    }

    private suspend fun bindAndSend(context: Context, payload: String): String =
        suspendCancellableCoroutine { continuation ->
            var bound = false
            val connection = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                    val service = Messenger(binder)
                    val replyHandler = Handler(Looper.getMainLooper()) { msg: Message ->
                        val text = msg.data?.getString(SpiderProtocol.KEY_RESPONSE).orEmpty()
                        if (continuation.isActive) continuation.resume(text)
                        true
                    }
                    val reply = Messenger(replyHandler)
                    runCatching {
                        service.send(
                            Message.obtain(null, SpiderProtocol.MSG_CALL).apply {
                                data = Bundle().apply { putString(SpiderProtocol.KEY_REQUEST, payload) }
                                replyTo = reply
                            },
                        )
                    }.onFailure { e ->
                        if (continuation.isActive) continuation.resume(SpiderProtocol.error(e))
                    }
                }

                override fun onServiceDisconnected(name: ComponentName?) {
                    if (continuation.isActive) {
                        continuation.resume(
                            SpiderProtocol.error(IllegalStateException("Spider 子进程已断开（可能被系统杀死）")),
                        )
                    }
                }

                override fun onBindingDied(name: ComponentName?) {
                    if (continuation.isActive) {
                        continuation.resume(SpiderProtocol.error(IllegalStateException("Spider 子进程绑定失效")))
                    }
                }
            }
            val intent = Intent(context, SpiderService::class.java)
            bound = runCatching { context.bindService(intent, connection, Context.BIND_AUTO_CREATE) }
                .getOrDefault(false)
            if (!bound && continuation.isActive) {
                continuation.resume(SpiderProtocol.error(IllegalStateException("无法启动 Spider 子进程")))
            }
            continuation.invokeOnCancellation {
                if (bound) runCatching { context.unbindService(connection) }
            }
        }
}
