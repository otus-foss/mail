package com.otusfoss.mail.feature.compose.domain

import kotlin.test.Test

/** What people write in the other languages when a file comes with the mail, and what only sounds like it. */
class OtherAttachmentsTest {
    @Test
    fun russian() =
        assertAttachmentWording(
            promises =
                listOf(
                    "Документы прикреплены",
                    "Счёт во вложении",
                    "См. вложение",
                    "Прилагаю договор",
                    "Я прикрепила файл",
                    "Забыл прикрепить отчёт",
                ),
            others =
                listOf(
                    "Вы забыли прикрепить файл",
                    "Не открывается вложение",
                    "Спасибо за вложение",
                    "В письме нет вложения",
                    "Вы прикрепили файл?",
                    "Ваше вложение пустое",
                ),
        )

    @Test
    fun arabic() =
        assertAttachmentWording(
            promises =
                listOf(
                    "تجد الملف المرفق",
                    "مرفق الفاتورة",
                    "تجدون العقد في المرفقات",
                    "أرفقت لك الملف",
                    "الملف مرفقًا مع الرسالة",
                    "نسيت إرفاق الملف",
                ),
            others =
                listOf(
                    "لم يصلني المرفق",
                    "شكرا على المرفقات",
                    "لا يوجد مرفق",
                    "لم أرفق الملف",
                    "يرجى إرفاق الفاتورة",
                ),
        )

    @Test
    fun hindi() =
        assertAttachmentWording(
            promises = listOf("कृपया संलग्न फ़ाइल देखें", "मैंने फ़ाइल अटैच की है", "अटैचमेंट में बिल है"),
            others = listOf("कृपया बिल संलग्न करें", "आपने फ़ाइल अटैच की थी?", "इसमें कोई अटैचमेंट नहीं है"),
        )

    @Test
    fun chinese() =
        assertAttachmentWording(
            promises = listOf("合同见附件", "您好，请查收附件。", "附件是合同", "随信附上发票", "請見附檔", "忘了添加附件，抱歉"),
            others = listOf("你忘了附件", "附件呢？", "附件没收到", "你的附件打不开", "没有收到附件", "收到附件了，谢谢", "请附上发票", "您发来的附件是空的"),
        )

    @Test
    fun japanese() =
        assertAttachmentWording(
            promises = listOf("添付の資料をご覧ください", "請求書を添付します。", "添付ファイルをご確認ください。", "資料を添付いたしました", "添付を忘れました"),
            others =
                listOf(
                    "添付ファイルが届いていません",
                    "添付を忘れていませんか",
                    "請求書を添付してください。",
                    "添付ファイルがありません",
                    "添付ファイルを拝見しました",
                    "添付いただいた資料",
                ),
        )

    @Test
    fun ordinaryMailInAnyLanguageDoesNotWarn() =
        assertAttachmentWording(
            promises = emptyList(),
            others =
                listOf(
                    "Hi Ada, does Thursday at 10 work for you? I'll bring the joint report.",
                    "Hallo, wir sehen uns am Montag an der Haltestelle. Bring bitte Kuchen mit.",
                    "Bonjour, nous nous retrouvons à la gare. Ton ami est déjà là.",
                    "Hola, ¿quedamos el jueves? Junto a la estación.",
                    "Ciao, ci vediamo domani in stazione!",
                    "Привет! Увидимся завтра на вокзале.",
                    "明天十点见，附近有咖啡店。",
                    "明日の会議は10時からです。",
                ),
        )
}
