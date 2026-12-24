package com.dodo.driver.car

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.SessionInfo
import androidx.car.app.validation.HostValidator
import com.dodo.driver.BuildConfig
import com.dodo.driver.server

/** Where Android Auto enters. */
class DodoCarAppService : CarAppService() {

    /** Released versions talk only to Google's own car screens. The debug version also to test ones. */
    override fun createHostValidator(): HostValidator =
        if (BuildConfig.DEBUG) {
            HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        } else {
            HostValidator.Builder(applicationContext)
                .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample)
                .build()
        }

    override fun onCreateSession(sessionInfo: SessionInfo): Session = object : Session() {

        override fun onCreateScreen(intent: Intent): Screen {
            val drive = Drive(carContext.server, whereIsTheCar = { lastKnownPoint(carContext) })
            drive.follow(lifecycle)
            return HomeScreen(carContext, drive)
        }
    }
}
