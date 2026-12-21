package com.example

import com.example.data.ChatMessage
import com.example.data.MAX_MEDIA_BASE64_LEN
import com.example.data.MAX_MEDIA_RAW_BYTES
import com.example.data.STORY_DURATION_MS
import com.example.data.buildChatId
import com.example.data.buildMediaCacheKey
import com.example.data.buildVersionedUrl
import com.example.data.computeNextRetryState
import com.example.data.computeScaledDimensions
import com.example.data.getDirectApkDownloadUrl
import com.example.data.isSoleAdmin
import com.example.data.isStoryActive
import com.example.data.isStorySeenByUser
import com.example.data.mergeMessagesWithDedup
import com.example.data.normalizeUsername
import com.example.data.validateUsername
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class NeonChatCoreTests {

    @Test
    fun adminGuard_allowsOnlyVerifiedSoleAdmin() {
        assertTrue(isSoleAdmin("ayazbugti100@gmail.com", true))
        assertTrue(isSoleAdmin("AYAZBUGTI100@GMAIL.COM", true))
        assertFalse(isSoleAdmin("ayazbugti100@gmail.com", false))
        assertFalse(isSoleAdmin("other@gmail.com", true))
        assertFalse(isSoleAdmin(null, true))
    }

    @Test
    fun usernameNormalizationAndValidation() {
        assertEquals("ayaz_bugti99", normalizeUsername("  @Ayaz_Bugti!99  "))
        assertEquals(20, normalizeUsername("a".repeat(35)).length)
        assertNull(validateUsername("ayaz_123"))
        assertNull(validateUsername("@neon_user"))
        assertNotNull(validateUsername("ab"))
        assertNotNull(validateUsername("a".repeat(21)))
        assertNotNull(validateUsername("bad-name!"))
    }

    @Test
    fun chatId_isDeterministicRegardlessOfOrder() {
        assertEquals(buildChatId("uid_a", "uid_b"), buildChatId("uid_b", "uid_a"))
        assertEquals("alpha__zeta", buildChatId("zeta", "alpha"))
    }

    @Test
    fun scalingAndMediaSizeBudget() {
        val (w, h) = computeScaledDimensions(4000, 2000, 1280)
        assertEquals(1280, w)
        assertEquals(640, h)
        val (sw, sh) = computeScaledDimensions(400, 300, 1280)
        assertEquals(400, sw)
        assertEquals(300, sh)
        assertTrue(MAX_MEDIA_RAW_BYTES <= 220 * 1024)
        assertTrue(MAX_MEDIA_BASE64_LEN < 1_000_000)
    }

    @Test
    fun mediaVersionCacheBustingKeys() {
        assertEquals(
            "https://cdn.example.com/banner.webp?v=2&t=1234",
            buildVersionedUrl("https://cdn.example.com/banner.webp", 2L, 1234L),
        )
        assertEquals(
            "https://cdn.example.com/banner.webp?fit=crop&v=3&t=5678",
            buildVersionedUrl("https://cdn.example.com/banner.webp?fit=crop", 3L, 5678L),
        )
        val key1 = buildMediaCacheKey("config/app_banner_media", 1L, 100L)
        val key2 = buildMediaCacheKey("config/app_banner_media", 2L, 200L)
        assertNotEquals(key1, key2)
    }

    @Test
    fun messageDeduplicationAndRetryTransitions() {
        val server = listOf(
            ChatMessage(
                id = "msg_1",
                clientTempId = "tmp_1",
                text = "Hello",
                status = "sent",
                createdAt = Timestamp(Date(1000L)),
            )
        )
        val pending = listOf(
            ChatMessage(
                id = "tmp_1",
                clientTempId = "tmp_1",
                text = "Hello",
                status = "sending",
                localOrderMs = 999L,
            ),
            ChatMessage(
                id = "tmp_2",
                clientTempId = "tmp_2",
                text = "Offline note",
                status = "failed",
                localOrderMs = 2000L,
            ),
        )
        val merged = mergeMessagesWithDedup(server, pending)
        assertEquals(2, merged.size)
        assertEquals("sent", merged.first { it.clientTempId == "tmp_1" }.status)
        assertEquals("failed", merged.first { it.clientTempId == "tmp_2" }.status)

        assertEquals("failed", computeNextRetryState("sending", false))
        assertEquals("sending", computeNextRetryState("failed", false))
        assertEquals("sent", computeNextRetryState("sending", true))
    }

    @Test
    fun storySeenAndExpiryRules() {
        assertTrue(isStorySeenByUser("s1", setOf("s1"), emptySet()))
        assertTrue(isStorySeenByUser("s2", emptySet(), setOf("s2")))
        assertFalse(isStorySeenByUser("s3", setOf("s1"), emptySet()))

        val now = 1_700_000_000_000L
        assertTrue(isStoryActive(Timestamp(Date(now + STORY_DURATION_MS)), now))
        assertFalse(isStoryActive(Timestamp(Date(now - 5_000L)), now))
        assertTrue(isStoryActive(null, now))
    }

    @Test
    fun directApkDownloadUrl_returnsGitHubLatestReleaseAssetUrl() {
        assertEquals(
            "https://github.com/fayyaz/neon-chat/releases/latest/download/neon-chat-latest.apk",
            getDirectApkDownloadUrl(" fayyaz ", "/neon-chat/"),
        )
    }
}
