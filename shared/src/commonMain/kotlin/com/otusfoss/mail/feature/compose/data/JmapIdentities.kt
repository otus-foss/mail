package com.otusfoss.mail.feature.compose.data

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.SetMethod
import com.otusfoss.core.jmap.login.LoginStoreException
import com.otusfoss.mail.core.mail.IdentityType
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.messages.domain.SendIdentity
import com.otusfoss.mail.core.messages.domain.Signature
import com.otusfoss.mail.feature.compose.domain.SenderNameRepository
import com.otusfoss.mail.feature.compose.domain.SignatureRepository
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Writes an identity's signature or name with one `Identity/set` update (RFC 8621, section 6.3). */
class JmapIdentities(
    private val connections: JmapConnections,
) : SignatureRepository,
    SenderNameRepository {
    override suspend fun save(
        identity: SendIdentity,
        signature: Signature,
    ): Result<Unit> =
        update(
            identity,
            buildJsonObject {
                put("htmlSignature", signature.html)
                put("textSignature", signature.text)
            },
        )

    override suspend fun save(
        identity: SendIdentity,
        name: String,
    ): Result<Unit> = update(identity, buildJsonObject { put("name", name) })

    /** A refusal, such as `forbidden` for an identity the user may not change, fails with its type. */
    private suspend fun update(
        identity: SendIdentity,
        patch: JsonObject,
    ): Result<Unit> =
        try {
            val account =
                connections.mailAccount(identity.accountId) ?: error("No account for ${identity.accountId}")
            account.connection
                .call(SetMethod(IdentityType, account.id, update = mapOf(identity.id to patch)))
                .notUpdated[identity.id]
                ?.let { Result.failure(IllegalStateException(it.type)) }
                ?: Result.success(Unit)
        } catch (error: JmapException) {
            Result.failure(error)
        } catch (error: LoginStoreException) {
            Result.failure(error)
        } catch (error: IllegalStateException) {
            Result.failure(error)
        }
}
