package com.otusfoss.mail

import com.otusfoss.mail.core.messages.domain.NetworkCost
import platform.Network.nw_path_is_constrained
import platform.Network.nw_path_is_expensive
import platform.Network.nw_path_monitor_create
import platform.Network.nw_path_monitor_set_queue
import platform.Network.nw_path_monitor_set_update_handler
import platform.Network.nw_path_monitor_start
import platform.darwin.DISPATCH_QUEUE_PRIORITY_DEFAULT
import platform.darwin.dispatch_get_global_queue
import kotlin.concurrent.Volatile

/**
 * What iOS says the current network costs, from a path monitor that runs for the process. An
 * expensive path, such as cellular or a personal hotspot, counts as metered; a constrained one, in
 * Low Data Mode, as Data Saver. Until the first answer the network counts as metered, so nothing
 * large downloads ahead before iOS has said.
 */
internal class IosNetworkCost : NetworkCost {
    @Volatile
    override var metered: Boolean = true
        private set

    @Volatile
    override var dataSaver: Boolean = false
        private set

    init {
        val monitor = nw_path_monitor_create()
        nw_path_monitor_set_update_handler(monitor) { path ->
            metered = nw_path_is_expensive(path)
            dataSaver = nw_path_is_constrained(path)
        }
        nw_path_monitor_set_queue(monitor, dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT.toLong(), 0u))
        nw_path_monitor_start(monitor)
    }
}
