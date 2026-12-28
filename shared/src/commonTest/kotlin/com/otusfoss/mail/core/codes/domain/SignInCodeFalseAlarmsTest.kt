package com.otusfoss.mail.core.codes.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class SignInCodeFalseAlarmsTest {
    @Test
    fun mailThatNamesNoCodeHasNone() {
        assertEquals(null, codeIn("Lunch?", "Meet at 1230 by the door, room 4821."))
    }

    @Test
    fun aLineOfThousandsOfDashedGroupsIsReadWithoutOverflowingAndHoldsNoCode() {
        assertEquals(null, codeIn("Your code", "Your code is " + "1a-".repeat(6_600) + "1a"))
        assertEquals(null, codeIn("1a-".repeat(6_600) + "1a", "Your code"))
        // What is left of a run cut off after sixteen groups is no token of its own.
        assertEquals(null, codeIn("Your code", "Your code is " + "x-".repeat(20) + "482913"))
        assertEquals("482913", codeIn("Your code", "Your code is 482913, ref " + "x-".repeat(20) + "y"))
    }

    @Test
    fun otherNumbersBesideTheWordCodeAreNoCodes() {
        assertEquals(null, codeIn("Your order", "Use promo code SAVE2026 for 20% off."))
        assertEquals(null, codeIn("Delivery", "Postcode 1012AB, zip code 94107."))
        assertEquals(null, codeIn("Scan", "Scan the QR code 48291374 at the gate."))
        assertEquals(null, codeIn("Adresse", "Code postal : 75001"))
        assertEquals(null, codeIn("Pedido", "Código postal 28013"))
        assertEquals(null, codeIn("Gutschein", "Dein Gutscheincode: AB12CD34"))
    }

    @Test
    fun aCardASortCodeAndACustomerCodeAreNoCodes() {
        assertEquals(null, codeIn("Present", "Your gift card code is 48291374."))
        assertEquals(null, codeIn("Payment", "Your sort code is 200415."))
        assertEquals(null, codeIn("Konto", "Ihr Kundencode: 482913"))
        assertEquals(null, codeIn("Konto", "Ihr Kunden-Code: 482913"))
    }

    @Test
    fun aNumberUnderAnotherKindOfNumberIsNoCodeWhateverFollowsIt() {
        assertEquals(null, codeIn("Receipt", "Order number\n482913\nYour verification code follows by text."))
    }

    @Test
    fun aCountedOrLocalReplyOrForwardHasNoCode() {
        listOf("Re[2]: ", "I: ", "R: ", "Re(3): ").forEach { prefix ->
            assertEquals(null, codeIn("${prefix}Your code is 482913", "Thanks."), prefix)
        }
    }

    @Test
    fun aWordInsideAPromotionCodeNamesNothing() {
        assertEquals(null, codeIn("Sale", "Save 20% with CODE2026!"))
        assertEquals(null, codeIn("Sale", "Use PIN1234 at checkout"))
    }

    @Test
    fun aCodeAndANumberInAnotherSentenceAreApart() {
        assertEquals(null, codeIn("Support", "Need a code? 4829 is our extension."))
        assertEquals(null, codeIn("Code", "Your code costs $482 913"))
    }

    @Test
    fun aNumberAnotherWordNamesIsNoCode() {
        assertEquals(null, codeIn("Your sign-in code", "Your code is in the app. Order number 482913."))
        assertEquals(null, codeIn("Your code", "Code: card ending 4829"))
        assertEquals(null, codeIn("Bestellung", "Ihr Code für die Bestellnummer 482913"))
    }

    @Test
    fun capitalsBesideTheWordCodeAreAPromotion() {
        assertEquals(null, codeIn("Sale", "Use code SUMMER for 20% off your next order."))
        assertEquals(null, codeIn("Sale", "Your code is SUMMERSALE"))
    }

    @Test
    fun aBookingReferenceIsNoCode() {
        assertEquals(null, codeIn("Your flight", "Confirmation code: ABC123"))
        assertEquals(null, codeIn("Your trip", "Booking code ABC123"))
    }

    @Test
    fun pricesYearsDatesTimesAndPhonesAreNoCodes() {
        assertEquals(null, codeIn("Code", "Your code costs $1234 or 1234.50 €."))
        assertEquals(null, codeIn("Code", "Your code expires in 2026."))
        assertEquals(null, codeIn("Code", "Your code expires on 26-11-2026 at 10:30."))
        assertEquals(null, codeIn("Code", "Your code? Call +1 415 555 0132."))
        assertEquals(null, codeIn("Code", "Your code? Call 0800 123 4567."))
    }

    @Test
    fun linksAndHashesAreNoCodes() {
        assertEquals(null, codeIn("Code", "Your code: https://example.com/verify?token=482913"))
        assertEquals(null, codeIn("Code", "Code color #482913"))
        assertEquals(null, codeIn("Code review", "Code pushed in commit 22eae99"))
    }

    @Test
    fun twoDifferentCodesGiveNone() {
        assertEquals(null, codeIn("Codes", "Your code is 482913.\nYour backup code is 739104."))
    }

    @Test
    fun repliesAndForwardsHaveNoCodeOfTheirOwn() {
        assertEquals(null, codeIn("Re: Your code", "Your code is 482913"))
        assertEquals(null, codeIn("Fwd: Your code", "Your code is 482913"))
        assertEquals(null, codeIn("AW: Ihr Code", "Ihr Code lautet 482913"))
    }

    @Test
    fun mailingListsHaveNoCode() {
        assertEquals(null, codeIn("Weekly", "Your code is 482913", fromList = true))
    }

    @Test
    fun wordsEndingInCodeThatNameNoCodeDoNotCount() {
        assertEquals(null, codeIn("Release", "Decode 482913 with the unicode table."))
    }
}
