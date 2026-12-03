package io.github.bilipurecdn.hook

import android.app.Application
import android.content.Context
import android.security.NetworkSecurityPolicy
import android.util.Log
import io.github.bilipurecdn.btr.BtrLocalProxy
import io.github.bilipurecdn.core.BtrCore
import io.github.bilipurecdn.core.RouteDecision
import io.github.bilipurecdn.core.RouteEngine
import io.github.bilipurecdn.core.ShieldConfig
import io.github.bilipurecdn.provider.ConfigProvider
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Modern LibXposed API 102 module entry point.
 *
 * - Detaches immediately in background push processes (`:push`, `:pushservice`, `:channel`).
 * - Uses `onPackageReady` with per-package and per-hook guards + protective exception mode.
 * - Lazily caches ShieldConfig every 60s via read-only ContentProvider (near-zero power impact).
 */
class HookEntry : XposedModule() {

    private val appAttachHooked = AtomicBoolean(false)
    private val hookedPackages: MutableSet<String> = Collections.newSetFromMap(ConcurrentHashMap())

    @Volatile
    private var hostContext: Context? = null
    @Volatile
    private var cachedConfig: ShieldConfig = ShieldConfig()
    private val lastConfigFetchMs = AtomicLong(0L)

    private val btrCore = BtrCore()
    private val btrProxy by lazy { BtrLocalProxy(btrCore) { getConfig() } }

    override fun onModuleLoaded(param: XposedModuleInterface.ModuleLoadedParam) {
        val processName = param.processName
        if (processName.endsWith(":push") ||
            processName.endsWith(":pushservice") ||
            processName.endsWith(":channel")
        ) {
            detach()
        }
    }

    override fun onPackageReady(param: XposedModuleInterface.PackageReadyParam) {
        val pkg = param.packageName
        if (pkg !in TARGET_PACKAGES) return
        if (!hookedPackages.add(pkg)) return

        val cl = param.classLoader
        hookApplicationAttach()
        hookLoopbackCleartext()
        hookIjkSegmentBuilder(cl)
        hookIjkMediaPlayer(cl)
        hookMossGrpcIfAvailable(cl)
    }

    private fun getConfig(): ShieldConfig {
        val ctx = hostContext ?: return cachedConfig
        val now = System.currentTimeMillis()
        if (now - lastConfigFetchMs.get() >= CONFIG_TTL_MS) {
            lastConfigFetchMs.set(now)
            ConfigProvider.queryFromHostApp(ctx)?.let { cachedConfig = it }
        }
        return cachedConfig
    }

    private fun hookApplicationAttach() {
        if (!appAttachHooked.compareAndSet(false, true)) return
        try {
            val attachMethod = Application::class.java.getDeclaredMethod("attach", Context::class.java)
            hook(attachMethod)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept { chain ->
                    val args = chain.args
                    if (args.isNotEmpty() && args[0] is Context) {
                        hostContext = args[0] as Context
                        lastConfigFetchMs.set(0L)
                    }
                    chain.proceed()
                }
        } catch (t: Throwable) {
            log(Log.WARN, TAG, "Failed to hook Application.attach", t)
        }
    }

    private fun hookLoopbackCleartext() {
        try {
            val method = NetworkSecurityPolicy::class.java.getDeclaredMethod(
                "isCleartextTrafficPermitted",
                String::class.java
            )
            hook(method)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept { chain ->
                    val args = chain.args
                    val host = args.firstOrNull() as? String
                    if (host == "127.0.0.1" && getConfig().btrEnabled) {
                        return@intercept true
                    }
                    chain.proceed()
                }
        } catch (t: Throwable) {
            log(Log.WARN, TAG, "Failed to hook NetworkSecurityPolicy", t)
        }
    }

    private fun hookIjkSegmentBuilder(cl: ClassLoader) {
        try {
            val builderClass = cl.loadClass("tv.danmaku.ijk.media.player.IjkMediaAsset\$MediaAssertSegment\$Builder")
            for (method in builderClass.declaredMethods) {
                val params = method.parameterTypes
                if (params.size == 1 && params[0] == String::class.java) {
                    val lower = method.name.lowercase()
                    if (lower.contains("url") || lower.contains("backup")) {
                        hook(method)
                            .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                            .intercept { chain ->
                                val rawArgs = chain.args.toTypedArray()
                                val original = rawArgs.firstOrNull() as? String
                                if (original != null) {
                                    rawArgs[0] = rewriteOrAccelerateUrl(original)
                                    return@intercept chain.proceed(rawArgs)
                                }
                                chain.proceed()
                            }
                    }
                } else if (params.size == 1 && List::class.java.isAssignableFrom(params[0])) {
                    hook(method)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .intercept { chain ->
                            val rawArgs = chain.args.toTypedArray()
                            val list = rawArgs.firstOrNull() as? List<*>
                            if (list != null && list.all { it is String }) {
                                @Suppress("UNCHECKED_CAST")
                                val filtered = RouteEngine.filterCandidateUrls(list as List<String>, getConfig())
                                rawArgs[0] = filtered
                                return@intercept chain.proceed(rawArgs)
                            }
                            chain.proceed()
                        }
                }
            }
        } catch (t: Throwable) {
            log(Log.WARN, TAG, "IjkMediaAsset Segment Builder hook skipped", t)
        }
    }

    private fun hookIjkMediaPlayer(cl: ClassLoader) {
        try {
            val playerClass = cl.loadClass("tv.danmaku.ijk.media.player.IjkMediaPlayer")
            for (method in playerClass.declaredMethods) {
                if (method.name == "setDataSource" &&
                    method.parameterTypes.isNotEmpty() &&
                    method.parameterTypes[0] == String::class.java
                ) {
                    hook(method)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .intercept { chain ->
                            val rawArgs = chain.args.toTypedArray()
                            val original = rawArgs.firstOrNull() as? String
                            if (original != null) {
                                rawArgs[0] = rewriteOrAccelerateUrl(original)
                                return@intercept chain.proceed(rawArgs)
                            }
                            chain.proceed()
                        }
                }
            }
        } catch (t: Throwable) {
            log(Log.WARN, TAG, "IjkMediaPlayer hook skipped", t)
        }
    }

    private fun hookMossGrpcIfAvailable(cl: ClassLoader) {
        try {
            val helperClass = cl.loadClass("com.bilibili.lib.moss.utils.RuntimeHelper")
            for (method in helperClass.declaredMethods) {
                if (method.name == "tf" && method.parameterTypes.isEmpty()) {
                    hook(method)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .intercept { chain ->
                            val result = chain.proceed()
                            // Optional non-intrusive pass-through when hookMossGrpc is enabled
                            result
                        }
                }
            }
        } catch (_: Throwable) {
            // Optional hook
        }
    }

    private fun rewriteOrAccelerateUrl(originalUrl: String): String {
        val cfg = getConfig()
        if (!cfg.enabled) return originalUrl

        val routedUrl = when (val decision = RouteEngine.route(originalUrl, cfg)) {
            is RouteDecision.Allow -> decision.url
            is RouteDecision.Rewrite -> decision.url
            is RouteDecision.Block -> originalUrl // single-URL fallback stays playable
        }

        if (cfg.btrEnabled && btrCore.isEligibleDonor(routedUrl, cfg)) {
            btrProxy.buildProxyUrl(routedUrl)?.let { return it }
        }
        return routedUrl
    }

    companion object {
        private const val TAG = "BiliPureCDN"
        private const val CONFIG_TTL_MS = 60_000L
        private val TARGET_PACKAGES = setOf(
            "tv.danmaku.bili",
            "com.bilibili.app.in",
            "com.bilibili.app.blue",
            "tv.danmaku.bilibilihd"
        )
    }
}
