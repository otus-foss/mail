package com.otusfoss.mail.core.datemodel

import com.otusfoss.mail.core.datemodel.domain.DateModel
import com.otusfoss.mail.core.dates.data.MailDateReader
import com.otusfoss.mail.core.dates.domain.DAY_AHEAD
import com.otusfoss.mail.core.dates.domain.DateMail
import com.otusfoss.mail.core.dates.domain.findWrittenDates
import com.otusfoss.mail.core.dates.domain.passages
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assume.assumeTrue
import java.io.File
import kotlin.test.Test
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * The steps of making a date model that need the app's own code; ../ml/models/date-detection/README.md says when
 * to run which. They are no tests of the app, and each is skipped unless `DATE_MAILS` names its files.
 */
class DateModelStepsTest {
    @Serializable
    private class MarkedDay(
        val day: String,
        /** Which of the passage's marks it is, from 0: the passage can hold those of days judged in another one. */
        val mark: Int,
    )

    @Serializable
    private class MarkedText(
        val text: String,
        val days: List<MarkedDay>,
    )

    @Serializable
    private class MarkedMail(
        val id: String,
        val kind: String,
        val want: String,
        val rules: List<String>,
        val passages: List<MarkedText>,
    )

    /** Writes the mails of each `x.txt` to `x.jsonl`, as the model reads them. */
    @Test
    fun markMails() =
        mailFiles("txt").forEach { file ->
            file.beside("jsonl").writeLines(madeUpMails(file).inParallel { Json.encodeToString(marked(it)) })
        }

    /** Writes what `DATE_MODEL` says of each mark in `x.jsonl` to `x.judged`. */
    @Test
    fun judgePassages() =
        mailFiles("jsonl").forEach { file ->
            val passages = file.readLines().flatMap { Json.decodeFromString<MarkedMail>(it).passages }
            val model = model()
            val judged = passages.inParallel { model.judge(it.text) }
            file.beside("judged").writeLines(
                judged.map { days ->
                    days.joinToString(" ") {
                        if (it ==
                            null
                        ) {
                            "None"
                        } else {
                            "${it.kind}:${it.sureness}"
                        }
                    }
                },
            )
        }

    /** Writes the dates the app finds in each mail of `x.txt` with `DATE_MODEL`, or without one, to `x.read`. */
    @Test
    fun readMails() =
        mailFiles("txt").forEach { file ->
            val model = System.getenv("DATE_MODEL")?.let { model() }
            file.beside("read").writeLines(
                madeUpMails(file).inParallel { mail ->
                    val dates = readerOf(mail).read(mail.email, model).found.dates
                    val got =
                        dates.joinToString("; ") {
                            "${it.kind} ${it.day}" +
                                it.time?.let { time -> " $time" }.orEmpty()
                        }
                    "${mail.id} | ${mail.kind} | ${mail.want} | ${got.ifEmpty { "NONE" }}"
                },
            )
        }

    private fun marked(mail: MadeUpMail): MarkedMail {
        var read: DateMail? = null
        val reader =
            MailDateReader(zone = { mail.zone }) { written -> findWrittenDates(written).also { read = written } }
        val rules = reader.read(mail.email).dates.map { "${it.kind} ${it.day}" }
        val texts =
            read?.let(::passages).orEmpty().map {
                MarkedText(
                    it.text,
                    it.days.map { day ->
                        MarkedDay("${day.day}", it.text.take(day.place).count { mark -> mark == DAY_AHEAD })
                    },
                )
            }
        return MarkedMail(mail.id, mail.kind, mail.want, rules, texts)
    }

    /** Reads on the day the mail arrived, so that no day in it is over. */
    private fun readerOf(mail: MadeUpMail): MailDateReader {
        val arrived = Instant.parse(mail.email.receivedAt)
        val clock =
            object : Clock {
                override fun now() = arrived
            }
        return MailDateReader(zone = { mail.zone }, clock = clock)
    }

    private fun model() = DateModel.read(File(checkNotNull(System.getenv("DATE_MODEL"))).readBytes(), version = 1)

    /** The files `DATE_MAILS` names, separated by commas, which are [type] files. */
    private fun mailFiles(type: String): List<File> {
        val named =
            System
                .getenv("DATE_MAILS")
                .orEmpty()
                .split(",")
                .map(::File)
                .filter { it.extension == type }
        assumeTrue("DATE_MAILS names no .$type file", named.isNotEmpty())
        return named
    }

    private fun File.beside(type: String) = resolveSibling("$nameWithoutExtension.$type")

    private fun File.writeLines(lines: List<String>) = writeText(lines.joinToString("") { "$it\n" })

    private fun <T, R> List<T>.inParallel(work: (T) -> R): List<R> = parallelStream().map { work(it) }.toList()
}
