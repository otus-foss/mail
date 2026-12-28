package com.otusfoss.mail.feature.compose.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.files.PickedFile
import com.otusfoss.mail.core.settings.domain.PhotoCleaning
import com.otusfoss.mail.feature.compose.domain.cleanable
import com.otusfoss.mail.feature.compose.domain.cleaned
import com.otusfoss.mail.feature.compose.domain.typedByContent
import kotlinx.coroutines.CompletableDeferred

/**
 * Whether picked photos attach without their metadata and names, as [choice] says. Under
 * [PhotoCleaning.Ask], [question] holds how many photos wait for [answer].
 */
class PhotoCleaningQuestion(
    private val choice: () -> PhotoCleaning,
) {
    var question by mutableStateOf<Int?>(null)
        private set
    private var reply: CompletableDeferred<Boolean>? = null

    /** Answers [question]: [clean] photos attach without their metadata and under random names. */
    fun answer(clean: Boolean) {
        question = null
        reply?.complete(clean)
    }

    /** [files] with each cleanable photo [PickedFile.cleaned] when the choice, or the answer, says so. */
    suspend fun cleanedAsChosen(files: List<PickedFile>): List<PickedFile> {
        val chosen = choice()
        val typed = if (chosen == PhotoCleaning.Never) files else files.map { it.typedByContent() }
        val photos = typed.count { it.cleanable }
        if (photos == 0) return files
        val clean =
            when (chosen) {
                PhotoCleaning.Always -> true
                PhotoCleaning.Never -> false
                PhotoCleaning.Ask -> ask(photos)
            }
        return if (clean) typed.map { if (it.cleanable) it.cleaned() else it } else files
    }

    private suspend fun ask(photos: Int): Boolean {
        val response = CompletableDeferred<Boolean>()
        reply = response
        question = photos
        return try {
            response.await()
        } finally {
            question = null
        }
    }
}
