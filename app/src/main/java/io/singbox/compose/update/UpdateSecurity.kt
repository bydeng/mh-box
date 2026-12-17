package io.singbox.compose.update

import java.io.File
import java.io.FileInputStream
import java.net.URI
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.zip.ZipFile
import org.json.JSONObject
import org.json.JSONArray

internal data class ApkIdentity(
    val packageName: String,
    val versionCode: Long,
    val signerHashes: Set<String>,
)

internal object UpdateSecurity {
    const val PUBLISHED_APK_NAME = "mh-box-update.apk"
    const val MAX_APK_SIZE = 256L * 1024L * 1024L
    const val MIN_APK_SIZE = 1_000_000L

    private const val OFFICIAL_REPOSITORY = "bydeng/mh-box"
    private val stableTag = Regex("""^v([0-9]+\.[0-9]+\.[0-9]+)$""")
    private val stableVersion = Regex("""^[0-9]+\.[0-9]+\.[0-9]+$""")
    private val digestPattern = Regex("""^sha256:([0-9a-fA-F]{64})$""")

    fun parseRelease(release: JSONObject, currentVersion: String): AppUpdate? {
        require(stableVersion.matches(currentVersion)) { "当前应用版本不是严格 SemVer" }
        val tag = release.optString("tag_name").trim()
        val version = stableTag.matchEntire(tag)?.groupValues?.get(1)
            ?: error("更新标签不是受支持的稳定 SemVer：$tag")
        if (!VersionComparator.isNewer(version, currentVersion)) return null

        val assets = release.optJSONArray("assets")
            ?: error("最新版本没有可下载的文件")
        val expectedAssetName = Regex(
            """^mh-box-${Regex.escape(version)}-[0-9a-f]{7}\.apk$""",
        )
        val apkAsset = buildList {
            for (index in 0 until assets.length()) {
                assets.optJSONObject(index)?.let(::add)
            }
        }.firstOrNull { asset ->
            expectedAssetName.matches(asset.optString("name").trim())
        } ?: error("最新版本没有名称合法的 APK 资产")

        val assetName = apkAsset.optString("name").trim()
        val apkUrl = apkAsset.optString("browser_download_url").trim()
        validateOfficialDownloadUrl(apkUrl, tag, assetName)
        val apkSize = apkAsset.optLong("size", -1)
        require(apkSize in MIN_APK_SIZE..MAX_APK_SIZE) { "更新 APK 大小不在允许范围" }
        val digest = apkAsset.optString("digest").trim().takeIf {
            it.isNotEmpty() && it != "null"
        }?.also { raw ->
            require(digestPattern.matches(raw)) { "更新 APK 摘要格式无效" }
        }

        return AppUpdate(
            version = version,
            tag = tag,
            releaseNotes = release.opt("body")
                ?.takeUnless { it == JSONObject.NULL }
                ?.toString()
                ?.trim()
                ?.take(MAX_RELEASE_NOTES_CHARS)
                .orEmpty(),
            apkUrl = apkUrl,
            apkSize = apkSize,
            expectedSha256 = digest?.substringAfter("sha256:")?.lowercase(),
            assetName = assetName,
        )
    }

    fun parseLatestRelease(releases: JSONArray, currentVersion: String): AppUpdate? {
        var newest: AppUpdate? = null
        for (index in 0 until releases.length()) {
            val release = releases.optJSONObject(index) ?: continue
            if (release.optBoolean("draft", false) ||
                release.optBoolean("prerelease", false)
            ) {
                continue
            }
            val candidate = runCatching {
                parseRelease(release, currentVersion)
            }.getOrNull() ?: continue
            if (newest == null ||
                VersionComparator.isNewer(candidate.version, newest.version)
            ) {
                newest = candidate
            }
        }
        return newest
    }

    fun validateUpdateForDownload(update: AppUpdate) {
        require(stableTag.matches(update.tag)) { "更新标签格式无效" }
        require(update.tag == "v${update.version}") { "更新标签与版本不一致" }
        require(stableVersion.matches(update.version)) { "更新版本不是严格 SemVer" }
        require(update.apkSize in MIN_APK_SIZE..MAX_APK_SIZE) { "更新 APK 大小无效" }
        validateOfficialDownloadUrl(update.apkUrl, update.tag, update.assetName)
        update.expectedSha256?.let {
            require(Regex("""^[0-9a-f]{64}$""").matches(it)) { "更新 APK 摘要格式无效" }
        }
    }

    fun validateAndPublish(
        candidate: File,
        published: File,
        update: AppUpdate,
        archiveIdentity: ApkIdentity,
        installedIdentity: ApkIdentity,
    ) {
        validateUpdateForDownload(update)
        validateArchive(candidate, update)
        validateIdentity(archiveIdentity, installedIdentity, update.version)
        if (published.parentFile?.isDirectory != true) {
            published.parentFile?.mkdirs()
        }
        moveAtomically(candidate, published)
    }

    fun validateArchive(file: File, update: AppUpdate) {
        require(file.isFile) { "下载的 APK 不存在" }
        val length = file.length()
        require(length == update.apkSize) { "下载的 APK 大小与官方资产不一致" }
        require(length in MIN_APK_SIZE..MAX_APK_SIZE) { "下载的 APK 大小无效" }

        val header = ByteArray(4)
        val count = FileInputStream(file).use { it.read(header) }
        require(count == 4 && header[0] == 'P'.code.toByte() &&
            header[1] == 'K'.code.toByte() &&
            (header[2].toInt() == 3 || header[2].toInt() == 5) &&
            (header[3].toInt() == 4 || header[3].toInt() == 6)
        ) { "下载内容不是有效的 ZIP/APK 归档" }

        var entries = 0
        var totalUncompressed = 0L
        var hasManifest = false
        ZipFile(file).use { archive ->
            val iterator = archive.entries()
            while (iterator.hasMoreElements()) {
                val entry = iterator.nextElement()
                entries++
                require(entries <= MAX_ZIP_ENTRIES) { "APK 归档条目数量异常" }
                require(isSafeArchiveEntryName(entry.name)) { "APK 归档包含不安全路径" }
                totalUncompressed += entry.size.coerceAtLeast(0)
                require(totalUncompressed <= MAX_UNCOMPRESSED_APK_BYTES) {
                    "APK 解压后大小异常"
                }
                if (entry.name == "AndroidManifest.xml") hasManifest = true
            }
        }
        require(hasManifest) { "APK 归档缺少 AndroidManifest.xml" }

        update.expectedSha256?.let { expected ->
            val actual = sha256(file)
            require(actual == expected) { "APK SHA-256 与官方摘要不一致" }
        }
    }

    fun validateIdentity(
        archive: ApkIdentity,
        installed: ApkIdentity,
        expectedVersion: String,
    ) {
        require(stableVersion.matches(expectedVersion)) { "更新版本格式无效" }
        validateInstallCompatibility(archive, installed)
    }

    fun validateInstallCompatibility(
        archive: ApkIdentity,
        installed: ApkIdentity,
    ) {
        require(archive.packageName == installed.packageName) { "下载文件的包名不匹配" }
        require(archive.versionCode > installed.versionCode) { "下载的 APK 版本不高于当前版本" }
        require(
            installed.signerHashes.isNotEmpty() &&
                archive.signerHashes.isNotEmpty() &&
                installed.signerHashes == archive.signerHashes,
        ) {
            "APK 签名与当前安装不一致，无法覆盖安装；如当前是调试版或旧签名版，请备份后卸载再安装正式版"
        }
    }

    fun isSafeArchiveEntryName(name: String): Boolean {
        if (name.isEmpty() || name.indexOf('\u0000') >= 0) return false
        if (name.startsWith('/') || name.startsWith('\\')) return false
        if (Regex("""^[A-Za-z]:""").containsMatchIn(name)) return false
        return name.split('/', '\\').none { it == ".." }
    }

    private fun validateOfficialDownloadUrl(url: String, tag: String, assetName: String) {
        val uri = runCatching { URI(url) }.getOrNull()
            ?: error("更新接口返回了无效的下载地址")
        require(uri.scheme.equals("https", ignoreCase = true)) {
            "更新接口返回了不安全的下载地址"
        }
        require(uri.host.equals("github.com", ignoreCase = true)) {
            "更新下载地址不是官方 GitHub Release"
        }
        require(uri.rawUserInfo == null && uri.rawQuery == null && uri.rawFragment == null) {
            "更新下载地址包含不允许的组成部分"
        }
        val expectedPath = "/$OFFICIAL_REPOSITORY/releases/download/$tag/$assetName"
        require(uri.rawPath == expectedPath) { "更新下载地址与官方 Release 资产不匹配" }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
    }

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

    private const val MAX_RELEASE_NOTES_CHARS = 32_768
    private const val MAX_ZIP_ENTRIES = 200_000
    private const val MAX_UNCOMPRESSED_APK_BYTES = 1024L * 1024L * 1024L
}
