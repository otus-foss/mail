package com.otusfoss.mail.feature.read.presentation.components

import com.otusfoss.mail.core.codes.domain.SignInCode
import com.otusfoss.mail.core.tracking.domain.DeliveryStage
import com.otusfoss.mail.core.tracking.domain.Shipment
import com.otusfoss.mail.feature.read.domain.FailedDelivery
import com.otusfoss.mail.feature.read.presentation.OpenPart
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

/** Which of a mail's facts is its item, and which are only words. */
class ArrangedFactsTest {
    private val failed = PageFact.NotDelivered(listOf(FailedDelivery("anna@example.org", reply = null)))
    private val noReply = PageFact.NoReply(Instant.fromEpochSeconds(0))
    private val settled = PageFact.Code(SignInCode("482913"), end = null, expired = false, settled = true)
    private val delivered =
        Shipment(
            carrier = "Planzer",
            number = "12345.0012345678",
            url = "https://parcel.example.org",
            stage = DeliveryStage.Delivered,
            expectedArrival = null,
            groupingDomain = null,
        )

    private val parcelPart = OpenPart("a", OpenPart.Kind.Parcel)
    private val parcel = PageFact.Parcel(delivered, updates = emptyList(), parcelPart)

    @Test
    fun theFirstIsTheItemAndTheRestAreWords() {
        val arranged = listOf(failed, noReply).arranged()
        assertEquals(failed, arranged.item)
        assertEquals(listOf<PageFact>(noReply), arranged.rest)
    }

    @Test
    fun aSettledFactGivesTheCardToTheNext() {
        val arranged = listOf(settled, parcel, noReply).arranged()
        assertEquals(noReply, arranged.item)
        assertEquals(2, arranged.rest.size)
    }

    @Test
    fun withOnlySettledFactsThereIsNoItem() {
        val arranged = listOf(settled).arranged()
        assertNull(arranged.item)
        assertEquals(listOf<PageFact>(settled), arranged.rest)
    }

    @Test
    fun theOneTheUserOpenedIsTheItem() {
        val arranged = listOf(failed, parcel).arranged(parcelPart)
        assertEquals(parcel, arranged.item)
        assertEquals(listOf<PageFact>(failed), arranged.rest)
    }

    @Test
    fun anotherOpenPartLeavesTheOrderAlone() {
        val arranged = listOf(failed, parcel).arranged(OpenPart("a", OpenPart.Kind.Files))
        assertEquals(failed, arranged.item)
    }
}
