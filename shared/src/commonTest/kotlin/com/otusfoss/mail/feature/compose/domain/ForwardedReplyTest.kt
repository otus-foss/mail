package com.otusfoss.mail.feature.compose.domain

import com.otusfoss.core.jmap.JmapJson
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.data.toMessage
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.domain.original
import com.otusfoss.mail.core.messages.domain.replyAction
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlin.test.Test
import kotlin.test.assertEquals

/** Replies to mail that reached the user by another address than the ones their identities list. */
class ForwardedReplyTest {
    private val signIn = "ruby@example.org"
    private val mailbox = "accounts@example.org"
    private val alias = "shop@alias.example"
    private val reverseAlias = "no-reply_at_shop_example_com_abc@simplelogin.co"
    private val otherReverseAlias = "support_at_shop_example_com_def@simplelogin.co"

    @Test
    fun aSimpleLoginForwardIsAnsweredAtTheReverseAliasAlone() {
        val mail = forward()
        assertEquals(MailAction.Reply, mail.replyAction())
        assertEquals(listOf(reverseAlias), mail.replyTo(all = true))
    }

    @Test
    fun aReplyComesFromTheMailboxSimpleLoginForwardsTo() {
        assertEquals(mailbox, forward().sendsFrom())
    }

    @Test
    fun anIdentityForTheAliasDoesNotSendBecauseSimpleLoginWouldRefuseIt() {
        assertEquals(mailbox, forward().sendsFrom(signIn, alias, mailbox))
    }

    @Test
    fun replyToKeepsItsReverseAlias() {
        val mail = forward { addresses("replyTo", otherReverseAlias) }
        assertEquals(listOf(otherReverseAlias), mail.replyTo(all = true))
    }

    @Test
    fun replyAllKeepsTheOtherRecipientsOfAForward() {
        val mail = forward { addresses("to", alias, otherReverseAlias) }
        assertEquals(listOf(reverseAlias, otherReverseAlias), mail.replyTo(all = true))
    }

    @Test
    fun anAliasOnMailTheServerDidNotCheckStaysARecipient() {
        val mail = forward(checkedBy = "mx.elsewhere.example")
        assertEquals(listOf(reverseAlias, alias), mail.replyTo(all = true))
    }

    @Test
    fun aSenderCannotDropSomeoneOnAnotherDomainWithTheForwardHeaders() {
        val mail = forward(from = "mallory@evil.example")
        assertEquals(listOf("mallory@evil.example", alias), mail.replyTo(all = true))
    }

    @Test
    fun aReverseAliasThatSpellsTheAliasAheadOfTheSenderNeedsNoHeader() {
        val reverse = "shop+ann=example.com@alias.example"
        val other = "shop+bo=example.com@alias.example"
        val mail =
            email(reverse, alias) {
                addresses("to", alias, other)
                delivery("header:Delivered-To:asAddresses:all", mailbox)
            }
        assertEquals(listOf(reverse, other), mail.replyTo(all = true))
        assertEquals(mailbox, mail.sendsFrom(signIn, alias, mailbox))
    }

    @Test
    fun aReverseAliasThatSpellsTheAliasAfterTheSenderNeedsNoHeader() {
        val reverse = "ann_at_example.com_shop@alias.example"
        assertEquals(listOf(reverse), email(reverse, alias) {}.replyTo(all = true))
    }

    @Test
    fun aReverseAliasInReplyToSpellsTheAliasToo() {
        val reverse = "shop+ann=example.com@alias.example"
        val mail = email(alias, alias) { addresses("replyTo", reverse) }
        assertEquals(listOf(reverse), mail.replyTo(all = true))
    }

    @Test
    fun aSenderCannotSpellAnAliasOnAnotherDomain() {
        val from = "shop+ann=example.com@evil.example"
        assertEquals(listOf(from, alias), email(from, alias) {}.replyTo(all = true))
    }

    @Test
    fun aSpelledAliasOnMailTheServerDidNotCheckStaysARecipient() {
        val from = "shop+ann=example.com@alias.example"
        val mail = email(from, alias, checkedBy = "mx.elsewhere.example") {}
        assertEquals(listOf(from, alias), mail.replyTo(all = true))
    }

    @Test
    fun aPlusTagThatSpellsNobodyLeavesTheAddressAlone() {
        val from = "shop+news@alias.example"
        assertEquals(listOf(from, alias), email(from, alias) {}.replyTo(all = true))
    }

    @Test
    fun aListNamedByXOriginalToStaysOnReplyAll() {
        val list = "team@example.org"
        val mail =
            email("friend@example.com", list) {
                delivery("header:Delivered-To:asAddresses:all", mailbox)
                delivery("header:X-Original-To:asAddresses:all", list)
            }
        assertEquals(listOf("friend@example.com", list), mail.replyTo(all = true))
    }

    @Test
    fun mailForwardedByAnotherServiceIsAnsweredFromTheMailboxItReached() {
        val mail =
            email("friend@example.com", "ruby@oldprovider.example") {
                delivery("header:Delivered-To:asAddresses:all", mailbox)
            }
        assertEquals(mailbox, mail.sendsFrom())
    }

    @Test
    fun anAddressInToWinsOverTheDeliveryHeaders() {
        val mail = email("friend@example.com", signIn) { delivery("header:Delivered-To:asAddresses:all", mailbox) }
        assertEquals(signIn, mail.sendsFrom())
    }

    private fun forward(
        from: String = reverseAlias,
        checkedBy: String = "mail.example.org",
        extra: JsonObjectBuilder.() -> Unit = {},
    ) = email(from, alias, checkedBy) {
        put("header:X-SimpleLogin-Type:asText", "Forward")
        put("header:X-SimpleLogin-Envelope-To:asText", alias)
        delivery("header:Delivered-To:asAddresses:all", mailbox)
        extra()
    }

    private fun email(
        from: String,
        to: String,
        checkedBy: String = "mail.example.org",
        extra: JsonObjectBuilder.() -> Unit,
    ) = JmapJson
        .decodeFromJsonElement(
            EmailObject.serializer(),
            buildJsonObject {
                put("id", "m1")
                put("receivedAt", "2026-12-27T22:26:08Z")
                addresses("from", from)
                addresses("to", to)
                putJsonArray("header:Authentication-Results:asRaw:all") {
                    add(" $checkedBy; dmarc=pass header.from=${from.substringAfter('@')}")
                }
                extra()
            },
        ).toMessage(MailLocation("Inbox", "Ruby", "a1", signIn), TimeZone.UTC, "example.org")

    private fun JsonObjectBuilder.addresses(
        property: String,
        vararg values: String,
    ) = putJsonArray(property) { values.forEach { addJsonObject { put("email", it) } } }

    private fun JsonObjectBuilder.delivery(
        property: String,
        address: String,
    ) = putJsonArray(property) { addJsonArray { addJsonObject { put("email", address) } } }

    private fun MailMessage.replyAction() = replyAction(OwnAddresses(mapOf("a1" to listOf(signIn, mailbox))))

    private fun MailMessage.replyTo(all: Boolean) =
        ComposeRequest
            .Reply(original(), all)
            .startDraft("a1", listOf(signIn, mailbox))
            .to
            .map { it.address }

    private fun MailMessage.sendsFrom(vararg identities: String = arrayOf(signIn, mailbox)) =
        ComposeRequest
            .Reply(original(), all = false)
            .preferredIdentity(identities.map { MailSender(it, it, "a1") })
            ?.address
}
