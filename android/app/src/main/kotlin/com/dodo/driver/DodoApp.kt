package com.dodo.driver

import android.app.Application
import android.content.Context

/** Keeps the one connection to dodo that the phone and the car share. */
class DodoApp : Application() {

    val server by lazy { Server(PhoneMemory(this)) }
}

val Context.server: Server
    get() = (applicationContext as DodoApp).server
