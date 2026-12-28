package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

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

    @Test
    fun aPlansNameOrALabelStillEndsIt() =
        check(
            *listOf(
                "We've cancelled your Cadence Pro subscription.",
                "Auto-renewal: Off",
                "Automatische Verlängerung: Aus",
                "Renouvellement automatique : désactivé",
                "Rinnovo automatico: disattivato",
                "Wir bestätigen die Kündigung deines Abos.",
                "Nous confirmons la résiliation de votre abonnement.",
                "Confermiamo la disdetta del tuo abbonamento.",
                "Abbiamo annullato il tuo abbonamento.",
                "This is your cancellation confirmation for your membership.",
            ).map { DateCase(it, "$it\n$RENEWS") }.toTypedArray(),
        )

    @Test
    fun howToCancelAndAnOrderKeepThePlan() =
        check(
            *listOf(
                "Kündigung bis 20. Januar möglich.",
                "To cancel, visit your account.",
                "Your order for a phone case has been cancelled.",
            ).map { DateCase(it, "$it\n$RENEWS", RENEWAL) }.toTypedArray(),
        )

    @Test
    fun aPlanThatRenewsNoMoreHasNoRenewal() =
        check(
            mail("Ihr Abo", "Ihr Abo verlängert sich am 29.01.2027 nicht mehr."),
            mail("Ihr Abo", "Am 29.01.2027 verlängert sich Ihr Abo nicht mehr."),
            mail("Ihr Abo", "Ihr Abo verlängert sich am 29.01.2027, wenn Sie nicht kündigen.", RENEWAL),
        )

    @Test
    fun whatTheReaderCancelledBesideThePlanKeepsIt() =
        check(
            *listOf(
                "You cancelled your order.",
                "You've cancelled your last booking.",
                "We've received your cancellation of your order.",
            ).map { DateCase(it, "$it $RENEWS", RENEWAL) }.toTypedArray(),
        )

    @Test
    fun aTrialThatOnlyMayEndOrAProbationGivesNothing() =
        check(
            mail("Your trial", "If your free trial ends on 12 March 2027, contact us."),
            mail(
                "Your trial",
                "Your free trial ends on 12 March 2027. If you have questions, contact us.",
                "TrialEnd 2027-03-12",
            ),
            mail("Your trial", "When your free trial ends on 12 March 2027, we charge you.", "TrialEnd 2027-03-12"),
            mail("Votre contrat de travail", "Votre période d'essai se termine le 12 mars 2027."),
            mail("Contratto di lavoro", "Il suo periodo di prova termina il 12 marzo 2027."),
            mail("Votre essai", "Votre période d'essai se termine le 12 mars 2027.", "TrialEnd 2027-03-12"),
        )

    @Test
    fun aLaterMailThatSaysSoTakesTheRenewalBack() {
        fun endsIt(text: String) =
            withdrawals("Ihr Abo", listOf(text), LocalDate(2027, 1, 12)).any { it.kind == DateKind.Renewal }

        assertTrue(endsIt("Ihr Abo verlängert sich am 29.01.2027 nicht mehr."))
        assertFalse(endsIt("Wenn Sie heute kündigen, verlängert sich Ihr Abo nicht mehr."))
        assertFalse(endsIt("Ihr Abo verlängert sich nicht mehr jährlich, sondern monatlich."))
    }
}
