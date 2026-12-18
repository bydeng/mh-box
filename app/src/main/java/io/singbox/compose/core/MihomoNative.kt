package io.singbox.compose.core

import java.lang.reflect.InvocationTargetException

/**
 * Thin reflection boundary around the gomobile-generated AAR.
 *
 * Reflection keeps JVM-only tests and the Android shell independent of the
 * generated class while still packaging exactly one native engine. The AAR is
 * built from the pinned mihomo source by scripts/build-mihomo-bridge.sh.
 */
internal object MihomoNative {
    private const val GENERATED_CLASS = "io.singbox.compose.mobile.Mobile"

    fun prepareProfile(
        config: String,
        home: String,
        tunFd: Int,
        proxyPort: Int,
        controllerPort: Int,
        secret: String,
        vpnMode: Boolean,
        allowLan: Boolean,
        ipv6: Boolean,
        overrideDns: Boolean,
        dnsOverrideJson: String,
        overrideProxyProviders: Boolean,
        proxyProviderOverrideJson: String,
        stack: String,
    ): String = invoke(
        "prepareProfile",
        arrayOf<Class<*>>(
            String::class.java,
            String::class.java,
            Long::class.javaPrimitiveType!!,
            Long::class.javaPrimitiveType!!,
            Long::class.javaPrimitiveType!!,
            String::class.java,
            Boolean::class.javaPrimitiveType!!,
            Boolean::class.javaPrimitiveType!!,
            Boolean::class.javaPrimitiveType!!,
            Boolean::class.javaPrimitiveType!!,
            String::class.java,
            Boolean::class.javaPrimitiveType!!,
            String::class.java,
            String::class.java,
        ),
        config,
        home,
        tunFd.toLong(),
        proxyPort.toLong(),
        controllerPort.toLong(),
        secret,
        vpnMode,
        allowLan,
        ipv6,
        overrideDns,
        dnsOverrideJson,
        overrideProxyProviders,
        proxyProviderOverrideJson,
        stack,
    ) as String

    fun start(config: String, home: String) {
        invoke(
            "start",
            arrayOf(String::class.java, String::class.java),
            config,
            home,
        )
    }

    fun stop() {
        invoke("stop", emptyArray())
    }

    fun isRunning(): Boolean = invoke("isRunning", emptyArray()) as Boolean

    fun proxyGroupOrder(): String = invoke("proxyGroupOrder", emptyArray()) as String

    fun tunRouteAddresses(config: String): String = invoke(
        "tunRouteAddresses",
        arrayOf(String::class.java),
        config,
    ) as String

    fun version(): String = invoke("version", emptyArray()) as String

    private fun invoke(
        methodName: String,
        parameterTypes: Array<Class<*>>,
        vararg arguments: Any?,
    ): Any? = try {
        val method = Class.forName(GENERATED_CLASS).getMethod(methodName, *parameterTypes)
        method.invoke(null, *arguments)
    } catch (error: InvocationTargetException) {
        throw IllegalStateException(
            error.targetException.message ?: error.targetException.javaClass.simpleName,
            error.targetException,
        )
    } catch (error: ReflectiveOperationException) {
        throw IllegalStateException("mihomo 原生库未打包或版本不匹配", error)
    }
}
