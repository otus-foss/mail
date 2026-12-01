package com.otusfoss.mail.core.relay.data.privacypass

import com.otusfoss.mail.core.relay.data.RelayHttp
import com.otusfoss.mail.core.relay.data.RelayRequest
import com.otusfoss.mail.core.relay.data.RelayResponse
import com.otusfoss.mail.core.relay.data.RelayUnreachable
import com.otusfoss.mail.core.relay.domain.RelayEndpoint
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Signature
import java.security.interfaces.RSAPrivateCrtKey
import java.security.spec.MGF1ParameterSpec
import java.security.spec.PSSParameterSpec
import java.security.spec.X509EncodedKeySpec
import kotlin.random.Random

/** An issuer key: the private half signs, [spki] is what a directory publishes. */
internal class IssuerKey(
    val private: RSAPrivateCrtKey,
) {
    val spki: ByteArray =
        testSpki(
            positive(
                private.modulus
                    .toByteArray()
                    .dropWhile { it == 0.toByte() }
                    .toByteArray(),
            ),
        )
    val id: ByteArray = MessageDigest.getInstance("SHA-256").digest(spki)

    companion object {
        val vector = IssuerKey(vectorIssuerKey)

        fun fresh(): IssuerKey =
            IssuerKey(
                KeyPairGenerator
                    .getInstance(
                        "RSA",
                    ).apply { initialize(2048) }
                    .generateKeyPair()
                    .private as RSAPrivateCrtKey,
            )
    }
}

/**
 * A relay's issuer, signing with real RSA keys through `java.math.BigInteger`. It publishes [keys] (or
 * [directoryJson] when set), checks proof of work of [powBits], and answers the next [answers] in
 * place of a batch, before any check.
 */
internal class FakeIssuer(
    var keys: List<IssuerKey> = listOf(IssuerKey.vector),
    var powBits: Int = 4,
) : RelayHttp {
    val requests = mutableListOf<RelayRequest>()
    val answers = ArrayDeque<RelayResponse>()
    var directoryJson: String? = null
    var notBefore: List<Long?> = emptyList()
    var unreachable = false
    var corruptOneSignature = false
    var failure: RuntimeException? = null
    private val challenges = mutableSetOf<String>()

    val batches: Int get() = requests.count { it.path == IssuerDirectory.DEFAULT_BATCH_PATH }

    val works: Int get() = requests.count { it.path == PowChallenge.PATH }

    override suspend fun exchange(
        endpoint: RelayEndpoint,
        request: RelayRequest,
        maxResponseBytes: Int,
    ): RelayResponse {
        requests += request
        if (unreachable) throw RelayUnreachable("The test relay is down")
        failure?.let { throw it }
        return when (request.path) {
            IssuerDirectory.PATH -> ok((directoryJson ?: published()).encodeToByteArray())
            PowChallenge.PATH -> ok(challenge())
            IssuerDirectory.DEFAULT_BATCH_PATH -> answers.removeFirstOrNull() ?: batch(request)
            else -> RelayResponse(404, emptyList(), ByteArray(0))
        }
    }

    /** The directory of [keys], with their [notBefore] times where given. */
    fun published(): String = directoryJson(keys.map { it.spki }, keys.indices.map { notBefore.getOrNull(it) })

    private fun challenge(): ByteArray {
        val challenge = base64Url.encode(Random.nextBytes(72))
        challenges += challenge
        return """{"challenge":"$challenge","bits":$powBits}""".encodeToByteArray()
    }

    private fun batch(request: RelayRequest): RelayResponse {
        if (powBits > 0 && !worked(request)) return status(403)
        val body = request.body
        val count = ((body[0].toInt() and 0xFF) shl 8) or (body[1].toInt() and 0xFF)
        val signatures =
            (0 until count).map { index ->
                val tokenRequest = body.copyOfRange(2 + index * 259, 2 + (index + 1) * 259)
                val key = keys.first { it.id.last() == tokenRequest[2] }
                val blinded = BigInteger(1, tokenRequest.copyOfRange(3, 259))
                blinded.modPow(key.private.privateExponent, key.private.modulus).toFixed()
            }
        if (corruptOneSignature) signatures[1][100] = (signatures[1][100] + 1).toByte()
        return ok(signatures.fold(ByteArray(0)) { all, signature -> all + signature })
    }

    private fun worked(request: RelayRequest): Boolean {
        val work =
            request.headers
                .firstOrNull { it.first == PowChallenge.HEADER }
                ?.second
                .orEmpty()
        val (challenge, solution) = work.split(".").takeIf { it.size == 2 } ?: return false
        val hash = MessageDigest.getInstance("SHA-256").digest(base64Url.decode(challenge) + base64Url.decode(solution))
        return challenges.remove(challenge) && leadingZeroBits(hash) >= powBits
    }
}

/** Whether [header] carries a token for [host] that verifies under [key], checked with the JDK's RSA-PSS. */
internal fun verifiesUnder(
    header: String,
    host: String,
    key: IssuerKey,
): Boolean {
    val token = base64Url.decode(header.removePrefix("PrivateToken token=\"").removeSuffix("\""))
    val digest = MessageDigest.getInstance("SHA-256").digest(relayChallenge(host))
    val layout =
        token.size == TOKEN_LENGTH &&
            token.copyOf(2).contentEquals(byteArrayOf(0, 2)) &&
            token.copyOfRange(34, 66).contentEquals(digest) &&
            token.copyOfRange(66, 98).contentEquals(key.id)
    val signature =
        Signature.getInstance("RSASSA-PSS").apply {
            setParameter(PSSParameterSpec("SHA-384", "MGF1", MGF1ParameterSpec.SHA384, 48, 1))
            initVerify(KeyFactory.getInstance("RSASSA-PSS").generatePublic(X509EncodedKeySpec(key.spki)))
            update(token.copyOf(TOKEN_INPUT_LENGTH))
        }
    return layout && signature.verify(token.copyOfRange(TOKEN_INPUT_LENGTH, token.size))
}

internal fun ok(body: ByteArray) = RelayResponse(200, emptyList(), body)

internal fun status(
    code: Int,
    vararg headers: Pair<String, String>,
) = RelayResponse(code, headers.toList(), ByteArray(0))

private fun BigInteger.toFixed(): ByteArray =
    toByteArray().takeLast(256).toByteArray().let {
        ByteArray(256 - it.size) +
            it
    }
