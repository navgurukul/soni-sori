package org.merakilearn.neugo

import org.junit.Assert.assertEquals
import org.junit.Test

class DeleteAccountTest {

    @Test
    fun `done only when the website says so`() {
        assertEquals(DeleteResult.DONE, DeleteResult.of(200, null))
        // Deleted before, for example when the answer was lost on the way.
        assertEquals(DeleteResult.DONE, DeleteResult.of(404, "NO_RECORD"))
    }

    @Test
    fun `a website without this endpoint has deleted nothing`() {
        assertEquals(DeleteResult.FAILED, DeleteResult.of(404, null))
        assertEquals(DeleteResult.FAILED, DeleteResult.of(404, "NOT_FOUND"))
    }

    @Test
    fun `other answers never count as done`() {
        assertEquals(DeleteResult.SIGN_IN_AGAIN, DeleteResult.of(401, "INVALID_TOKEN"))
        assertEquals(DeleteResult.ASK_NEUGO, DeleteResult.of(403, "FORBIDDEN_ROLE"))
        listOf(204, 302, 429, 500, 503).forEach { assertEquals(DeleteResult.FAILED, DeleteResult.of(it, null)) }
    }
}
