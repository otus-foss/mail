package com.otusfoss.mail

import androidx.activity.ComponentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

/** Runs [forget] when this activity is destroyed, so what the process keeps can let go of it. */
internal fun ComponentActivity.atEnd(forget: () -> Unit) =
    lifecycle.addObserver(
        object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) = forget()
        },
    )
