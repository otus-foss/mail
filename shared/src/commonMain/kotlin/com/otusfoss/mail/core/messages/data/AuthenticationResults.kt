package com.otusfoss.mail.core.messages.data

/**
 * The domain of [fromAddress] when the topmost `Authentication-Results` field in [fields] (RFC 8601)
 * says the message passed DMARC for it, else null. The receiving server adds the topmost field, and
 * a sender can add fields further down, so only that one counts, and only when its server id is
 * [serverSite] or a host under it. [serverSite] is the registrable domain of the user's JMAP server,
 * or its whole host when it has none, such as an IP address. This trusts the server to add its own
 * field to all mail it delivers, or to record the sign-in ([submittedBySignIn]): where it does
 * neither, a sender who names a host of the user's domain is believed. A DMARC result other than a
 * pass, or a pass for another From domain, counts as none. Each field is the Raw form (RFC 8621
 * section 4.1.2.1), as the server wrote it, since the Text form decodes encoded words and could
 * turn sender text into a `"` or `;`. A field that ends inside a quoted string or comment counts as
 * none, since its parts cannot be told apart.
 */
internal fun dmarcPassDomain(
    fields: List<String>?,
    fromAddress: String,
    serverSite: String,
): String? {
    val domain = fromDomain(fromAddress)
    val dmarc = ownDmarcResults(fields, serverSite)
    val passed = dmarc.isNotEmpty() && dmarc.all { it.says("pass", domain) }
    return domain.takeIf { it.isNotEmpty() && passed }
}

/**
 * Whether the same field as for [dmarcPassDomain] says the message failed DMARC for the domain of
 * [fromAddress], so somebody else may have written it. No result, `none`, `temperror` and
 * `permerror` are not a fail.
 */
internal fun dmarcFails(
    fields: List<String>?,
    fromAddress: String,
    serverSite: String,
): Boolean {
    val domain = fromDomain(fromAddress)
    return domain.isNotEmpty() && ownDmarcResults(fields, serverSite).any { it.says("fail", domain) }
}

private fun fromDomain(address: String): String = address.substringAfterLast('@', "").trim().lowercase()

/** The words of each `dmarc=` result in the topmost field, when the user's own server wrote it. */
private fun ownDmarcResults(
    fields: List<String>?,
    serverSite: String,
): List<List<String>> {
    val parts = fields?.firstOrNull()?.let(::fieldParts).orEmpty()
    val serverId =
        parts
            .firstOrNull()
            ?.let(::words)
            ?.firstOrNull()
            .orEmpty()
    if (!isOwnServer(serverId, serverSite)) return emptyList()
    return parts.drop(1).map(::words).filter { it.first().startsWith("dmarc=", ignoreCase = true) }
}

private fun List<String>.says(
    result: String,
    domain: String,
): Boolean =
    first().equals("dmarc=$result", ignoreCase = true) &&
        drop(1).any { it.equals("header.from=$domain", ignoreCase = true) }

/** Whether [serverId] is [serverSite] or a host under it, such as `mx` beside `mail`. */
internal fun isOwnServer(
    serverId: String,
    serverSite: String,
): Boolean {
    val id = serverId.lowercase().trimEnd('.')
    val site = serverSite.lowercase()
    return site.isNotEmpty() && (id == site || id.endsWith(".$site"))
}

/**
 * The `;`-separated parts of one unfolded field, the server id first, or null when it ends inside a
 * quoted string or comment. Comments are left out, and a `;` inside a comment or quoted string does
 * not split, since both can hold text the sender chose, such as the envelope address.
 */
private fun fieldParts(field: String): List<String>? =
    withoutComments(field.replace(FOLD, ""))?.let { split(it, setOf(';')) }

/** A line break that folds a field onto the next line (RFC 5322 section 2.2.3). */
private val FOLD = Regex("\r?\n(?=[ \t])")

/** The whitespace-separated words of a part, each quoted string kept inside its word. */
private fun words(part: String): List<String> = split(part, setOf(' ', '\t', '\r', '\n'))

/**
 * [text] without its comments (RFC 5322 section 3.2.2), which may nest; quoted strings stay whole.
 * Null when [text] ends inside a comment or quoted string.
 */
private fun withoutComments(text: String): String? =
    CommentScan().let { scan -> text.filter(scan::isOutside).takeIf { scan.isClosed } }

/** Reads a field one character at a time, in order, and knows whether it stands inside a comment or quoted string. */
private class CommentScan {
    private var depth = 0
    private var quoted = false
    private var escaped = false

    /** Whether every comment and quoted string read so far has ended. */
    val isClosed: Boolean get() = depth == 0 && !quoted

    /** Reads [char] and tells whether it is outside every comment, so the field keeps it. */
    fun isOutside(char: Char): Boolean {
        val wasOutside = depth == 0
        when {
            escaped -> escaped = false
            char == '\\' && (quoted || depth > 0) -> escaped = true
            depth == 0 && char == '"' -> quoted = !quoted
            quoted -> Unit
            char == '(' -> depth++
            char == ')' && depth > 0 -> depth--
        }
        return wasOutside && depth == 0
    }
}

/** [text] split at [separators] outside quoted strings, each piece trimmed, empty ones left out. */
private fun split(
    text: String,
    separators: Set<Char>,
): List<String> {
    val pieces = mutableListOf<String>()
    val current = StringBuilder()
    var quoted = false
    var escaped = false
    for (char in text) {
        when {
            escaped -> {
                escaped = false
            }

            char == '\\' && quoted -> {
                escaped = true
            }

            char == '"' -> {
                quoted = !quoted
            }

            !quoted && char in separators -> {
                pieces += current.toString()
                current.clear()
                continue
            }
        }
        current.append(char)
    }
    pieces += current.toString()
    return pieces.map { it.trim() }.filter { it.isNotEmpty() }
}
