package com.otusfoss.mail.core.settings.domain

import com.otusfoss.mail.core.messages.domain.BarButton
import com.otusfoss.mail.core.messages.domain.MailAction

/**
 * Every saved Mail setting, grouped by the feature that reads it. [readLater] adds a Read later
 * folder to each account, an action that saves mail there, and its pill, so it reaches the list,
 * the actions, and the sidebar alike. [updateToasts] shows a toast when a newer build is out, at
 * most once per launch; only the updates feature reads it. [lettersAtEnd] puts the Contacts letter
 * index on the end edge, for the other thumb. [onboarded] is false until the first run has finished;
 * a behavior that was never saved counts as finished, so only an install with saved settings asks.
 * [keepMail] is how long the device keeps each login's mail, by login id; see [keptFor].
 */
data class MailBehavior(
    val readLater: Boolean = false,
    val list: ListBehavior = ListBehavior(InboxPill.defaults(readLater)),
    val read: ReadBehavior = ReadBehavior(),
    val write: WriteBehavior = WriteBehavior(),
    val actions: ActionBehavior = ActionBehavior(),
    val avatars: AvatarBehavior = AvatarBehavior(),
    val privacy: PrivacyBehavior = PrivacyBehavior(),
    val sidebar: SidebarBehavior = SidebarBehavior(),
    val updateToasts: Boolean = true,
    val lettersAtEnd: Boolean = false,
    val onboarded: Boolean = true,
    val keepMail: Map<String, KeepMail> = emptyMap(),
) {
    fun withNewView(
        id: String,
        pinToInbox: Boolean,
    ): MailBehavior =
        copy(
            sidebar = sidebar.withPinned(SidebarPin.View(id)),
            list = if (pinToInbox) list.copy(pills = list.pills + InboxPill.View(id)) else list,
        )

    fun withoutView(id: String): MailBehavior =
        copy(
            sidebar = sidebar.without(SidebarPin.View(id)),
            list = list.copy(pills = list.pills - InboxPill.View(id)),
        )

    /**
     * Turning Read later on adds its pill to the end of the row. Turning it off removes the pill,
     * returns a swipe set to it to that swipe's default, and takes it out of every bar.
     */
    fun withReadLater(on: Boolean): MailBehavior {
        val defaults = ActionBehavior()

        fun BarButton?.orDefault(default: BarButton?) = if (!on && this == MailAction.ReadLater) default else this
        return copy(
            readLater = on,
            list =
                list.copy(
                    pills =
                        when {
                            !on -> list.pills - InboxPill.ReadLater
                            InboxPill.ReadLater in list.pills -> list.pills
                            else -> list.pills + InboxPill.ReadLater
                        },
                ),
            actions =
                actions.copy(
                    startToEnd = actions.startToEnd.orDefault(defaults.startToEnd),
                    endToStart = actions.endToStart.orDefault(defaults.endToStart),
                    bars =
                        if (on) {
                            actions.bars
                        } else {
                            actions.bars.mapValues { (place, layout) -> layout.without(MailAction.ReadLater, place) }
                        },
                ),
        )
    }
}

/** App-private storage for [MailBehavior]. Unknown or missing values read as the defaults. */
interface MailBehaviorStore {
    fun read(): MailBehavior

    fun write(behavior: MailBehavior)
}
