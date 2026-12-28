package com.otusfoss.mail

import com.otusfoss.core.storage.FileMapStore
import com.otusfoss.core.storage.MapKeyValueStore
import com.otusfoss.mail.core.settings.data.KeyValueMailBehaviorStore
import com.otusfoss.mail.core.settings.domain.MailBehaviorStore

/** The settings hold senders, the user's own addresses and view names, so they are kept in a file. */
class IosMailBehaviorStore :
    MailBehaviorStore by KeyValueMailBehaviorStore(MapKeyValueStore(FileMapStore(storeFile("behavior"))))
