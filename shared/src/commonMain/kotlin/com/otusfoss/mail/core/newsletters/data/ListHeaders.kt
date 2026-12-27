package com.otusfoss.mail.core.newsletters.data

import com.otusfoss.core.avatar.isPublicHttpsUrl
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.domain.Unsubscribe
import com.otusfoss.mail.core.messages.domain.displayLine

/**
 * The unsubscribe routes from `List-Unsubscribe`. A `List-Unsubscribe-Post` field with the RFC 8058
 * pair marks a public HTTPS address as one-click; any other address only opens. Nothing here checks
 * the DKIM signature section 4 asks senders for: [OneClickPost] sends only on the user's tap, only
 * the fixed pair, and only to a public address.
 */
internal fun EmailObject.unsubscribe(): Unsubscribe? {
    val urls = listUnsubscribe.orEmpty().map { it.trim() }
    val https = urls.firstOrNull { it.startsWith("https://", ignoreCase = true) }
    val takesOneClick = listUnsubscribePost?.trim().equals(ONE_CLICK, ignoreCase = true)
    val found =
        Unsubscribe(
            web = https ?: urls.firstOrNull { it.startsWith("http://", ignoreCase = true) },
            mail = urls.firstOrNull { it.startsWith("mailto:", ignoreCase = true) },
            deliveredTo = deliveredAddresses,
            listId = listIdentifier(listId),
            oneClick = https != null && takesOneClick && isPublicHttpsUrl(https),
        )
    return found.takeIf { it.web != null || it.mail != null }
}

/** The list's name from a `List-Id` such as `"Weekly digest" <weekly.example.org>`; null when it has none. */
internal fun listName(listId: String?): String? =
    listId
        ?.substringBeforeLast('<')
        ?.trim()
        ?.trim('"')
        ?.displayLine()
        ?.ifBlank { null }

/** The id in a `List-Id`'s last angle brackets (RFC 2919), since a quoted name may hold some too. */
internal fun listIdentifier(listId: String?): String? =
    listId
        ?.substringAfterLast('<', missingDelimiterValue = "")
        ?.substringBefore('>')
        ?.trim()
        ?.ifBlank { null }
