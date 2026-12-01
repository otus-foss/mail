package com.otusfoss.mail.core.relay.data

import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * A throwaway self-signed P-256 certificate for one test run, named [commonName] and valid for
 * [dnsName] or [ipAddress], so no private key is ever committed. Encoded by hand in DER because the
 * JDK has no public certificate builder.
 */
class SelfSigned(
    commonName: String,
    dnsName: String? = null,
    ipAddress: String? = null,
) {
    val keys: KeyPair = p256Keys()
    val certificate: X509Certificate

    init {
        val name = sequence(set(sequence(oid(COMMON_NAME), der(UTF8_STRING, commonName.toByteArray()))))
        val now = ZonedDateTime.now(ZoneOffset.UTC)
        val validity = sequence(time(now.minusDays(1)), time(now.plusDays(VALID_DAYS)))
        val alternativeName =
            when {
                dnsName != null -> der(DNS_NAME, dnsName.toByteArray())
                else -> der(IP_ADDRESS, InetAddress.getByName(ipAddress).address)
            }
        val extensions =
            der(EXTENSIONS, sequence(sequence(oid(SUBJECT_ALT_NAME), der(OCTET_STRING, sequence(alternativeName)))))
        val algorithm = sequence(oid(ECDSA_WITH_SHA256))
        val serial = der(INTEGER, byteArrayOf(1, now.toEpochSecond().toByte()))
        val tbs =
            sequence(
                der(VERSION, der(INTEGER, byteArrayOf(2))),
                serial,
                algorithm,
                name,
                validity,
                name,
                keys.public.encoded,
                extensions,
            )
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(keys.private)
        signer.update(tbs)
        val encoded = sequence(tbs, algorithm, der(BIT_STRING, byteArrayOf(0) + signer.sign()))
        certificate =
            CertificateFactory.getInstance("X.509").generateCertificate(encoded.inputStream()) as X509Certificate
    }

    private companion object {
        const val VALID_DAYS = 30L
        const val INTEGER = 0x02
        const val BIT_STRING = 0x03
        const val OCTET_STRING = 0x04
        const val OBJECT_ID = 0x06
        const val UTF8_STRING = 0x0c
        const val UTC_TIME = 0x17
        const val SEQUENCE = 0x30
        const val SET = 0x31
        const val DNS_NAME = 0x82
        const val IP_ADDRESS = 0x87
        const val VERSION = 0xa0
        const val EXTENSIONS = 0xa3
        const val COMMON_NAME = "2.5.4.3"
        const val SUBJECT_ALT_NAME = "2.5.29.17"
        const val ECDSA_WITH_SHA256 = "1.2.840.10045.4.3.2"
        const val OID_FIRST_ARC = 40
        const val BASE128 = 0x80
        const val GROUP_BITS = 7
        const val SHORT_LENGTH = 0x80
        const val BITS_PER_BYTE = 8
        val UTC = DateTimeFormatter.ofPattern("yyMMddHHmmss'Z'", Locale.ROOT)

        fun der(
            tag: Int,
            content: ByteArray,
        ): ByteArray = byteArrayOf(tag.toByte()) + length(content.size) + content

        fun sequence(vararg parts: ByteArray) = der(SEQUENCE, parts.reduce(ByteArray::plus))

        fun set(vararg parts: ByteArray) = der(SET, parts.reduce(ByteArray::plus))

        fun time(at: ZonedDateTime) = der(UTC_TIME, UTC.format(at).toByteArray())

        fun length(size: Int): ByteArray {
            if (size < SHORT_LENGTH) return byteArrayOf(size.toByte())
            val bytes = groups(size.toLong(), BITS_PER_BYTE).map(Int::toByte)
            return byteArrayOf((SHORT_LENGTH or bytes.size).toByte()) + bytes
        }

        fun oid(dotted: String): ByteArray {
            val arcs = dotted.split('.').map(String::toLong)
            val body = ByteArrayOutputStream()
            (listOf(arcs[0] * OID_FIRST_ARC + arcs[1]) + arcs.drop(2)).forEach { arc -> body.write(base128(arc)) }
            return der(OBJECT_ID, body.toByteArray())
        }

        /** [value] in groups of seven bits, most significant first, each but the last flagged. */
        fun base128(value: Long): ByteArray {
            val groups = groups(value, GROUP_BITS)
            return groups.mapIndexed { index, group -> flagged(group, last = index == groups.lastIndex) }.toByteArray()
        }

        fun flagged(
            group: Int,
            last: Boolean,
        ): Byte = (if (last) group else group or BASE128).toByte()

        /** [value] in groups of [bits] bits, most significant first. */
        fun groups(
            value: Long,
            bits: Int,
        ): List<Int> {
            val mask = (1L shl bits) - 1
            val lowFirst = generateSequence(value) { it ushr bits }.takeWhile { it > 0 }.map { (it and mask).toInt() }
            return lowFirst.toList().reversed().ifEmpty { listOf(0) }
        }

        fun p256Keys(): KeyPair {
            val generator = KeyPairGenerator.getInstance("EC")
            generator.initialize(ECGenParameterSpec("secp256r1"))
            return generator.generateKeyPair()
        }
    }
}
