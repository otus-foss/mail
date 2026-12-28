package com.otusfoss.mail.feature.read.domain

import com.otusfoss.core.avatar.WebSite
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.SHARED_MAIL_PROVIDERS
import com.otusfoss.mail.core.messages.domain.isVerified

/** An address as [text], and where in it stands the [site], the domain someone had to register. */
data class ShownAddress(
    val text: String,
    val site: IntRange?,
)

/**
 * Where a link goes: the address it [opens], and, only when the link's text names another site, the
 * one the text [claims]. [mixed] when another site stands among other words, which claims nothing
 * for certain, so the address should show before it opens.
 */
data class LinkReport(
    val opens: ShownAddress,
    val claims: ShownAddress? = null,
    val mixed: Boolean = false,
)

/**
 * Compares a link's text with the address it opens, on the device, without opening or looking up
 * either. [site] finds a host's registrable domain on the bundled Public Suffix List.
 */
class LinkCheck(
    private val site: suspend (host: String) -> WebSite?,
) {
    /**
     * Where the link to [url] with the visible [text] goes, in a mail from [sender]. The text
     * claims another site when all of it is a web address on another registrable domain. It may do
     * so when it names the sender's own site and the user's server confirmed the sender, since
     * newsletters count clicks through another domain. A site of [SHARED_MAIL_PROVIDERS] is no
     * sender's own.
     */
    suspend fun report(
        url: String,
        text: String,
        sender: MailSender,
    ): LinkReport {
        val opened = webAddress(url)
        val opens = opened?.shown() ?: ShownAddress(url, site = null)
        val claimed = shownAddress(text, site) ?: return LinkReport(opens, mixed = mixes(text, opened, sender))
        return LinkReport(opens, claimed.shown().takeUnless { isHonest(claimed, opened, sender) })
    }

    /** Whether a word of [text] is the address of a site that the link does not open. */
    private suspend fun mixes(
        text: String,
        opened: WebAddress?,
        sender: MailSender,
    ): Boolean {
        val words = text.split(WORD_GAP).filter { '.' in it }.distinct()
        // More of them than any honest link holds are not read one by one.
        if (words.size > MOST_WORDS) return true
        return words.any { word -> shownAddress(word, site)?.let { !isHonest(it, opened, sender) } == true }
    }

    private suspend fun isHonest(
        claimed: WebAddress,
        opened: WebAddress?,
        sender: MailSender,
    ): Boolean {
        val claimedSite = siteOf(claimed.host)
        return claimedSite == opened?.let { siteOf(it.host) } || isOwnSite(sender, claimedSite)
    }

    private suspend fun isOwnSite(
        sender: MailSender,
        claimed: String,
    ): Boolean =
        sender.isVerified &&
            claimed !in SHARED_MAIL_PROVIDERS &&
            siteOf(sender.address.substringAfterLast('@').lowercase()) == claimed

    /** The registrable domain of [host], or all of it when it has none, such as an IP address. */
    private suspend fun siteOf(host: String): String {
        val name = host.removeSuffix(".")
        return site(name)?.domain ?: name
    }

    private suspend fun WebAddress.shown(): ShownAddress {
        val labels = site(host.removeSuffix("."))?.domain?.split('.')?.size
        return ShownAddress(text, if (labels == null) written else lastLabels(labels))
    }
}

/**
 * Where the last [count] labels of the host stand, without a dot at its end. The host's labels
 * are counted rather than searched, since the text can spell them in another way than [WebAddress.host].
 */
private fun WebAddress.lastLabels(count: Int): IntRange {
    val name = text.substring(written).trimEnd(::isDot)
    val dots = name.indices.filter { isDot(name[it]) }
    val start = dots.getOrNull(dots.size - count)?.plus(1) ?: 0
    return written.first + start..<written.first + name.length
}

private val WORD_GAP = Regex("""[\s\p{Z}]+""")
private const val MOST_WORDS = 32
