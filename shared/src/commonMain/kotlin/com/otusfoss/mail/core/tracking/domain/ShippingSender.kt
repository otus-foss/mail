package com.otusfoss.mail.core.tracking.domain

import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.isVerified

internal val MailSender.knownShipper: Boolean
    get() {
        val domain = brandDomain?.lowercase() ?: return false
        return isVerified && (sendingCarrier(domain) != null || domain.isShop())
    }

// Marketplace aliases carry messages written by other buyers and sellers.
internal fun String.isShop(): Boolean = belongsTo(SHOPS) && !belongsTo(MARKETPLACE_RELAYS)

// Amazon also ships with other carriers. Only use its store domain to disambiguate its own formats.
internal fun String.amazonShipping(number: String): Carrier? =
    Carrier.Amazon.takeIf { AMAZON_SHIPPING.matches(number) && belongsTo(AMAZON) }

private fun String.belongsTo(shops: Set<String>): Boolean = shops.any { this == it || endsWith(".$it") }

// Shared newsletter, payment and storefront hosts can send mail for unrelated merchants.
private val AMAZON =
    setOf(
        "amazon.de",
        "amazon.com",
        "amazon.co.uk",
        "amazon.fr",
        "amazon.it",
        "amazon.nl",
        "amazon.es",
        "amazon.pl",
        "amazon.com.be",
        "amazon.ca",
    )

private val EBAY = setOf("ebay.com", "ebay.de")
private val MARKETPLACE_RELAYS = (AMAZON.map { "marketplace.$it" } + EBAY.map { "members.$it" }).toSet()

private val SHOPS =
    AMAZON +
        EBAY +
        setOf(
            "galaxus.ch",
            "galaxus.de",
            "digitec.ch",
            "brack.ch",
            "manor.ch",
            "orellfuessli.ch",
            "mediamarkt.ch",
            "mediamarkt.de",
            "interdiscount.ch",
            "coop.ch",
            "migros.ch",
            "ikea.com",
            "hm.com",
            "zara.com",
            "apple.com",
            "zalando.ch",
            "zalando.de",
            "otto.de",
            "etsy.com",
            "aliexpress.com",
            "alibaba.com",
            "temu.com",
            "shein.com",
            "banggood.com",
            "geekbuying.com",
        )
