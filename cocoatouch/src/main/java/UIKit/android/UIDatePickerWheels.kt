package UIKit.android

import Foundation.*
import UIKit.UIDatePicker
import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.NumberPicker


// The wheels of a UIDatePicker: day, month and year for a date, hour and minute for a time, read
// in the picker's time zone. Minutes step by the picker's minuteInterval.
@SuppressLint("ViewConstructor")
internal class UIDatePickerWheels(
    context: Context,
    private val picker: UIDatePicker,
    showsDate: Boolean,
    showsTime: Boolean
) : LinearLayout(context) {

    private val day = if (showsDate) wheel(1, 31) else null
    private val month = if (showsDate) wheel(1, 12) else null
    private val year = if (showsDate) wheel(1900, 2100) else null
    private val hour = if (showsTime) wheel(0, 23) else null
    private val minute = if (showsTime) wheel(0, 59) else null
    private var isShowing = false

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        for (wheel in listOfNotNull(day, month, year, hour, minute)) {
            addView(wheel, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
            wheel.setOnValueChangedListener { _, _, _ -> picked() }
        }
    }

    fun show(date: Date) {
        isShowing = true
        try {
            val zoned = zoned(date)
            day?.value = zoned.get(java.util.Calendar.DAY_OF_MONTH)
            month?.value = zoned.get(java.util.Calendar.MONTH) + 1
            year?.value = zoned.get(java.util.Calendar.YEAR)
            hour?.value = zoned.get(java.util.Calendar.HOUR_OF_DAY)
            val step = picker.minuteInterval
            minute?.let { wheel ->
                val count = 60 / step
                wheel.displayedValues = null
                wheel.minValue = 0
                wheel.maxValue = count - 1
                wheel.displayedValues = Array(count) { String.format(java.util.Locale.ROOT, "%02d", it * step) }
                wheel.value = zoned.get(java.util.Calendar.MINUTE) / step
            }
        } finally {
            isShowing = false
        }
    }

    private fun picked() {
        if (isShowing) {
            return
        }
        val zoned = zoned(picker.date)
        year?.let { zoned.set(java.util.Calendar.YEAR, it.value) }
        month?.let { zoned.set(java.util.Calendar.MONTH, it.value - 1) }
        day?.let { zoned.set(java.util.Calendar.DAY_OF_MONTH, minOf(it.value, zoned.getActualMaximum(java.util.Calendar.DAY_OF_MONTH))) }
        hour?.let { zoned.set(java.util.Calendar.HOUR_OF_DAY, it.value) }
        minute?.let { zoned.set(java.util.Calendar.MINUTE, it.value * picker.minuteInterval) }
        zoned.set(java.util.Calendar.SECOND, 0)
        zoned.set(java.util.Calendar.MILLISECOND, 0)
        picker.pickedByPerson(Date(timeIntervalSince1970 = zoned.timeInMillis / 1000.0))
    }

    private fun zoned(date: Date): java.util.Calendar {
        val zoned = java.util.Calendar.getInstance(picker.shownTimeZone)
        zoned.timeInMillis = (date.timeIntervalSince1970 * 1000).toLong()
        return zoned
    }

    private fun wheel(low: Int, high: Int): NumberPicker {
        val wheel = NumberPicker(context)
        wheel.minValue = low
        wheel.maxValue = high
        wheel.wrapSelectorWheel = true
        wheel.descendantFocusability = FOCUS_BLOCK_DESCENDANTS
        return wheel
    }
}
