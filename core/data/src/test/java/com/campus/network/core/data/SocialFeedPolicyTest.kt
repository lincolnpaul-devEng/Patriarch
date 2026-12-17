package com.campus.network.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialFeedPolicyTest {

    @Test
    fun `formatFeedRelativeTime formats now, minutes, hours, and days`() {
        val now = 1_700_000_000_000L
        assertEquals("now", formatFeedRelativeTime(0L, now))
        assertEquals("now", formatFeedRelativeTime(now - 20_000L, now))
        assertEquals("6m ago", formatFeedRelativeTime(now - (6 * 60_000L), now))
        assertEquals("3h ago", formatFeedRelativeTime(now - (3 * 3_600_000L), now))
        assertEquals("2d ago", formatFeedRelativeTime(now - (2 * 86_400_000L), now))
    }

    @Test
    fun `sanitizeFeedHandle produces lowercase handle without spaces`() {
        assertEquals("lincolnpaul", sanitizeFeedHandle("Lincoln Paul", "usr-1"))
        assertEquals("mifella", sanitizeFeedHandle("mifella", "usr-2"))
        assertEquals("usr42", sanitizeFeedHandle("Student", "usr-42"))
    }

    @Test
    fun `filterFeedPosts separates For You from Following and matches search query`() {
        val sample = listOf(
            FeedPost(
                id = "1",
                authorId = "u1",
                authorName = "Lincoln Paul",
                authorHandle = "lincolnpaul",
                authorAvatarUrl = null,
                body = "Cooking something special in engineering lab",
                imageUrl = null
            ),
            FeedPost(
                id = "2",
                authorId = "u2",
                authorName = "Emmanuel Juma",
                authorHandle = "emmanuel",
                authorAvatarUrl = null,
                body = "Bloom by Paper Kites",
                imageUrl = null
            ),
            FeedPost(
                id = "3",
                authorId = "me",
                authorName = "Self User",
                authorHandle = "self",
                authorAvatarUrl = null,
                body = "My campus update",
                imageUrl = null
            )
        )

        assertEquals(3, filterFeedPosts(sample, FeedMode.FOR_YOU, setOf("u1"), currentUserId = "me").size)
        val followingOnly = filterFeedPosts(sample, FeedMode.FOLLOWING, setOf("u1"), currentUserId = "me")
        assertEquals(listOf("1", "3"), followingOnly.map { it.id })

        val searchMatches = filterFeedPosts(sample, FeedMode.FOR_YOU, emptySet(), query = "paper kites")
        assertEquals(listOf("2"), searchMatches.map { it.id })
    }

    @Test
    fun `formatFeedAudioDuration formats seconds into minutes and zero-padded seconds`() {
        assertEquals("0:00", formatFeedAudioDuration(null))
        assertEquals("0:00", formatFeedAudioDuration(-5))
        assertEquals("0:14", formatFeedAudioDuration(14))
        assertEquals("1:05", formatFeedAudioDuration(65))
    }

    @Test
    fun `hasFeedComposerContent allows emoji text, image, gif, or audio and rejects empty`() {
        assertFalse(hasFeedComposerContent("   ", hasImage = false, gifUrl = null, hasAudio = false))
        assertTrue(hasFeedComposerContent("🔥"))
        assertTrue(hasFeedComposerContent("", hasImage = true))
        assertTrue(hasFeedComposerContent("", gifUrl = "https://media.giphy.com/media/abc/giphy.gif"))
        assertTrue(hasFeedComposerContent("", hasAudio = true))
    }

    @Test
    fun `isSameCampusIdentity matches any student alias case-insensitively`() {
        val selfAliases = setOf("stu-1024", "lincoln@campus.edu", "7c9e6679-7425-40de-944b-e07fc1f90ae7")
        assertTrue(isSameCampusIdentity("STU-1024", selfAliases))
        assertTrue(isSameCampusIdentity("  Lincoln@Campus.Edu ", selfAliases))
        assertTrue(isSameCampusIdentity("7C9E6679-7425-40DE-944B-E07FC1F90AE7", selfAliases))
        assertFalse(isSameCampusIdentity("stu-9999", selfAliases))
        assertFalse(isSameCampusIdentity("", selfAliases))
        assertFalse(isSameCampusIdentity("stu-1024", emptySet()))
    }

    @Test
    fun `resolveFeedCreatorViewRole separates OWNER, FOLLOWER, and NON_FOLLOWER`() {
        val selfAliases = setOf("stu-1024", "lincoln@campus.edu", "auth-uuid-1")

        // OWNER always wins even if stale isFollowedByMe = true
        assertEquals(
            FeedCreatorViewRole.OWNER,
            resolveFeedCreatorViewRole(
                targetUserId = "LINCOLN@CAMPUS.EDU",
                selfIdentityIds = selfAliases,
                isFollowedByMe = true
            )
        )
        assertEquals(
            FeedCreatorViewRole.FOLLOWER,
            resolveFeedCreatorViewRole(
                targetUserId = "stu-2048",
                selfIdentityIds = selfAliases,
                isFollowedByMe = true
            )
        )
        assertEquals(
            FeedCreatorViewRole.NON_FOLLOWER,
            resolveFeedCreatorViewRole(
                targetUserId = "stu-2048",
                selfIdentityIds = selfAliases,
                isFollowedByMe = false
            )
        )
    }
}
