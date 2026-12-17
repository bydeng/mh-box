package io.singbox.compose.core

import android.content.Context
import io.singbox.compose.BuildConfig
import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Installs immutable mihomo rule snapshots into the engine home. */
internal object MihomoAssets {
    private val lock = Any()

    fun ensure(context: Context): File = synchronized(lock) {
        val home = File(context.filesDir, "mihomo").apply { mkdirs() }
        val rules = File(home, "rules").apply { mkdirs() }
        val marker = File(rules, ".version")
        val expected = "${BuildConfig.VERSION_NAME}:${BuildConfig.CORE_SHA256}"
        if (marker.isFile && marker.readText() == expected && allPresent(rules)) {
            return@synchronized home
        }
        assets.forEach { (asset, target) ->
            val destination = File(rules, target)
            destination.parentFile?.mkdirs()
            val temporary = File(destination.parentFile, "${destination.name}.part")
            context.assets.open(asset).use { input ->
                FileOutputStream(temporary).use { output ->
                    input.copyTo(output)
                    output.flush()
                    output.fd.sync()
                }
            }
            moveAtomically(temporary, destination)
        }
        val markerTemporary = File(rules, ".version.part")
        FileOutputStream(markerTemporary).use { output ->
            output.write(expected.toByteArray(Charsets.UTF_8))
            output.flush()
            output.fd.sync()
        }
        moveAtomically(markerTemporary, marker)
        return home
    }

    private fun allPresent(rules: File): Boolean =
        assets.values.all { File(rules, it).let { file -> file.isFile && file.length() > 0 } }

    private fun moveAtomically(source: File, target: File) {
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
    }

    private val assets: Map<String, String> = mapOf(
        "geodata/GeoSite.dat" to "GeoSite.dat",
        "geodata/country.mmdb" to "country.mmdb",
        "rules/mrs/geosite-category-ads-all.mrs" to "mrs/geosite-category-ads-all.mrs",
        "rules/mrs/geosite-cn.mrs" to "mrs/geosite-cn.mrs",
        "rules/mrs/geoip-cn.mrs" to "mrs/geoip-cn.mrs",
        "rules/mrs/geosite-private.mrs" to "mrs/geosite-private.mrs",
        "rules/mrs/geosite-microsoft@cn.mrs" to "mrs/geosite-microsoft@cn.mrs",
        "rules/mrs/geosite-bilibili.mrs" to "mrs/geosite-bilibili.mrs",
        "rules/mrs/geosite-youtube.mrs" to "mrs/geosite-youtube.mrs",
        "rules/mrs/geosite-geolocation-!cn.mrs" to "mrs/geosite-geolocation-!cn.mrs",
        "rules/mrs/geosite-category-ai-!cn.mrs" to "mrs/geosite-category-ai-!cn.mrs",
        "rules/mrs/geosite-google.mrs" to "mrs/geosite-google.mrs",
        "rules/mrs/geosite-github.mrs" to "mrs/geosite-github.mrs",
        "rules/mrs/geosite-onedrive.mrs" to "mrs/geosite-onedrive.mrs",
        "rules/mrs/geosite-microsoft.mrs" to "mrs/geosite-microsoft.mrs",
        "rules/mrs/geosite-telegram.mrs" to "mrs/geosite-telegram.mrs",
        "rules/mrs/geoip-telegram.mrs" to "mrs/geoip-telegram.mrs",
        "rules/fakeipfilter-cn.list" to "fakeipfilter-cn.list",
        "rules/fakeipfilter-!cn.list" to "fakeipfilter-!cn.list",
    )
}
