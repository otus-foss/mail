package com.otusfoss.mail.core.mail

/** The `Email/get` properties that read the delivery headers behind [EmailObject.deliveredAddresses]. */
const val DELIVERED_TO_PROPERTY = "header:Delivered-To:asAddresses:all"
const val ORIGINAL_TO_PROPERTY = "header:X-Original-To:asAddresses:all"
val DELIVERY_PROPERTIES = listOf(DELIVERED_TO_PROPERTY, ORIGINAL_TO_PROPERTY)

/** The headers SimpleLogin writes on mail it forwards: what it did, and the alias the mail came in on. */
const val SIMPLELOGIN_TYPE_PROPERTY = "header:X-SimpleLogin-Type:asText"
const val SIMPLELOGIN_ENVELOPE_TO_PROPERTY = "header:X-SimpleLogin-Envelope-To:asText"
val SIMPLELOGIN_PROPERTIES = listOf(SIMPLELOGIN_TYPE_PROPERTY, SIMPLELOGIN_ENVELOPE_TO_PROPERTY)
