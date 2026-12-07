package com.ritmo.trip

import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Addresses and links other apps sent to Ritmo, waiting until the screens can show a route to them. */
@Singleton
class IncomingLinks
    @Inject
    constructor() {
        private val pending = MutableStateFlow<String?>(null)
        val link: StateFlow<String?> = pending

        /** Takes the address or link out of a VIEW, SEND or Assistant navigation intent. */
        fun offer(intent: Intent?) {
            intent ?: return
            val text =
                when (intent.action) {
                    Intent.ACTION_VIEW -> intent.dataString
                    Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
                    else -> null
                }
            if (!text.isNullOrBlank()) pending.value = text
        }

        fun consume() {
            pending.value = null
        }
    }
