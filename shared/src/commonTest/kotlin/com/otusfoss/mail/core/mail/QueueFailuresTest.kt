package com.otusfoss.mail.core.mail

import com.otusfoss.core.jmap.JmapException
import kotlin.test.Test
import kotlin.test.assertEquals

class QueueFailuresTest {
    private fun failure(type: String) = JmapException.MethodError(type, description = null).queueFailure()

    @Test
    fun anUnknownMethodErrorIsUnclearLikeServerFail() {
        listOf("serverFail", "serverPartialFail", "somethingNew").forEach { type ->
            assertEquals(QueueFailure.Unclear, failure(type), type)
        }
    }

    @Test
    fun aKnownMethodErrorSaysWhatToDo() {
        assertEquals(QueueFailure.RetryLater, failure("serverUnavailable"))
        assertEquals(QueueFailure.WaitForUser, failure("accountReadOnly"))
        assertEquals(QueueFailure.Refused, failure("invalidArguments"))
    }
}
