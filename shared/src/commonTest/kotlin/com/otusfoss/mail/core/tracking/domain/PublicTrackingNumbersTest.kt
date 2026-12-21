package com.otusfoss.mail.core.tracking.domain

import com.otusfoss.mail.core.messages.domain.MailSender
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

// Test numbers from github.com/jkeen/tracking_number_data. See LICENSES/MIT-tracking_number_data.txt.
class PublicTrackingNumbersTest {
    @Test
    fun amazonLogistics() =
        samples("Amazon Logistics") {
            accept("TBA000000000000")
            accept("TBA010000000000")
            accept("TBC 000000000000")
            accept("TBM502887274000")
            reject("TBA50288727400A")
            reject("000000000000000")
            reject("000000000000")
            reject("TBB000000000000")
            accept("C1004444443")
            accept("C1004444444")
            reject("D1234567890")
        }

    @Test
    fun canadaPost() =
        samples("Canada Post") {
            accept("0073938000549297")
            accept("7035114477138472")
            accept("4002847016405018")
            reject("0073938000549292")
            reject("7035114477138471")
            reject("5002847016405018")
        }

    @Test
    fun dhl() =
        samples("DHL") {
            accept("3318810025", carrier = "DHL Express")
            accept("73891051146", carrier = "DHL Express")
            accept("8487135506", carrier = "DHL Express")
            accept("1099255990", carrier = "DHL Express")
            accept("3821724944", carrier = "DHL Express")
            accept("3318810036", carrier = "DHL Express")
            accept("3318810014", carrier = "DHL Express")
            reject("3318810010")
            reject("3318810034")
            reject("3318810011")
            accept("JJD0099999999")
            accept("JVGL0999999990")
            reject("XJD0099999998")
            accept("GM2951173225174494")
            accept("GM 2 9 5 117 32 25 1 7 44 9 4")
            accept("GM295117494011169042")
            accept("GM9E44608A27984866BA2D")
            reject("GS295117494011169041")
            reject("GR295117494011169045")
            reject("AAAAAAAAAAAAAAAAAA")
            reject("ABCDEFGHILJKLMNOPQ")
            reject("ABCDEFGHILJKLMNOPQRSTU1234567890")
            accept("60120172242323")
            accept("5108 7693037816")
            accept("60120174971147")
            reject("A60120172242323")
            reject("60120172242323B")
            reject("160120172242323")
            reject("6012017224232301")
            reject("601201722X2323")
            reject("GS295117494011169041")
            reject("GR295117494011169045")
        }

    @Test
    fun dpd() =
        samples("DPD") {
            accept("00 81827 0998 0000 0200 33 350 276 C", number = "09980000020033")
            accept("0081 827 0998 0000 0200 45 327 276 N", number = "09980000020045")
            reject("008182709980000020033350276A")
            reject("0081 827 0998 0000 0200 45 000 000 N")
            accept("09 9800 0002 0033 F", number = "09980000020033")
            accept("0998 0000 0200 34D", number = "09980000020034")
            reject("09980000020033D")
        }

    @Test
    fun internationalPost() =
        samples("") {
            accept("RB123456785GB", carrier = "Royal Mail")
            accept("RB123456785US", carrier = "USPS")
            accept("RB123456785CV", carrier = "Correios de Cabo Verde")
            accept("RB123456785CF", carrier = "SOCAPOST")
            reject("RB123456786US")
            reject("RB123456785XX")
        }

    @Test
    fun yunExpress() =
        samples("YunExpress") {
            accept("YT2229521272164446")
            accept("YT2229521272164447")
            accept(" Y T 2 2 2 9 5 2 1 2 7 2 1 6 4 4 4 7 ")
            reject("YT123456789012345")
        }

    @Test
    fun ups() =
        samples("UPS") {
            accept("1Z5R89390357567127")
            accept("1Z879E930346834440")
            accept("1Z410E7W0392751591")
            accept("1Z8V92A70367203024")
            accept(" 1 Z 8 V 9 2 A 7 0 3 6 7 2 0 3 0 2 4 ")
            accept("1ZXX3150YW44070023")
            reject("2Z5R89390357567127")
            reject("1A5R89390357567127")
            reject("1Z1111111111111111")
            accept("K1506235620")
            accept("K 150 623 562 0")
            accept("K2479825491")
            accept("J4603636537")
            accept("V0490119172")
            accept("V0431105627")
            reject("K1506235622")
            reject("K2479825492")
            reject("J4603636538")
            reject("V0411335627")
            reject("V0423305841")
        }

    @Test
    fun fedEx() =
        samples("FedEx") {
            accept("986578788855")
            accept("477179081230")
            accept("799531274483")
            accept("790535312317")
            accept(" 7 9 0 5 3 5 3 1 2 3 1 7 ")
            accept("974367662710")
            reject("996578788855")
            accept("1001921334250001000300779017972697", number = "779017972697")
            accept("1001921380360001000300639585804382", number = "639585804382")
            accept("1001901781990001000300617767839437", number = "617767839437")
            accept(" 1 0 0 1 9 0 1 7 8 1 9 9 0 0 0 1 0 0 0 3 0 0 6 1 7 7 6 7 8 3 9 4 3 7 ", number = "617767839437")
            accept("1002297871540001000300790695517286", number = "790695517286")
            accept("1027590111820004833500785458233610", number = "785458233610")
            accept("1195266473930007521100871079919940", number = "871079919940")
            accept("1 1 9 52 6 64739 3000 75211 00 8710 799 199 40", number = "871079919940")
            accept("1195271874060007521100871140316925", number = "871140316925")
            accept("1195583874210007521100871140316936", number = "871140316936")
            reject("1001901781990001000300617767839438")
            accept("32971514560102447849175802862014", number = "784917580286")
            accept("32971510360102447848540980802018", number = "784854098080")
            accept("32971508360102447847941133172013", number = "784794113317")
            accept("33810799560000004380417923803212", number = "438041792380")
            accept("3 29715 145 6010244 784917580286 2014", number = "784917580286")
            reject("32971514560102447849175802852014")
            reject("3297151456010244784917580286201")
            accept("0414 4176 0228 964")
            accept("5682 8361 0012 000")
            accept(" 5 6 8 2   8 3 6 1   0 0 1 2   0 0 0 ")
            accept("5682 8361 0012 734")
            reject("5682 8361 0012 732")
            accept("00 0123 4500 0000 0027")
            accept(" 0 0   0 1 2 3   4 5 0 0   0 0 0 0   0 0 2 7 ")
            reject("000000000000000001")
            accept("9611020987654312345672", number = "987654312345672")
            accept(" 9 6 1 1 0 2 0 9 8 7 6 5 4 3 1 2 3 4 5 6 7 2 ", number = "987654312345672")
            reject("9600000000000000000001")
            accept("9622001900000000000000776632517510", number = "776632517510")
            accept("9622001560000000000000794808390594", number = "794808390594")
            accept("9622001560001234567100794808390594", number = "794808390594")
            accept(" 9 6 2 2 0 0 1 5 6 0 0 0 1 2 3 4 5 6 7 1 0 0 7 9 4 8 0 8 3 9 0 5 9 4 ", number = "794808390594")
            accept("9632001560123456789900794808390594", number = "794808390594")
            reject("9622001560001234567100794808390595")
            reject("9622001560001234567100794808390597")
        }

    @Test
    fun usps() =
        samples("USPS") {
            accept("0307 1790 0005 2348 3741")
            accept(" 0 3 0 7   1 7 9 0   0 0 0 5   2 3 4 8   3 7 4 1 ")
            accept("7112 3456 7891 2345 6787")
            reject("0307 1790 0005 2348 3742")
            accept("420787459400111206206406260787", number = "9400111206206406260787")
            accept("9400111206206406260787")
            accept("9400 1112 0108 0805 4830 16")
            accept("9405803699300124287899")
            accept("9434611206206406227577")
            accept("9434611206206407667136")
            accept("9400111206206407628746")
            accept("9400111206206407628845")
            reject("9434611206206407667131")
            reject("9434611306206407667222")
            reject("2334611306206407667222")
            accept("420 22153 9101026837331000039521", number = "9101026837331000039521")
            accept("9101 1234 5678 9000 0000 13")
            accept("7196 9010 7560 0307 7385")
            reject("9101 1234 5678 9000 0000 14")
            reject("7196 9010 7560 0307 7386")
            accept("4201002334249200190132607600833457", number = "9200190132607600833457")
            accept("4201028200009261290113185417468510", number = "9261290113185417468510")
            accept(
                " 4 2 0 1 0 2 8 2 0 0 0 0 9 2 6 1 2 9 0 1 1 3 1 8 5 4 1 7 4 6 8 5 1 0 ",
                number = "9261290113185417468510",
            )
            accept("9505 5110 6960 5048 6006 24")
            accept("92748931507708513018050063")
            accept("92001903060085300042901077")
            accept("9361 2898 7870 0317 6337 95")
            accept("9261292700768711948021")
            accept("420 11213 92 6129098349792366623 8", number = "9261290983497923666238")
            accept("92 6129098349792366623 8")
            accept("420902459261290336128704042634", number = "9261290336128704042634")
            accept("420941179261290336128704062441", number = "9261290336128704062441")
            accept("420926029261290336128704067248", number = "9261290336128704067248")
            accept("420902729261290336128704124163", number = "9261290336128704124163")
            accept("420950549261290336128704133837", number = "9261290336128704133837")
            accept("420193809261290336128704280838", number = "9261290336128704280838")
            accept("420900469261290336128704216936", number = "9261290336128704216936")
            reject("61299998820821171811")
            reject("9200000000000000000000")
            reject("420000000000000000000000000000")
            reject("420000009200000000000000000000")
            reject("4201028200009261290113185417468511")
        }
}

/** Keep every public example in the same authenticated shop email, including the original spacing. */
private fun samples(
    name: String,
    check: Samples.() -> Unit,
) {
    Samples(name).check()
}

private class Samples(
    private val name: String,
) {
    private val shop = MailSender("Galaxus", "service@galaxus.ch", brandDomain = "galaxus.ch")

    private fun find(raw: String) = findShipment(shop, "Your shipment", listOf("$name tracking number: $raw."))

    fun accept(
        raw: String,
        number: String = raw.replace(" ", ""),
        carrier: String = name,
    ) {
        val shipment = assertNotNull(find(raw), raw)
        assertEquals(carrier, shipment.carrier, raw)
        assertEquals(number, shipment.number, raw)
    }

    fun reject(raw: String) = assertNull(find(raw), raw)
}
