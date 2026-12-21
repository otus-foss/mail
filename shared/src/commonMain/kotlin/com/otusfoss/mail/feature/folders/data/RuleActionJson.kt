package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.feature.folders.domain.NotifyLevel
import com.otusfoss.mail.feature.folders.domain.RuleAction
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Duration.Companion.seconds

/** A v3 action as JSON, under a stored name that stays when the Kotlin one changes. */
internal fun RuleAction.toJson(): JsonObject =
    when (this) {
        is RuleAction.FileInto -> {
            kindJson("file", "folder" to JsonPrimitive(folderId))
        }

        is RuleAction.AlsoFile -> {
            kindJson("alsoFile", "folder" to JsonPrimitive(folderId))
        }

        RuleAction.Spam -> {
            kindJson("spam")
        }

        RuleAction.MarkRead -> {
            kindJson("markRead")
        }

        RuleAction.Flag -> {
            kindJson("flag")
        }

        is RuleAction.Label -> {
            kindJson("label", "keyword" to JsonPrimitive(keyword))
        }

        is RuleAction.Forward -> {
            kindJson("forward", "address" to JsonPrimitive(address))
        }

        is RuleAction.Notify -> {
            kindJson("notify", "level" to JsonPrimitive(level.storageValue))
        }

        is RuleAction.PutInCategory -> {
            path.toJson()
        }

        is RuleAction.RelevantFor.Lasting -> {
            kindJson(
                "relevantFor",
                "seconds" to JsonPrimitive(duration.inWholeSeconds),
            )
        }

        is RuleAction.RelevantFor.UntilField -> {
            kindJson("relevantUntil", "field" to JsonPrimitive(field))
        }

        is RuleAction.Extract -> {
            kindJson("extract", "pattern" to JsonPrimitive(pattern))
        }

        RuleAction.MuteThread -> {
            kindJson("muteThread")
        }
    }

/** The action, or null when it holds a kind, field, or value this version does not know. */
internal fun JsonObject.toAction(): RuleAction? = ACTION_READERS[text("kind")]?.invoke(this)

private val ACTION_READERS: Map<String, JsonObject.() -> RuleAction?> =
    mapOf(
        "file" to { only("folder")?.text("folder")?.let { RuleAction.FileInto(it) } },
        "alsoFile" to { only("folder")?.text("folder")?.let { RuleAction.AlsoFile(it) } },
        "spam" to { only()?.let { RuleAction.Spam } },
        "markRead" to { only()?.let { RuleAction.MarkRead } },
        "flag" to { only()?.let { RuleAction.Flag } },
        "label" to { only("keyword")?.text("keyword")?.let { RuleAction.Label(it) } },
        "forward" to { only("address")?.text("address")?.let { RuleAction.Forward(it) } },
        "notify" to { only("level")?.notifyLevel()?.let { RuleAction.Notify(it) } },
        "category" to { only("group", "subgroup")?.path()?.let { RuleAction.PutInCategory(it) } },
        "relevantFor" to { only("seconds")?.long("seconds")?.let { RuleAction.RelevantFor.Lasting(it.seconds) } },
        "relevantUntil" to { only("field")?.text("field")?.let { RuleAction.RelevantFor.UntilField(it) } },
        "extract" to { only("pattern")?.text("pattern")?.let { RuleAction.Extract(it) } },
        "muteThread" to { only()?.let { RuleAction.MuteThread } },
    )

private fun JsonObject.notifyLevel(): NotifyLevel? =
    text("level")?.let { level -> NotifyLevel.entries.firstOrNull { it.storageValue == level } }
