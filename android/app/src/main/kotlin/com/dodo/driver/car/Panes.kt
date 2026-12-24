package com.dodo.driver.car

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.HostException
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.CarColor
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.core.net.toUri
import com.dodo.driver.Lot
import com.dodo.driver.Point

/**
 * A few facts and at most two buttons. Values that change go in the second part of a fact: the car
 * counts a new title as another screen, and allows only five.
 *
 * The old way to set a title is used on purpose, because older cars do not know the new one.
 */
@Suppress("DEPRECATION")
fun pane(title: String, facts: List<Pair<String, String>>, actions: List<Action> = emptyList()): Template {
    val pane = Pane.Builder()
    facts.forEach { (name, value) -> pane.addRow(Row.Builder().setTitle(name).addText(value).build()) }
    actions.forEach(pane::addAction)
    return PaneTemplate.Builder(pane.build()).setTitle(title).setHeaderAction(Action.BACK).build()
}

fun action(title: String, isMain: Boolean = false, onClick: () -> Unit): Action =
    Action.Builder().setTitle(title).setOnClickListener(onClick)
        .apply { if (isMain) setBackgroundColor(CarColor.BLUE) }
        .build()

/** Goes home first, so the way back is always one step. */
fun Screen.showOnly(next: Screen) {
    screenManager.popToRoot()
    screenManager.push(next)
}

fun Screen.toast(text: String) = CarToast.makeText(carContext, text, CarToast.LENGTH_LONG).show()

/** Null when nobody has said where the lot is. */
fun navigationTo(lot: Lot): Uri? = navigationTo(lot.location, lot.address)

private fun navigationTo(point: Point?, address: String?): Uri? = when {
    point != null -> "geo:${point.latitude},${point.longitude}".toUri()
    address != null -> "geo:0,0?q=${Uri.encode(address)}".toUri()
    else -> null
}

/** Hands over to Google Maps, Waze or whatever the driver uses. */
fun Screen.navigate(to: Uri) {
    try {
        carContext.startCarApp(Intent(CarContext.ACTION_NAVIGATE, to))
    } catch (_: HostException) {
        toast("Няма приложение за навигация")
    } catch (_: ActivityNotFoundException) {
        toast("Няма приложение за навигация")
    }
}
