package com.example.tvbox.ui

import java.util.concurrent.Callable
import java.util.concurrent.Executors

/**
 * 拼音首字母（「猫和老鼠」→ mhls）。搜索页补全和后端片名索引都用它：
 * 输入 MHLS 能补出「猫和老鼠」，也能直接搜到。
 *
 * Android 24+ 自带 ICU 的 Han-Latin 转换器；低版本直接返回空串（只按名字匹配）。
 */
internal fun pinyinInitials(text: String): String = pinyinInitialsOf(listOf(text)).firstOrNull().orEmpty()

/**
 * 批量版本：几千条片名一个个转要好几秒，所以按 CPU 分片、多线程各自建一个转换器同时算；
 * 转换器实例不是线程安全的，每个线程一个。
 */
internal fun pinyinInitialsOf(names: List<String>): List<String> {
    if (names.isEmpty()) return emptyList()
    if (android.os.Build.VERSION.SDK_INT < 24) return names.map { "" }
    val threads = minOf(4, Runtime.getRuntime().availableProcessors().coerceAtLeast(1), names.size)
    if (threads <= 1) return initialsChunk(names)
    val chunk = (names.size + threads - 1) / threads
    val pool = Executors.newFixedThreadPool(threads)
    return try {
        names.chunked(chunk)
            .map { part -> pool.submit(Callable { initialsChunk(part) }) }
            .flatMap { future -> future.get() }
    } catch (e: Exception) {
        names.map { "" }
    } finally {
        pool.shutdown()
    }
}

private fun initialsChunk(names: List<String>): List<String> {
    val transliterator = runCatching {
        android.icu.text.Transliterator.getInstance("Han-Latin")
    }.getOrNull() ?: return names.map { "" }
    return names.map { name ->
        runCatching {
            transliterator.transliterate(name)
                .split(' ', '-', '\'', '.')
                .mapNotNull { word -> word.firstOrNull { it.isLetter() } }
                .joinToString("")
                .lowercase()
        }.getOrDefault("")
    }
}
