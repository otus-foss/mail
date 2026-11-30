package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.QueryMethod
import com.otusfoss.core.jmap.filterCondition
import com.otusfoss.core.jmap.jmapCallOr
import com.otusfoss.mail.core.mail.EmailSubmissionType
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.mail.mayUse
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.feature.read.domain.Deliveries
import com.otusfoss.mail.feature.read.domain.FailedDelivery
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Reads the `deliveryStatus` of a sent mail's submissions with `EmailSubmission/query` and `/get`
 * (RFC 8621, section 7). A recipient fails when the server reports `delivered` as `no`.
 */
class JmapDeliveries(
    private val connections: JmapConnections,
) : Deliveries {
    override suspend fun failed(message: MailMessage): List<FailedDelivery> =
        jmapCallOr(emptyList()) {
            connections
                .mailAccount(message.location.accountId)
                ?.takeIf { message.emailId.isNotEmpty() && it.mayUse(JmapCapability.SUBMISSION) }
                ?.let { account ->
                    account.connection.request {
                        val found =
                            call(
                                QueryMethod(
                                    EmailSubmissionType,
                                    account.id,
                                    filterCondition("emailIds", JsonArray(listOf(JsonPrimitive(message.emailId)))),
                                ),
                            )
                        call(
                            GetMethod(
                                EmailSubmissionType,
                                account.id,
                                JmapIds.Result(found.resultOf("/ids")),
                                PROPERTIES,
                            ),
                        )
                    }
                }?.list
                .orEmpty()
                .flatMap(::failures)
                .distinctBy { it.address.lowercase() }
        }

    private companion object {
        val PROPERTIES = listOf("id", "deliveryStatus")
    }
}

/** The recipients of one submission whose `deliveryStatus` says `delivered` is `no`. */
internal fun failures(submission: JsonObject): List<FailedDelivery> =
    (submission["deliveryStatus"] as? JsonObject)
        .orEmpty()
        .mapNotNull { (address, status) ->
            val fields = status as? JsonObject
            val reply = fields?.text("smtpReply")?.trim()?.ifEmpty { null }
            FailedDelivery(address, reply).takeIf { fields?.text("delivered") == "no" }
        }

private fun JsonObject.text(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull
