package com.example

import com.example.data.media.MediaFolder
import com.example.data.media.MediaStorageEngine
import com.example.data.media.MediaValidationResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/**
 * Phase 2 Verification Suite:
 * Validates Firebase Cloud Storage media validation, resizing, SHA-256 deduplication,
 * folder organization, Base64 parsing, and resumable migration safety guarantees.
 */
class MediaStorageAndMigrationTest {

    @Test
    fun imageValidation_acceptsJpgJpegPngWebp_andRejectsUnsupportedOrOversized() {
        assertTrue(MediaStorageEngine.validateImageInput("image/jpeg", "avatar.jpg", 250_000) is MediaValidationResult.Valid)
        assertTrue(MediaStorageEngine.validateImageInput("image/jpg", "cover.jpeg", 500_000) is MediaValidationResult.Valid)
        assertTrue(MediaStorageEngine.validateImageInput("image/png", "poster.png", 1_000_000) is MediaValidationResult.Valid)
        assertTrue(MediaStorageEngine.validateImageInput("image/webp", "photo.webp", 300_000) is MediaValidationResult.Valid)
        // Extension fallback when MIME is omitted
        assertTrue(MediaStorageEngine.validateImageInput(null, "upload.webp", 120_000) is MediaValidationResult.Valid)

        assertTrue(MediaStorageEngine.validateImageInput("image/gif", "anim.gif", 40_000) is MediaValidationResult.Valid)

        // Rejected formats
        assertTrue(MediaStorageEngine.validateImageInput("image/svg+xml", "exploit.svg", 12_000) is MediaValidationResult.Invalid)
        assertTrue(MediaStorageEngine.validateImageInput("application/pdf", "doc.pdf", 40_000) is MediaValidationResult.Invalid)
        assertTrue(MediaStorageEngine.validateImageInput("application/octet-stream", "payload.apk", 40_000) is MediaValidationResult.Invalid)

        // Rejected empty & oversized (>10 MB)
        assertTrue(MediaStorageEngine.validateImageInput("image/jpeg", "empty.jpg", 0L) is MediaValidationResult.Invalid)
        assertTrue(
            MediaStorageEngine.validateImageInput("image/jpeg", "huge.jpg", 12L * 1024 * 1024, maxBytes = 10L * 1024 * 1024)
                is MediaValidationResult.Invalid
        )
    }

    @Test
    fun dimensionScaling_preservesAspectRatio_andNeverUpscales() {
        // Large landscape downscaled cleanly
        assertEquals(1280 to 720, MediaStorageEngine.computeTargetDimensions(3840, 2160, 1280))
        // Large portrait downscaled cleanly
        assertEquals(540 to 1080, MediaStorageEngine.computeTargetDimensions(1080, 2160, 1080))
        // Small avatar is NOT upscaled
        assertEquals(300 to 300, MediaStorageEngine.computeTargetDimensions(300, 300, 512))
        // OOM-safe inSampleSize scales down 4K camera frames
        assertTrue(MediaStorageEngine.computeInSampleSize(4000, 3000, 512) >= 2)
        assertEquals(1, MediaStorageEngine.computeInSampleSize(500, 500, 1080))
    }

    @Test
    fun sha256Deduplication_isDeterministicAndScopedByFolderAndOwner() {
        val sampleA = "lala-live-photo-bytes-A".toByteArray()
        val sampleB = "lala-live-photo-bytes-B".toByteArray()

        val hashA1 = MediaStorageEngine.computeSha256Hex(sampleA)
        val hashA2 = MediaStorageEngine.computeSha256Hex(sampleA)
        val hashB = MediaStorageEngine.computeSha256Hex(sampleB)

        assertEquals(64, hashA1.length)
        assertEquals(hashA1, hashA2)
        assertFalse(hashA1 == hashB)

        val docId1 = MediaStorageEngine.buildAssetDocumentId(MediaFolder.USER_AVATAR, "uid_123", hashA1)
        val docId2 = MediaStorageEngine.buildAssetDocumentId(MediaFolder.USER_AVATAR, "uid_123", hashA2)
        val docIdDifferentUser = MediaStorageEngine.buildAssetDocumentId(MediaFolder.USER_AVATAR, "uid_999", hashA1)

        assertEquals(docId1, docId2)
        assertFalse(docId1 == docIdDifferentUser)
        assertTrue(docId1.length <= 120)
    }

    @Test
    fun storagePaths_matchOrganizedFolderHierarchyAndSecurityRules() {
        val hash = MediaStorageEngine.computeSha256Hex("sample".toByteArray())
        val short = hash.take(24)

        assertEquals("users/u1/avatars/$short.webp", MediaStorageEngine.buildStoragePath(MediaFolder.USER_AVATAR, "u1", hash, "webp"))
        assertEquals("users/u1/covers/$short.webp", MediaStorageEngine.buildStoragePath(MediaFolder.USER_COVER, "u1", hash, "webp"))
        assertEquals("users/u1/photo_wall/$short.webp", MediaStorageEngine.buildStoragePath(MediaFolder.USER_PHOTO_WALL, "u1", hash, "webp"))
        assertEquals("liveRooms/host7/covers/$short.webp", MediaStorageEngine.buildStoragePath(MediaFolder.LIVE_ROOM_COVER, "host7", hash, "webp"))
        assertEquals("moments/u1/$short.webp", MediaStorageEngine.buildStoragePath(MediaFolder.MOMENT_POST, "u1", hash, "webp"))
        assertEquals(
            "chats/conv_42/u1/$short.webp",
            MediaStorageEngine.buildStoragePath(MediaFolder.CHAT_MEDIA, "u1", hash, "webp", secondaryScopeId = "conv_42")
        )
        assertEquals("official/banners/$short.webp", MediaStorageEngine.buildStoragePath(MediaFolder.OFFICIAL_BANNER, "ceo", hash, "webp"))
        assertEquals("official/announcements/$short.webp", MediaStorageEngine.buildStoragePath(MediaFolder.OFFICIAL_ANNOUNCEMENT, "ceo", hash, "webp"))
    }

    @Test
    fun base64DataUriParsing_detectsLegacyBlobsAndExtractsValidBytes() {
        val raw = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x01, 0x02)
        val b64 = Base64.getEncoder().encodeToString(raw)
        val dataUri = "data:image/jpeg;base64,$b64"
        val cloudUrl = "https://firebasestorage.googleapis.com/v0/b/gen-lang-client-0187003112.firebasestorage.app/o/users%2Fu1%2Favatars%2Fabc.webp?alt=media"

        assertTrue(MediaStorageEngine.isLegacyBase64Image(dataUri))
        assertFalse(MediaStorageEngine.isCloudStorageUrl(dataUri))

        assertFalse(MediaStorageEngine.isLegacyBase64Image(cloudUrl))
        assertTrue(MediaStorageEngine.isCloudStorageUrl(cloudUrl))

        val parsed = MediaStorageEngine.parseBase64DataUri(dataUri).getOrThrow()
        assertEquals("image/jpeg", parsed.mimeType)
        assertEquals("jpg", parsed.extension)
        assertEquals(raw.toList(), parsed.bytes.toList())

        // Reject unsupported SVG Base64
        assertTrue(MediaStorageEngine.parseBase64DataUri("data:image/svg+xml;base64,PHN2Zz48L3N2Zz4=").isFailure)
    }

    @Test
    fun resumableMigration_preservesOriginalOnFailure_andResumesCleanlyWithoutDuplicates() = runTest {
        val b64 = "data:image/png;base64," + Base64.getEncoder().encodeToString(byteArrayOf(1, 2, 3, 4))
        val existingCloud = "https://firebasestorage.googleapis.com/v0/b/lala/o/already.webp?alt=media"

        // Simulated Firestore records
        val dbState = mutableMapOf(
            "users/u1/avatarUri" to b64,
            "users/u2/avatarUri" to b64,
            "promoBanners/b1/mediaUrl" to existingCloud
        )
        val checkpoints = mutableSetOf<String>()
        var uploadCalls = 0
        var failSecondItem = true

        // Pass 1: u1 succeeds, u2 fails upload (must preserve u2's legacy Base64!), b1 skipped as already Cloud
        val pass1 = MediaStorageEngine.runResumableMigrationBatch(
            items = dbState.keys.toList(),
            completedCheckpoints = checkpoints,
            keyOf = { it },
            valueOf = { dbState[it] },
            uploadAndVerify = { key, _ ->
                uploadCalls++
                if (key == "users/u2/avatarUri" && failSecondItem) {
                    Result.failure(RuntimeException("Simulated network drop"))
                } else {
                    Result.success("https://firebasestorage.googleapis.com/v0/b/lala/o/${key.replace("/", "_")}.webp?alt=media")
                }
            },
            linkToFirestore = { key, url ->
                dbState[key] = url
                Result.success(Unit)
            }
        )

        assertEquals(3, pass1.totalScanned)
        assertEquals(2, pass1.base64Found)
        assertEquals(1, pass1.migratedCount)
        assertEquals(1, pass1.skippedAlreadyCloud)
        assertEquals(1, pass1.failedCount)
        assertTrue("u1 should be migrated to Cloud Storage", MediaStorageEngine.isCloudStorageUrl(dbState["users/u1/avatarUri"]))
        assertEquals("u2 original Base64 MUST be preserved when upload fails", b64, dbState["users/u2/avatarUri"])
        assertEquals(2, uploadCalls)

        // Pass 2 (Resume after network recovery): skips u1 (already Cloud) & b1 (already Cloud), migrates ONLY u2!
        failSecondItem = false
        val pass2 = MediaStorageEngine.runResumableMigrationBatch(
            items = dbState.keys.toList(),
            completedCheckpoints = checkpoints,
            keyOf = { it },
            valueOf = { dbState[it] },
            uploadAndVerify = { key, _ ->
                uploadCalls++
                Result.success("https://firebasestorage.googleapis.com/v0/b/lala/o/${key.replace("/", "_")}.webp?alt=media")
            },
            linkToFirestore = { key, url ->
                dbState[key] = url
                Result.success(Unit)
            }
        )

        assertEquals(3, pass2.totalScanned)
        assertEquals(1, pass2.base64Found)
        assertEquals(1, pass2.migratedCount)
        assertEquals(2, pass2.skippedAlreadyCloud)
        assertEquals(0, pass2.failedCount)
        assertEquals("Resume should upload ONLY the previously failed item", 3, uploadCalls)
        assertTrue(MediaStorageEngine.isCloudStorageUrl(dbState["users/u2/avatarUri"]))
    }
}
