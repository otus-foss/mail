package com.otusfoss.mail.core.tracking.domain

enum class DeliveryStage { Announced, InTransit, OutForDelivery, Delivered }

internal fun reportedStage(
    status: String?,
    subject: String,
    context: String?,
): DeliveryStage? {
    val stages = listOfNotNull(status, subject, context).mapNotNull(::deliveryStage).distinct()
    return stages.singleOrNull()
}

/** A forecast, failed attempt or list of several milestones does not say where the package is. */
internal fun deliveryStage(text: String): DeliveryStage? {
    if (UNCERTAIN.containsMatchIn(text)) return null
    return STAGES.filterValues { it.containsMatchIn(text) }.keys.singleOrNull()
}

private val UNCERTAIN =
    Regex(
        """(?i)\b(?:not|never|failed|attempted|unable|couldn't|nicht|keine|verzögert|erfolglos|ne pas|non)\b|""" +
            """will be delivered|to be delivered|once delivered|when delivered|if delivered|""" +
            """未签收|未送达|派送失败|预计送达""",
    )

private val STAGES =
    mapOf(
        DeliveryStage.Announced to
            Regex(
                """(?i)label (?:has been )?created|shipping information received|""" +
                    """elektronisch angekündigt|""" +
                    """versand vorbereitet|envoi annoncé|spedizione annunciata|已揽单|待揽收""",
            ),
        DeliveryStage.InTransit to
            Regex(
                """(?i)\b(?:in transit|on (?:its|the) way|has (?:been )?(?:shipped|dispatched)|""" +
                    """order shipped|versandbestätigung|shipping confirmation|""" +
                    """unterwegs|wurde versandt|wurde verschickt|""" +
                    """wurde versendet|en cours d'acheminement|en transit|""" +
                    """en route|in transito|è stato spedito|orderintransit)\b|已发货|运输中|已揽收""",
            ),
        DeliveryStage.OutForDelivery to
            Regex(
                """(?i)out for delivery|in (?:der )?zustellung|en cours de livraison|""" +
                    """in consegna|派送中|正在派送""",
            ),
        DeliveryStage.Delivered to
            Regex(
                """(?i)^(?:delivered|zugestellt|livré|consegnato|orderdelivered)[.! ]*$|""" +
                    """\b(?:has been delivered|was delivered|successfully delivered|""" +
                    """wurde (?:erfolgreich )?zugestellt|""" +
                    """erfolgreich zugestellt|ist zugestellt|""" +
                    """a été livré|è stato consegnato)(?![\p{L}\d])|已签收|已送达""",
            ),
    )
