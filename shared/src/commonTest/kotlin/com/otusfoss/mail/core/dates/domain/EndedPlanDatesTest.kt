package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val RENEWS = "Your subscription renews on 29 January."
private const val RENEWAL = "Renewal 2027-01-29"

/** A plan that was cancelled renews no more. */
class EndedPlanDatesTest {
    @Test
    fun aCancellationByOrForTheReaderEndsThePlan() =
        check(
            *listOf(
                "We've cancelled your plan as you asked.",
                "Your subscription has been cancelled.",
                "You've cancelled your subscription.",
                "You've turned off auto-renew, so you won't be charged after that.",
                "Auto-renew is off.",
                "Auto-renew is turned off.",
                "Your plan won't renew.",
                "We've received your cancellation.",
                "Wir haben deine Kündigung erhalten.",
                "Wir haben Ihre Kündigung erhalten.",
                "Dein Abo ist gekündigt.",
                "Die automatische Verlängerung ist ausgeschaltet.",
                "Die automatische Verlängerung wurde deaktiviert.",
                "Vous avez résilié votre abonnement.",
                "Renouvellement automatique désactivé.",
                "Abbiamo ricevuto la tua disdetta.",
                "Rinnovo automatico disattivato.",
            ).map { DateCase(it, "$RENEWS $it") }.toTypedArray(),
        )

    @Test
    fun howToCancelEndsNothing() =
        check(
            *listOf(
                "You can turn off auto-renew any time.",
                "To cancel your plan, open the settings.",
                "Kündigung bis einen Monat vorher.",
                "Once you've cancelled, you keep access.",
                "If you've turned off auto-renew, ignore this.",
                "After you've cancelled, nothing is charged.",
            ).map { DateCase(it, "$RENEWS $it", RENEWAL) }.toTypedArray(),
        )

    @Test
    fun aCancelledTrialHasNoEnd() =
        check(
            DateCase("cancelled", "Your free trial ends on 29 January. You've cancelled your trial."),
        )
}
