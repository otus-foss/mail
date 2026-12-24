package com.otusfoss.mail.feature.read.presentation.components

import com.otusfoss.mail.core.codes.domain.SignInCode
import com.otusfoss.mail.core.tracking.domain.DeliveryStage
import com.otusfoss.mail.core.tracking.domain.Shipment
import com.otusfoss.mail.feature.read.domain.FailedDelivery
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

    private fun parcel(opened: Boolean) = PageFact.Parcel(delivered, updates = emptyList(), opened)

    @Test
    fun theFirstIsTheItemAndTheRestAreWords() {
        val arranged = listOf(failed, noReply).arranged()
        assertEquals(failed, arranged.item)
        assertEquals(listOf<PageFact>(noReply), arranged.rest)
    }

    @Test
    fun aSettledFactGivesTheCardToTheNext() {
        val arranged = listOf(settled, parcel(opened = false), noReply).arranged()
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
        val opened = parcel(opened = true)
        val arranged = listOf(failed, opened).arranged()
        assertEquals(opened, arranged.item)
        assertEquals(listOf<PageFact>(failed), arranged.rest)
    }
}
