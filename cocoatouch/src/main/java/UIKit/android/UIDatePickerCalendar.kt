package UIKit.android

import Foundation.*
import UIKit.UIDatePicker
import android.annotation.SuppressLint
import android.content.Context
import android.widget.CalendarView


// The month calendar of an inline UIDatePicker. Android's calendar works in the device's time
// zone; the picker's day (in its own time zone) is shown as that day there, and a picked day keeps
// the picker's time of day.
@SuppressLint("ViewConstructor")
internal class UIDatePickerCalendar(context: Context, private val picker: UIDatePicker) : CalendarView(context) {

    private var isShowing = false

    init {
        setOnDateChangeListener { _, year, month, day ->
            if (isShowing) {
                return@setOnDateChangeListener
            }
            picker.pickedByPerson(onDay(year, month, day))
        }
    }

    fun show(date: Date) {
        isShowing = true
        try {
            val low = picker.minimumDate
            val high = picker.maximumDate
            minDate = if (low != null) deviceMillis(low) else DEFAULT_MIN
            maxDate = if (high != null) deviceMillis(high) else DEFAULT_MAX
            setDate(deviceMillis(date), false, false)
        } finally {
            isShowing = false
        }
    }

    // Noon, on the device's clock, of the picker's day of date.
    private fun deviceMillis(date: Date): Long {
        val zoned = java.util.Calendar.getInstance(picker.shownTimeZone)
        zoned.timeInMillis = (date.timeIntervalSince1970 * 1000).toLong()
        val device = java.util.Calendar.getInstance()
        device.clear()
        device.set(zoned.get(java.util.Calendar.YEAR), zoned.get(java.util.Calendar.MONTH), zoned.get(java.util.Calendar.DAY_OF_MONTH), 12, 0)
        return device.timeInMillis
    }

    // The picker's date moved to this day, at the same time of day in the picker's time zone.
    private fun onDay(year: Int, month: Int, day: Int): Date {
        val zoned = java.util.Calendar.getInstance(picker.shownTimeZone)
        zoned.timeInMillis = (picker.date.timeIntervalSince1970 * 1000).toLong()
        zoned.set(year, month, day)
        return Date(timeIntervalSince1970 = zoned.timeInMillis / 1000.0)
    }

    private companion object {
        // CalendarView's own limits (1900 to 2100).
        const val DEFAULT_MIN = -2208988800000L
        const val DEFAULT_MAX = 4133980799999L
    }
}
