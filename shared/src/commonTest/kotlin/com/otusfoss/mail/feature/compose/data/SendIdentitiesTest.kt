package com.otusfoss.mail.feature.compose.data

import com.otusfoss.mail.core.messages.domain.DraftRepository
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.SendIdentity
import com.otusfoss.mail.testing.STALWART_SESSION
import com.otusfoss.mail.testing.SUBMISSION_SESSION
import com.otusfoss.mail.testing.adaConnections
import com.otusfoss.mail.testing.composeMail
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The addresses an account can send from. */
class SendIdentitiesTest {
    private fun drafts(
        session: String = STALWART_SESSION,
        api: (String) -> String,
    ): DraftRepository = composeMail(adaConnections(session) { api(it) }).drafts

    @Test
    fun identitiesComeFromIdentityGetWhenTheAccountCanSubmit() =
        runTest {
            val identities =
                drafts(SUBMISSION_SESSION) { body ->
                    check("Identity/get" in body && "urn:ietf:params:jmap:submission" in body)
                    """{"methodResponses": [["Identity/get", {"state": "i", "list": [
                        {"id": "i1", "name": "Ada Lovelace", "email": "ada@example.org"},
                        {"id": "i2", "name": "", "email": "team@example.org",
                         "bcc": [{"email": "archive@example.org"}]}]}, "c0"]]}"""
                }.identities("ada")
            assertEquals(
                listOf(
                    SendIdentity("i1", MailSender("Ada Lovelace", "ada@example.org", "ada")),
                    SendIdentity(
                        "i2",
                        MailSender("team@example.org", "team@example.org", "ada"),
                        bcc = listOf(MailSender("", "archive@example.org")),
                    ),
                ),
                identities,
            )
        }

    @Test
    fun identitiesAreEmptyWithoutSubmissionOrWhenTheServerFails() =
        runTest {
            assertEquals(emptyList(), drafts { error("No call without submission") }.identities("ada"))
            val failing =
                drafts(SUBMISSION_SESSION) {
                    """{"methodResponses": [["error", {"type": "serverFail"}, "c0"]]}"""
                }
            assertEquals(emptyList(), failing.identities("ada"))
            assertEquals(emptyList(), failing.identities("nobody"))
        }
}
