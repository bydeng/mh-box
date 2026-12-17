package io.singbox.compose.update

import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateSecurityTest {
    @Test
    fun parsesOnlyStrictOfficialReleaseMetadata() {
        val update = UpdateSecurity.parseRelease(
            releaseJson(
                tag = "v0.1.25",
                assetName = "mh-box-0.1.25-08ce357.apk",
                digest = "sha256:${"a".repeat(64)}",
            ),
            currentVersion = "0.1.24",
        )

        requireNotNull(update)
        assertEquals("0.1.25", update.version)
        assertEquals("v0.1.25", update.tag)
        assertEquals("a".repeat(64), update.expectedSha256)
        assertNull(
            UpdateSecurity.parseRelease(
                releaseJson(
                    tag = "v0.1.24",
                    assetName = "mh-box-0.1.24-08ce357.apk",
                ),
                currentVersion = "0.1.24",
            ),
        )
    }

    @Test
    fun picksHighestStableReleaseWhenLatestPointerIsStale() {
        val releases = JSONArray()
            .put(releaseJson("v0.1.27", "mh-box-0.1.27-7584a53.apk"))
            .put(releaseJson("v0.1.28", "mh-box-0.1.28-81e9654.apk"))
            .put(
                releaseJson("v0.1.29", "mh-box-0.1.29-decaf00.apk")
                    .put("prerelease", true),
            )

        val update = UpdateSecurity.parseLatestRelease(releases, "0.1.27")

        requireNotNull(update)
        assertEquals("0.1.28", update.version)
        assertNull(UpdateSecurity.parseLatestRelease(releases, "0.1.28"))
    }

    @Test
    fun rejectsTraversalTagsAssetNamesHostsAndInvalidDigest() {
        val cases = listOf(
            releaseJson(
                tag = "../../v0.1.25",
                assetName = "mh-box-0.1.25-08ce357.apk",
            ),
            releaseJson(
                tag = "v0.1.25",
                assetName = "../../mh-box.apk",
            ),
            releaseJson(
                tag = "v0.1.25",
                assetName = "mh-box-0.1.25-08ce357.apk",
                url = "https://evil.example/bydeng/mh-box/releases/download/v0.1.25/mh-box-0.1.25-08ce357.apk",
            ),
            releaseJson(
                tag = "v0.1.25",
                assetName = "mh-box-0.1.25-08ce357.apk",
                digest = "md5:1234",
            ),
            releaseJson(
                tag = "v0.1.25",
                assetName = "mh-box-0.1.25-08ce357.apk",
                size = UpdateSecurity.MAX_APK_SIZE + 1,
            ),
        )

        cases.forEach { release ->
            assertTrue(
                runCatching {
                    UpdateSecurity.parseRelease(release, "0.1.24")
                }.isFailure,
            )
        }
    }

    @Test
    fun archiveValidationRejectsTraversalWrongSizeAndWrongDigest() {
        val directory = Files.createTempDirectory("mhbox-update-security").toFile()
        try {
            val traversal = File(directory, "traversal.apk")
            writeZip(traversal, listOf("AndroidManifest.xml", "../outside"))
            val baseUpdate = updateFor(traversal)
            assertTrue(
                runCatching {
                    UpdateSecurity.validateArchive(traversal, baseUpdate)
                }.isFailure,
            )

            val valid = File(directory, "valid.apk")
            writeZip(valid, listOf("AndroidManifest.xml", "classes.dex"))
            val digest = sha256(valid)
            val update = updateFor(valid, digest)
            UpdateSecurity.validateArchive(valid, update)
            assertTrue(
                runCatching {
                    UpdateSecurity.validateArchive(
                        valid,
                        update.copy(expectedSha256 = "0".repeat(64)),
                    )
                }.isFailure,
            )
            assertTrue(
                runCatching {
                    UpdateSecurity.validateArchive(
                        valid,
                        update.copy(apkSize = valid.length() + 1),
                    )
                }.isFailure,
            )
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun failedSignatureOrIdentityValidationNeverOverwritesPublishedFile() {
        val directory = Files.createTempDirectory("mhbox-update-publish").toFile()
        try {
            val candidate = File(directory, "candidate.apk")
            writeZip(candidate, listOf("AndroidManifest.xml", "classes.dex"))
            val update = updateFor(candidate, sha256(candidate))
            val published = File(directory, "mh-box-update.apk")
            published.writeText("previous-valid-apk")
            val installed = ApkIdentity(
                packageName = "com.bydeng.mhbox",
                versionCode = 10,
                signerHashes = setOf("official-signer"),
            )
            val wrongSigner = installed.copy(signerHashes = setOf("attacker-signer"))

            val result = runCatching {
                UpdateSecurity.validateAndPublish(
                    candidate = candidate,
                    published = published,
                    update = update,
                    archiveIdentity = wrongSigner,
                    installedIdentity = installed,
                )
            }

            assertTrue(result.isFailure)
            assertEquals("previous-valid-apk", published.readText())
            assertTrue(candidate.isFile)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun rejectsWrongPackageDowngradeAndWrongSigner() {
        val installed = ApkIdentity(
            packageName = "com.bydeng.mhbox",
            versionCode = 10,
            signerHashes = setOf("official"),
        )

        assertTrue(
            runCatching {
                UpdateSecurity.validateIdentity(
                    installed.copy(packageName = "com.attacker"),
                    installed,
                    "0.1.25",
                )
            }.isFailure,
        )
        assertTrue(
            runCatching {
                UpdateSecurity.validateIdentity(
                    installed.copy(versionCode = 10),
                    installed,
                    "0.1.25",
                )
            }.isFailure,
        )
        assertTrue(
            runCatching {
                UpdateSecurity.validateIdentity(
                    installed.copy(signerHashes = setOf("other")),
                    installed,
                    "0.1.25",
                )
            }.isFailure,
        )
        assertFalse(UpdateSecurity.isSafeArchiveEntryName("/absolute"))
        assertFalse(UpdateSecurity.isSafeArchiveEntryName("C:\\absolute"))
    }

    private fun releaseJson(
        tag: String,
        assetName: String,
        url: String =
            "https://github.com/bydeng/mh-box/releases/download/$tag/$assetName",
        digest: String? = null,
        size: Long = 2_000_000L,
    ): JSONObject {
        val asset = JSONObject()
            .put("name", assetName)
            .put("browser_download_url", url)
            .put("size", size)
        if (digest != null) asset.put("digest", digest)
        return JSONObject()
            .put("tag_name", tag)
            .put("body", "notes")
            .put("assets", JSONArray().put(asset))
    }

    private fun updateFor(file: File, digest: String? = null): AppUpdate {
        val version = "0.1.25"
        val tag = "v$version"
        val assetName = "mh-box-$version-08ce357.apk"
        return AppUpdate(
            version = version,
            tag = tag,
            releaseNotes = "",
            apkUrl = "https://github.com/bydeng/mh-box/releases/download/$tag/$assetName",
            apkSize = file.length(),
            expectedSha256 = digest,
            assetName = assetName,
        )
    }

    private fun writeZip(file: File, names: List<String>) {
        val padding = ByteArray(1_100_000).also {
            java.util.Random(42).nextBytes(it)
        }
        ZipOutputStream(file.outputStream().buffered()).use { output ->
            names.forEachIndexed { index, name ->
                output.putNextEntry(ZipEntry(name))
                if (index == 0) {
                    output.write(byteArrayOf(1, 2, 3))
                } else {
                    output.write(padding)
                }
                output.closeEntry()
            }
        }
    }

    private fun sha256(file: File): String =
        MessageDigest.getInstance("SHA-256")
            .digest(file.readBytes())
            .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
}
