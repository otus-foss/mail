package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.feature.read.domain.FailedDelivery
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

class JmapDeliveriesTest {
    private fun submission(json: String) = Json.parseToJsonElement(json).jsonObject

    @Test
    fun failuresListOnlyRecipientsTheServerCouldNotDeliverTo() {
        val sent =
            submission(
                """
                {"id": "s1", "deliveryStatus": {
                  "anna.berg@otus.test": {"smtpReply": "550 5.1.1 Mailbox does not exist", "delivered": "no"},
                  "ben@otus.test": {"smtpReply": "250 2.0.0 OK", "delivered": "yes"},
                  "cara@otus.test": {"smtpReply": "", "delivered": "queued"}
                }}
                """,
            )
        assertEquals(
            listOf(FailedDelivery("anna.berg@otus.test", "550 5.1.1 Mailbox does not exist")),
            failures(sent),
        )
    }

    @Test
    fun failuresKeepNoBlankReply() =
        assertEquals(
            listOf(FailedDelivery("anna@otus.test", null)),
            failures(submission("""{"deliveryStatus": {"anna@otus.test": {"smtpReply": " ", "delivered": "no"}}}""")),
        )

    @Test
    fun noDeliveryStatusMeansNoFailures() {
        assertEquals(emptyList(), failures(submission("""{"id": "s1"}""")))
        assertEquals(emptyList(), failures(submission("""{"id": "s1", "deliveryStatus": null}""")))
    }
}
