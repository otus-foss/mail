package com.otusfoss.mail.core.datemodel

import com.otusfoss.mail.core.datemodel.data.DateModelFile
import com.otusfoss.mail.core.datemodel.domain.PublishedModel
import com.otusfoss.mail.core.files.DownloadFolder
import com.otusfoss.mail.core.files.InMemoryDownloadFolder
import com.otusfoss.mail.core.relay.data.crypto.sha256
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond

/** The [TINY_MODEL] as one the project published. */
internal fun tinyModel(version: Int = 1): PublishedModel =
    PublishedModel(version, "https://models.example.org/tiny.bin", TINY_MODEL.size, sha256(TINY_MODEL).toHexString())

/** The file of [model] in [folder], downloaded from a server that answers with [answer]. */
internal fun modelFile(
    folder: DownloadFolder = InMemoryDownloadFolder(),
    model: PublishedModel = tinyModel(),
    answer: MockRequestHandler = { respond(TINY_MODEL) },
): DateModelFile = DateModelFile(folder, model) { HttpClient(MockEngine(answer)) }
