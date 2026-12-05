package com.example.tvbox.spider

import android.content.Context
import com.example.tvbox.data.TvBoxConfig
import com.example.tvbox.data.TvBoxSite
import com.example.tvbox.data.VodDetail
import com.example.tvbox.data.VodEpisode
import com.example.tvbox.data.VodItem
import com.example.tvbox.net.Http
import dalvik.system.DexClassLoader
import dalvik.system.InMemoryDexClassLoader
import java.nio.ByteBuffer
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * TVBox type:3 站点的 Spider 运行时。
 *
 * 流程（与 TVBox/FongMi 的约定一致）：
 *   1. config 顶层的 "spider" 字段形如  url;md5;hash
 *   2. 下载 jar（很多源把 .jar 伪装成 .jpg，所以不能按扩展名判断），用 md5 校验
 *   3. 解包：classes.dex 交给 DexClassLoader；assets 目录里的 .so 先落盘再 System.load
 *   4. 站点 api 形如 "csp_Xxx" -> 类名 com.github.catvod.spider.Xxx
 *   5. 反射调用 init(context, ext) / homeContent / categoryContent / detailContent / playerContent
 *
 * 所有反射调用都兜底：缺类、缺方法、返回 null、jar 里抛异常，一律转成带上下文的可读错误，
 * 绝不让 App 崩（这些站点是第三方代码，出什么事都可能）。
 */
object SpiderRuntime {

    private const val CLASS_PREFIX = "com.github.catvod.spider."
    private const val INIT_CLASS = "com.github.catvod.spider.Init"
    private const val API_PREFIX = "csp_"

    private var loader: ClassLoader? = null
    private var loadedKey: String = ""
    private val instances = HashMap<String, Any>()

    /**
     * 解析 spider 字段，返回 (url, md5)。
     *
     * TVBox 的写法是 "url;md5;HASH"，中间那个 "md5" 是字面量关键字，不是哈希值本身。
     * 也有配置直接写 "url;HASH"，两种都兼容。
     */
    fun parseSpiderField(field: String): Pair<String, String> {
        val parts = field.split(";").map { it.trim() }
        val url = parts.getOrNull(0).orEmpty()
        val md5 = when {
            parts.size >= 3 && parts[1].equals("md5", ignoreCase = true) -> parts[2]
            parts.size >= 2 && parts[1].length == 32 -> parts[1]
            else -> ""
        }
        return url to md5
    }

    /** 确保 jar 已下载、校验、加载；返回缓存目录。key = url + md5。 */
    @Synchronized
    fun ensureLoaded(context: Context, config: TvBoxConfig): File {
        val (url, md5) = parseSpiderField(config.spider)
        require(url.isNotBlank()) { "配置里没有 spider 字段，无法加载 Spider 运行时" }
        val key = url + "|" + md5
        val dir = File(context.filesDir, "spider/" + (md5.ifBlank { md5Of(url) }))
        val dexFile = File(dir, "spider.dex")
        val jarFile = File(dir, "spider.jar")

        if (key != loadedKey || loader == null || !dexFile.exists()) {
            if (!dexFile.exists()) {
                downloadAndUnpack(url, md5, dir, jarFile, dexFile)
            }
            // Android 14+ 禁止从「可写目录」加载 dex（Writable dex file is not allowed），
            // 所以优先走内存加载；API 26 以下没有 InMemoryDexClassLoader，退回 DexClassLoader，
            // 但必须先把 dex / so 置为只读，否则低版本也会因为 W^X 被拦。
            loader = buildClassLoader(context, jarFile, dexFile, dir)
            loadedKey = key
            instances.clear()
        }
        return dir
    }

    private fun downloadAndUnpack(url: String, md5: String, dir: File, jarFile: File, dexFile: File) {
        dir.mkdirs()
        val temp = File(dir, "spider.jar.tmp")
        val bytes = Http.getBytes(url)
        if (md5.isNotBlank()) {
            val actual = md5Of(bytes)
            check(actual.equals(md5, ignoreCase = true)) {
                "spider jar 校验失败：期望 md5=" + md5 + "，实际=" + actual
            }
        }
        temp.writeBytes(bytes)
        if (temp.renameTo(jarFile)) Unit

        // 解包：dex 与 so
        var foundDex = false
        java.util.zip.ZipFile(jarFile).use { zip ->
            zip.entries().asSequence().forEach { entry ->
                if (entry.isDirectory) return@forEach
                val name = entry.name
                when {
                    name.endsWith(".dex") -> {
                        dexFile.outputStream().use { out ->
                            zip.getInputStream(entry).use { it.copyTo(out) }
                        }
                        foundDex = true
                    }
                    name.endsWith(".so") -> {
                        val soFile = File(dir, name.substringAfterLast('/'))
                        soFile.outputStream().use { out ->
                            zip.getInputStream(entry).use { it.copyTo(out) }
                        }
                    }
                }
            }
        }
        check(foundDex) { "spider jar 里没有 classes.dex，这不是一个 Android 可用的 spider 包" }
        makeReadOnly(dexFile)
    }

    /**
     * 关键点（真机踩出来的）：
     * 加固包的 .so 在 JNI_OnLoad 里会去 dex 里找 com.github.catvod.spider.DexNative，
     * 而 System.load 用的是「调用方」的 ClassLoader。宿主自己去 load，就只在 APK 里找，
     * 必然 ClassNotFoundException -> JNI 报 pending exception -> SIGABRT。
     * 所以正确做法是：宿主不 load，让 DexClassLoader（librarySearchPath 指向 so 目录）
     * 里的类自己 System.loadLibrary，JNI_OnLoad 才能看到同一 ClassLoader 的 dex。
     *
     * 另外 Android 14+ 要求动态 dex 不可写，所以先 setReadOnly 再用文件形式的 DexClassLoader。
     */
    private fun buildClassLoader(context: Context, jarFile: File, dexFile: File, dir: File): ClassLoader {
        makeReadOnly(dexFile)
        // 加固包会就地改写 dex/jar（自校验/解密），ART 在二次加载同一路径时会做 sha1 比对，
        // 不一致直接 abort（Check failed: dex_file_sha1 != external_dex_files_...）。
        // 所以每次都用一份全新的副本去挂 dexPath，绝不复用被改写过的文件。
        val freshJar = File(dir, "spider-load-" + System.currentTimeMillis() + ".jar")
        runCatching {
            if (jarFile.exists()) {
                jarFile.copyTo(freshJar, overwrite = true)
                makeReadOnly(freshJar)
            }
        }
        val optimized = File(dir, "opt").apply { mkdirs() }
        // 优先把整个 jar 挂进 dexPath：加固包会用 getResourceAsStream("assets/wexshinidie.guard")
        // 读自己包里的 asset，只挂 classes.dex 的话这个流是 null，解密流程直接 NPE。
        val jarLoader = if (freshJar.exists()) runCatching {
            DexClassLoader(
                freshJar.absolutePath,
                optimized.absolutePath,
                dir.absolutePath,
                context.classLoader,
            ) as ClassLoader
        } else Result.failure(IllegalStateException("jar missing"))
        if (jarLoader.isSuccess) return jarLoader.getOrThrow()

        val fileLoader = runCatching {
            DexClassLoader(
                dexFile.absolutePath,
                optimized.absolutePath,
                dir.absolutePath,
                context.classLoader,
            ) as ClassLoader
        }
        if (fileLoader.isSuccess) return fileLoader.getOrThrow()

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            return InMemoryDexClassLoader(ByteBuffer.wrap(dexFile.readBytes()), context.classLoader)
        }
        throw IllegalStateException("无法创建 Spider ClassLoader：" + (fileLoader.exceptionOrNull()?.message ?: ""))
    }

    private fun makeReadOnly(file: File) {
        runCatching {
            file.setReadOnly()
            file.setReadable(true, false)
            file.setExecutable(false, false)
            file.setWritable(false, false)
        }
    }

    private fun loadNativeLibs(dir: File) {
        dir.listFiles { file -> file.name.endsWith(".so") }?.forEach { so ->
            makeReadOnly(so)
            runCatching { System.load(so.absolutePath) }
        }
    }

    private fun classFor(api: String): Class<*> {
        val current = loader ?: throw IllegalStateException("Spider 运行时未初始化")
        val name = api.removePrefix(API_PREFIX)
        val candidates = listOf(
            CLASS_PREFIX + name,
            name,
            CLASS_PREFIX + api,
        )
        var lastError: Throwable? = null
        for (candidate in candidates) {
            try {
                return current.loadClass(candidate)
            } catch (e: Throwable) {
                lastError = e
            }
        }
        throw IllegalStateException(
            "找不到 Spider 类：" + candidates.first() + "（检查站点 api 字段是否写错；底层错误：" +
                (lastError?.message ?: "unknown") + "）",
        )
    }

    /** 这个站点是不是已经有现成的 spider 实例（有就不用再 Init，也就不会再弹加固包的 Toast）。 */
    fun hasInstance(site: TvBoxSite): Boolean = instances.containsKey(site.key + "|" + site.api)

    /** 取得（并初始化）某个站点对应的 spider 实例。 */
    fun instance(context: Context, config: TvBoxConfig, site: TvBoxSite): Any {
        ensureLoaded(context, config)
        // 必须先把缓存命中放在 Init.init 之前：加固包的 Init.init / BaseSpiderGuard 构造里会
        // 弹「本接口免费分享！切勿上当！」的 Toast，每次调用都重跑一遍 Init 就等于每次弹一次。
        val key = site.key + "|" + site.api
        instances[key]?.let { return it }

        // Init 里存的是 Application（加固包会把 context 转成 Application 用），
        // 传 Service/Activity 会被它的类型转换弄丢，静态字段仍是 null，后面就 NPE。
        val app = context.applicationContext ?: context
        // 不少 CatVod 包在构造函数/静态块里直接用 Spider.context（而不是 init 传进来的），
        // 这里先把静态 context 塞进去，避免它们拿到 null。
        runCatching { com.github.catvod.crawler.Spider.context = app }
        // 加固包自带 com.github.catvod.spider.Init（字段：Application + DexClassLoader），
        // 必须先调 Init.init(context)，它才会把 Application 塞进静态字段、并解出真正的 spider 实现。
        // 不调就必 NPE：Context.getCacheDir() on a null object reference。
        val initResult = runCatching {
            loader?.loadClass(INIT_CLASS)?.getMethod("init", Context::class.java)?.invoke(null, app)
        }
        if (initResult.isFailure) {
            android.util.Log.e("TvBoxSpider", "Init.init failed: " + describe(initResult.exceptionOrNull()!!))
        }

        val clazz = classFor(site.api)
        val instance = try {
            clazz.getDeclaredConstructor().newInstance()
        } catch (e: Throwable) {
            throw IllegalStateException(
                "Spider 类无法实例化：" + clazz.name + "（" + describe(e) + "）",
                e,
            )
        }
        // init(Context, String ext) 是 TVBox 的标准入口；老代码只有 init(Context)
        val ext = site.ext.ifBlank { "" }
        val initialized = runCatching {
            clazz.getMethod("init", Context::class.java, String::class.java)
                .invoke(instance, app, ext)
        }
        if (initialized.isFailure) {
            runCatching {
                clazz.getMethod("init", Context::class.java).invoke(instance, app)
            }.onFailure { e ->
                throw IllegalStateException("Spider init 失败：" + clazz.name + "（" + describe(e) + "）")
            }
        }
        instances[key] = instance
        return instance
    }

    fun homeContent(context: Context, config: TvBoxConfig, site: TvBoxSite): List<VodItem> {
        val raw = homeJson(context, config, site)
        if (raw.isBlank()) return emptyList()
        val root = JSONObject(raw)
        val list = root.optJSONArray("list") ?: return emptyList()
        val result = ArrayList<VodItem>(list.length())
        for (index in 0 until list.length()) {
            val obj = list.optJSONObject(index) ?: continue
            result.add(
                VodItem(
                    id = obj.optString("vod_id"),
                    name = obj.optString("vod_name"),
                    pic = obj.optString("vod_pic"),
                    remarks = obj.optString("vod_remarks"),
                    year = obj.optString("vod_year"),
                    area = obj.optString("vod_area"),
                    typeName = obj.optString("type_name"),
                ),
            )
        }
        return result
    }

    /** 原始 homeContent JSON（子进程用）。 */
    fun homeJson(context: Context, config: TvBoxConfig, site: TvBoxSite): String {
        val instance = instance(context, config, site)
        return invokeString(instance, "homeContent", true)
            ?: invokeString(instance, "homeVideoContent")
            ?: ""
    }

    /** 原始 detailContent JSON（子进程用）。 */
    fun detailJson(context: Context, config: TvBoxConfig, site: TvBoxSite, vodId: String): String {
        val raw = detailJsonRaw(context, config, site, vodId)
        android.util.Log.d(
            "TvBoxSpider",
            "detailContent(" + site.api + ", id=" + vodId + ") -> len=" + raw.length + ", head=" + raw.take(160),
        )
        return raw
    }

    /** 分类内容：categoryContent(tid, pg, filter, extend)，extend 就是界面选中的筛选条件。 */
    fun categoryJson(
        context: Context,
        config: TvBoxConfig,
        site: TvBoxSite,
        tid: String,
        pg: String,
        extend: Map<String, String> = emptyMap(),
    ): String {
        val instance = instance(context, config, site)
        val method = instance.javaClass.methods.firstOrNull {
            it.name == "categoryContent" && it.parameterTypes.size == 4
        } ?: throw IllegalStateException("该 Spider 没有 categoryContent 方法")
        val extendMap = HashMap<String, String>(extend)
        val raw = runCatching { method.invoke(instance, tid, pg, extendMap.isNotEmpty(), extendMap) as? String }
            .getOrElse { e -> throw IllegalStateException("categoryContent 调用失败：" + describe(e)) }
        android.util.Log.d("TvBoxSpider", "categoryContent(tid=" + tid + ", pg=" + pg + ") -> len=" + (raw?.length ?: 0))
        return raw.orEmpty()
    }

    /** 搜索：拿关键词对应的 vod_id，用于 detail 返回空时兜底。 */
    fun searchJson(context: Context, config: TvBoxConfig, site: TvBoxSite, keyword: String): String {
        val instance = instance(context, config, site)
        val method = instance.javaClass.methods.firstOrNull {
            it.name == "searchContent" && it.parameterTypes.size == 2
        } ?: return ""
        val raw = runCatching { method.invoke(instance, keyword, true) as? String }.getOrNull().orEmpty()
        android.util.Log.d("TvBoxSpider", "searchContent(" + keyword + ") -> len=" + raw.length)
        return raw
    }

    private fun detailJsonRaw(context: Context, config: TvBoxConfig, site: TvBoxSite, vodId: String): String {
        val instance = instance(context, config, site)
        val method = instance.javaClass.methods.firstOrNull {
            it.name == "detailContent" && it.parameterTypes.size == 1
        } ?: throw IllegalStateException("该 Spider 没有 detailContent 方法：" + instance.javaClass.name)
        return runCatching { method.invoke(instance, listOf(vodId)) as? String }
            .getOrElse { e -> throw IllegalStateException("detailContent 调用失败：" + describe(e)) }
            ?: throw IllegalStateException("detailContent 返回 null")
    }

    fun detailContent(context: Context, config: TvBoxConfig, site: TvBoxSite, vodId: String): VodDetail {
        val instance = instance(context, config, site)
        val method = instance.javaClass.methods.firstOrNull {
            it.name == "detailContent" && it.parameterTypes.size == 1
        } ?: throw IllegalStateException("该 Spider 没有 detailContent 方法：" + instance.javaClass.name)
        val arg = listOf(vodId)
        val raw = runCatching { method.invoke(instance, arg) as? String }.getOrElse { e ->
            throw IllegalStateException("detailContent 调用失败：" + describe(e))
        } ?: throw IllegalStateException("detailContent 返回 null")
        val list = JSONObject(raw).optJSONArray("list")
            ?: throw IllegalStateException("detailContent 返回里没有 list")
        val obj = list.optJSONObject(0) ?: throw IllegalStateException("detailContent list 为空")
        return com.example.tvbox.source.MacCmsSource.detailFromJsonObject(obj)
    }

    /** 返回可直接播放的地址；需要解析器的情况明确报错（阶段 5 接入 parses）。 */
    fun playerContent(
        context: Context,
        config: TvBoxConfig,
        site: TvBoxSite,
        flag: String,
        episodeUrl: String,
    ): String {
        val instance = instance(context, config, site)
        val method = instance.javaClass.methods.firstOrNull {
            it.name == "playerContent" && it.parameterTypes.size == 3
        } ?: throw IllegalStateException("该 Spider 没有 playerContent 方法：" + instance.javaClass.name)
        val vipFlags = config.parses.map { it.name }.filter { it.isNotBlank() }
        val raw = runCatching { method.invoke(instance, flag, episodeUrl, vipFlags) as? String }
            .getOrElse { e -> throw IllegalStateException("playerContent 调用失败：" + describe(e)) }
            ?: throw IllegalStateException("playerContent 返回 null")
        val json = JSONObject(raw)
        val parse = json.optInt("parse", 0)
        val url = json.optString("url")
        if (parse == 1) {
            throw IllegalStateException(
                "该线路需要解析器（parse=1）：" + url.take(120) + "；解析器接入是阶段 5 的工作",
            )
        }
        if (url.isBlank()) throw IllegalStateException("playerContent 没有返回播放地址：" + raw.take(160))
        return url
    }

    private fun invokeString(instance: Any, name: String, vararg args: Any?): String? {
        val method = instance.javaClass.methods.firstOrNull {
            it.name == name && it.parameterTypes.size == args.size
        } ?: return null
        return runCatching { method.invoke(instance, *args) as? String }
            .getOrElse { e ->
                throw IllegalStateException(name + " 调用失败：" + describe(e))
            }
    }

    /** 调试用：把某个类的字段/方法签名打出来，方便补齐宿主 API。 */
    fun dumpType(name: String): String = runCatching {
        val current = loader ?: return@runCatching "loader=null"
        val clazz = Class.forName(name, false, current)
        val fields = clazz.declaredFields.joinToString(", ") { field ->
            java.lang.reflect.Modifier.toString(field.modifiers) + " " + field.type.simpleName + " " + field.name
        }
        val methods = clazz.declaredMethods.take(25).joinToString(", ") { method ->
            method.name + "(" + method.parameterTypes.joinToString(",") { it.simpleName } + ")"
        }
        name + " || fields: [" + fields + "] || methods: [" + methods + "]"
    }.getOrElse { name + " dump failed: " + it.message }

    private fun describe(e: Throwable): String {
        var cause: Throwable = e
        while (cause.cause != null && cause.cause !== cause) cause = cause.cause!!
        return when (cause) {
            is NoClassDefFoundError -> "宿主缺少类 " + cause.message + "（需要补齐 catvod 宿主 API）"
            is ClassNotFoundException -> "找不到类 " + cause.message
            is UnsatisfiedLinkError -> "原生库加载失败：" + cause.message
            else -> (cause.javaClass.simpleName + ": " + (cause.message ?: "")).take(200)
        }
    }

    private fun md5Of(text: String): String = md5Of(text.toByteArray())

    private fun md5Of(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("MD5").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
