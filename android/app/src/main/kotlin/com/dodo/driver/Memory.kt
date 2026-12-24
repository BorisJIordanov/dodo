package com.dodo.driver

import android.content.Context
import androidx.core.content.edit

/** What stays after the app is closed. */
interface Memory {
    /** Such as https://dodo.example, without a slash at the end. Stays after signing out. */
    var address: String?

    /** Keeps this phone signed in. Null while nobody is. */
    var deviceToken: String?
}

/** Other apps cannot read these files, and they are left out of backups. */
class PhoneMemory(context: Context) : Memory {

    private val file = context.getSharedPreferences("dodo", Context.MODE_PRIVATE)

    override var address: String?
        get() = file.getString("address", null)
        set(value) = file.edit { putString("address", value) }

    override var deviceToken: String?
        get() = file.getString("deviceToken", null)
        set(value) = file.edit { putString("deviceToken", value) }
}
