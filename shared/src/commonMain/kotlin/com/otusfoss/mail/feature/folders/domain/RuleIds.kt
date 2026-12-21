package com.otusfoss.mail.feature.folders.domain

import kotlin.random.Random

/** A fresh rule id, unique enough that two devices never pick the same one. */
fun newRuleId(): String = "rule-" + Random.nextLong().toULong().toString(ID_RADIX)

/** Order keys are numbers written with [ORDER_DIGITS] digits, so they sort as text. */
fun orderKey(number: Long): String = number.toString().padStart(ORDER_DIGITS, '0')

fun List<MailRule>.nextOrder(): Long = (mapNotNull { it.order.toLongOrNull() }.maxOrNull() ?: -1) + 1

private const val ORDER_DIGITS = 6
private const val ID_RADIX = 36
