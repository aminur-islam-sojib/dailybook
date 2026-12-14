package app.daybook.ui

import android.app.DatePickerDialog
import android.content.Context
import app.daybook.R
import app.daybook.lib.Dates
import java.util.Calendar

/**
 * Android's own date picker dialog. Weeks start on Saturday; future days
 * can't be picked; "Today" jumps back.
 */
fun pickDate(context: Context, current: Int, onPick: (Int) -> Unit) {
    val d = Dates.fromEpochDay(current)
    val dialog = DatePickerDialog(context, R.style.DatePickerTheme, { _, y, m, dayOfMonth ->
        onPick(Dates.toEpochDay(y, m + 1, dayOfMonth))
    }, d.year, d.month - 1, d.day)
    dialog.datePicker.maxDate = System.currentTimeMillis()
    dialog.datePicker.firstDayOfWeek = Calendar.SATURDAY
    dialog.setButton(DatePickerDialog.BUTTON_NEUTRAL, "Today") { _, _ -> onPick(Dates.today()) }
    dialog.show()
}
