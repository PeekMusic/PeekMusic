package com.metrolist.shared.peek

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PeekCommentsTest {
    @Test
    fun readsCommentsAndRepliesInTheOrderOfTheList() {
        val section = assertNotNull(PeekComments.parseSection("video", fixture("comments-section")))
        assertEquals("top-token", section.topToken)
        assertEquals("newest-token", section.newestToken)
        assertNotNull(section.count)

        val page = PeekComments.parsePage(fixture("comments-page"))
        assertEquals(listOf("Comment 1", "Comment 2"), page.comments.map { it.text })
        assertEquals(listOf("@viewer1", "@viewer2"), page.comments.map { it.author })
        assertEquals(listOf<String?>("112K", "78K"), page.comments.map { it.likes })
        assertEquals("replies-token-1", page.comments.first().repliesToken)
        assertEquals("next-token", page.nextToken)

        val replies = PeekComments.parsePage(fixture("comments-replies"))
        assertEquals(listOf("Comment 3"), replies.comments.map { it.text })
        assertNull(replies.comments.single().repliesToken)
        assertEquals("more-replies-token", replies.nextToken)
    }

    private fun fixture(name: String): JsonObject =
        checkNotNull(javaClass.getResourceAsStream("/youtube/$name.json"))
            .bufferedReader()
            .use { Json.parseToJsonElement(it.readText()).jsonObject }
}
