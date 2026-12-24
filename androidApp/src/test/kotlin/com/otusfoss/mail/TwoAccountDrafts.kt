package com.otusfoss.mail

import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftException
import com.otusfoss.mail.core.messages.domain.DraftFailure
import com.otusfoss.mail.core.messages.domain.DraftRepository
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.SendIdentity
import com.otusfoss.mail.feature.compose.presentation.ComposeAccount
import com.otusfoss.mail.feature.compose.presentation.ComposeOrigin

/** A page that writes from Company A's main address, with Rubylabs to switch to, as [TwoAccountDrafts] holds them. */
internal val TwoAccountOrigin =
    ComposeOrigin(
        "a1",
        listOf(ComposeAccount("a1", "Company A"), ComposeAccount("a2", "Rubylabs")),
        listOf("this@companya.example"),
        recentFrom = listOf("this@companya.example"),
    )

/**
 * A Drafts folder in memory with two identities in Company A (`a1`), plus [moreCompanyAddresses],
 * and one in Rubylabs (`a2`).
 */
internal class TwoAccountDrafts(
    private val moreCompanyAddresses: List<String> = emptyList(),
) : DraftRepository {
    val saved = mutableListOf<Draft>()

    /** Why the next saves fail; null lets them through. */
    var failure: DraftFailure? = null

    override suspend fun identities(accountId: String) =
        when (accountId) {
            "a1" -> companyIdentities()
            else -> listOf(identity("Alex Rivera", "otus@rubylabs.design", "a2"))
        }

    private fun companyIdentities() =
        listOf(
            identity("Alex Rivera", "this@companya.example", "a1"),
            identity("Company A Sales", "sales@companya.example", "a1"),
        ) + moreCompanyAddresses.map { identity("Alex Rivera", it, "a1") }

    override suspend fun save(draft: Draft): Result<String> {
        failure?.let { return Result.failure(DraftException(it)) }
        saved += draft
        return Result.success("d${saved.size}")
    }

    override suspend fun discard(
        accountId: String,
        emailId: String,
    ) = Result.success(Unit)

    private fun identity(
        name: String,
        address: String,
        account: String,
    ) = SendIdentity(address, MailSender(name, address, account))
}
