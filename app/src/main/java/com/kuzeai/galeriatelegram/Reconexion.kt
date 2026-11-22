package com.kuzeai.galeriatelegram

import dev.g000sha256.tdl.dto.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val alcance = CoroutineScope(Dispatchers.IO)

fun reconectarTelegram() {
    val c = TelegramAuth.cliente ?: return
    alcance.launch {
        c.setNetworkType(type = NetworkTypeNone())
        delay(300)
        c.setNetworkType(type = NetworkTypeOther())
        c.setOption(name = "online", value = OptionValueBoolean(value = true))
    }
}
