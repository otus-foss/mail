package com.otusfoss.mail.core.tracking.domain

enum class DeliveryStage { Announced, InTransit, OutForDelivery, Delivered }

internal fun List<Parcel>.reportedStage(subject: String): DeliveryStage? {
    val evidence = mapNotNull { it.status } + mapNotNull { it.nearby } + subject
    return evidence
        .distinct()
        .mapNotNull(::deliveryStage)
        .distinct()
        .singleOrNull()
}

/** A forecast, failed attempt or list of several milestones does not say where the package is. */
internal fun deliveryStage(text: String): DeliveryStage? {
    if (UNCERTAIN.containsMatchIn(text)) return null
    return STAGES.filterValues { it.containsMatchIn(text) }.keys.singleOrNull()
}

private val UNCERTAIN =
    Regex(
        """\b(?:not|never|failed|attempted|unable|couldn't|nicht|keine|verzögert|erfolglos|ne pas|non)\b|""" +
            """will be delivered|to be delivered|once delivered|when delivered|if delivered|""" +
            """\b(?:no se ha|niet|nie|no ha sido|intento de entrega|mislukt|nieudana|inte|nebyla|ei)\b|""" +
            """未签收|未送达|派送失败|未簽收|未送達|派送失敗""",
        RegexOption.IGNORE_CASE,
    )

private val STAGES =
    mapOf(
        DeliveryStage.Announced to
            Regex(
                """label (?:has been )?created|shipping information received|""" +
                    """elektronisch angekündigt|""" +
                    """versand vorbereitet|envoi annoncé|spedizione annunciata|""" +
                    """zending is aangemeld|etiqueta creada|przesyłka zarejestrowana|已揽单|待揽收""",
                RegexOption.IGNORE_CASE,
            ),
        DeliveryStage.InTransit to
            Regex(
                """(?<![\p{L}\d])(?:in transit|on (?:its|the) way|has (?:been )?(?:shipped|dispatched)|""" +
                    """order shipped|versandbestätigung|shipping confirmation|""" +
                    """unterwegs|wurde versandt|wurde verschickt|""" +
                    """wurde versendet|en cours d'acheminement|en transit|""" +
                    """en route|in transito|è stato spedito|orderintransit|""" +
                    """(?:pakket|zending) is onderweg|en tránsito|ha sido enviado|przesyłka w drodze|""" +
                    """zásilka je na cestě|paketet är på väg|lähetys on matkalla)(?![\p{L}\d])|""" +
                    """已发货|运输中|已揽收|已出貨|運輸中""",
                RegexOption.IGNORE_CASE,
            ),
        DeliveryStage.OutForDelivery to
            Regex(
                """out for delivery|in (?:der )?zustellung|en cours de livraison|""" +
                    """in consegna|bezorger is onderweg|en reparto|wydan[ao] do doręczenia|""" +
                    """lähetys on jakelussa|派送中|正在派送|配達中""",
                RegexOption.IGNORE_CASE,
            ),
        DeliveryStage.Delivered to
            Regex(
                """^(?:delivered|zugestellt|livré|consegnato|orderdelivered)[.! ]*$|""" +
                    """(?<![\p{L}\d])(?:has been delivered|was delivered|successfully delivered|""" +
                    """wurde (?:erfolgreich )?zugestellt|""" +
                    """erfolgreich zugestellt|ist zugestellt|""" +
                    """a été livré|è stato consegnato|is bezorgd|ha sido entregado|""" +
                    """przesyłka (?:została )?doręczona|zásilka byla doručena|""" +
                    """paketet har levererats|lähetys on toimitettu)(?![\p{L}\d])|""" +
                    """已签收|已送达|已簽收|已送達|配達完了""",
                RegexOption.IGNORE_CASE,
            ),
    )
