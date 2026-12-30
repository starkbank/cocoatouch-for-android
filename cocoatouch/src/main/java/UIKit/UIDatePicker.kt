package UIKit

import Foundation.*
import UIKit.android.UIDatePickerCalendar
import UIKit.android.UIDatePickerWheels
import UIKit.android.makeRect
import UIKit.android.makeSize
import java.text.DateFormat
import kotlin.math.max
import kotlin.math.min


// UIKit's date picker. Its look follows the resolved style, as on iOS:
// - inline, for a date: a month calendar (Android's CalendarView);
// - wheels (and inline for a time): hour and minute wheels;
// - compact (and automatic): a grey pill with the date or time that opens a card with the inline
//   calendar or the wheels over the screen, as UIKit's compact picker does.
// `date` keeps the time of day it was given in date mode, and stays between minimumDate and
// maximumDate. valueChanged is sent only for the person's choices.
open class UIDatePicker : UIControl {

    private var dateStorage = Date()
    private var shownStyle: UIDatePickerStyle? = null
    private var shownMode: Mode? = null
    private var calendarView: UIDatePickerCalendar? = null
    private var wheels: UIDatePickerWheels? = null
    private var pillView: UIView? = null
    private var pillLabel: UILabel? = null
    private var popover: UIView? = null
    private var accessibilityElementStorage: Boolean? = null

    constructor(frame: CGRect) : super(frame) {
        setUp()
    }

    constructor() : this(frame = CGRect.zero)

    constructor(coder: NSCoder) : super(coder) {
        setUp()
    }

    private fun setUp() {
        widget.accessibilityDidChange()
    }

    //
    // Value
    //
    open var date: Date
        get() {
            return dateStorage
        }
        set(value) {
            dateStorage = clamped(value)
            dateDidChange()
        }

    open fun setDate(date: Date, animated: Boolean) {
        this.date = date
    }

    open var minimumDate: Date? = null
        set(value) {
            field = value
            dateStorage = clamped(dateStorage)
            dateDidChange()
        }

    open var maximumDate: Date? = null
        set(value) {
            field = value
            dateStorage = clamped(dateStorage)
            dateDidChange()
        }

    open var datePickerMode: Mode = Mode.dateAndTime
        set(value) {
            field = value
            lookDidChange()
        }

    open var preferredDatePickerStyle: UIDatePickerStyle = UIDatePickerStyle.automatic
        set(value) {
            field = value
            lookDidChange()
        }

    // The style shown: automatic is compact, as on iOS 14 and later.
    open val datePickerStyle: UIDatePickerStyle
        get() {
            if (preferredDatePickerStyle == UIDatePickerStyle.automatic) {
                return UIDatePickerStyle.compact
            }
            return preferredDatePickerStyle
        }

    open var locale: Locale? = null
        set(value) {
            field = value
            dateDidChange()
        }

    // Swift's `Calendar!`: never null here.
    open var calendar: Calendar = Calendar.current
        set(value) {
            field = value
            dateDidChange()
        }

    open var timeZone: TimeZone? = null
        set(value) {
            field = value
            dateDidChange()
        }

    open var minuteInterval: Int = 1
        set(value) {
            field = max(1, min(30, value))
            lookDidChange()
        }

    open var roundsToMinuteInterval: Boolean = true

    //
    // Size
    //
    override val intrinsicContentSize: CGSize
        get() {
            return naturalSize()
        }

    override fun sizeThatFits(size: CGSize): CGSize {
        val natural = naturalSize()
        if (datePickerStyle == UIDatePickerStyle.compact) {
            return natural
        }
        return makeSize(max(natural.width, if (size.width > 0 && size.width < 1e7) size.width else 0.0), natural.height)
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        build()
        placePill()
    }

    override fun didMoveToWindow() {
        super.didMoveToWindow()
        build()
        if (window == null) {
            closePopover()
        }
    }

    override fun tintColorDidChange() {
        super.tintColorDidChange()
        calendarView?.invalidate()
    }

    override fun traitCollectionDidChange(previousTraitCollection: UITraitCollection?) {
        super.traitCollectionDidChange(previousTraitCollection)
        refreshPill()
    }

    //
    // Compact: a tap opens the card
    //
    override fun endTracking(touch: UITouch?, with: UIEvent?) {
        super.endTracking(touch, with = with)
        val point = touch?.location(`in` = this) ?: return
        if (datePickerStyle != UIDatePickerStyle.compact || !point(inside = point, with = with)) {
            return
        }
        openPopover()
    }

    override var isAccessibilityElement: Boolean
        get() {
            return accessibilityElementStorage ?: (datePickerStyle == UIDatePickerStyle.compact)
        }
        set(value) {
            accessibilityElementStorage = value
            super.isAccessibilityElement = value
        }

    override var accessibilityValue: String?
        get() {
            return super.accessibilityValue ?: shownText()
        }
        set(value) {
            super.accessibilityValue = value
        }

    override fun accessibilityActivate(): Boolean {
        if (datePickerStyle != UIDatePickerStyle.compact || !isEnabled) {
            return false
        }
        openPopover()
        return true
    }

    //
    // Called by the native views when the person picks
    //
    internal fun pickedByPerson(date: Date) {
        val chosen = clamped(rounded(date))
        if (chosen == dateStorage) {
            return
        }
        dateStorage = chosen
        dateDidChange()
        sendActions(`for` = UIControl.Event.valueChanged)
    }

    internal val shownTimeZone: java.util.TimeZone
        get() {
            return (timeZone ?: calendar.timeZone).javaZone
        }

    internal val shownLocale: java.util.Locale
        get() {
            return (locale ?: calendar.locale ?: Locale.current).javaLocale
        }

    //
    // Privates
    //
    private fun naturalSize(): CGSize {
        return when (datePickerStyle) {
            UIDatePickerStyle.inline -> if (datePickerMode == Mode.time) makeSize(320.0, 216.0) else makeSize(320.0, 330.0)
            UIDatePickerStyle.wheels -> makeSize(320.0, 216.0)
            else -> {
                val text = shownText()
                val width = NSString(text).size(withAttributes = mapOf(NSAttributedString.Key.font to pillFont)).width
                // Taller than UIKit's pill when the system's font size makes its text taller.
                makeSize(width + pillPadding * 2, maxOf(pillHeight, pillFont.lineHeight + pillPadding))
            }
        }
    }

    private fun clamped(date: Date): Date {
        val low = minimumDate
        if (low != null && date < low) {
            return low
        }
        val high = maximumDate
        if (high != null && date > high) {
            return high
        }
        return date
    }

    private fun rounded(date: Date): Date {
        if (minuteInterval <= 1 || !roundsToMinuteInterval || datePickerMode == Mode.date) {
            return date
        }
        val step = minuteInterval * 60.0
        val offset = shownTimeZone.getOffset((date.timeIntervalSince1970 * 1000).toLong()) / 1000.0
        val local = date.timeIntervalSince1970 + offset
        return Date(timeIntervalSince1970 = Math.round(local / step) * step - offset)
    }

    private fun dateDidChange() {
        calendarView?.show(dateStorage)
        wheels?.show(dateStorage)
        refreshPill()
        widget.accessibilityDidChange()
    }

    private fun lookDidChange() {
        invalidateIntrinsicContentSize()
        setNeedsLayout()
        build()
    }

    // Puts up what the style and mode show, once the picker is in a window (Android's pickers need
    // a themed, attached context; nothing of them is made by a constructor).
    private fun build() {
        val style = datePickerStyle
        val mode = datePickerMode
        if (style == shownStyle && mode == shownMode) {
            return
        }
        if (style != UIDatePickerStyle.compact && window == null && superview == null) {
            return
        }
        shownStyle = style
        shownMode = mode
        calendarView = null
        wheels = null
        widget.removeNativeView()
        pillView?.removeFromSuperview()
        pillView = null
        pillLabel = null
        widget.forwardsTouchesToNativeView = true
        when {
            style == UIDatePickerStyle.compact -> buildPill()
            style == UIDatePickerStyle.inline && mode != Mode.time -> buildCalendar()
            else -> buildWheels()
        }
        dateDidChange()
    }

    private fun buildCalendar() {
        val themed = android.view.ContextThemeWrapper(widget.context, com.starkbank.cocoatouch.R.style.cocoatouch_DatePickerCalendar)
        val view = runCatching { UIDatePickerCalendar(themed, this) }.getOrNull()
        if (view == null) {
            return buildWheels()
        }
        calendarView = view
        widget.installNativeView(view, isAccessible = true)
    }

    private fun buildWheels() {
        val view = UIDatePickerWheels(widget.context, this, showsDate = datePickerMode != Mode.time, showsTime = datePickerMode != Mode.date)
        wheels = view
        widget.installNativeView(view, isAccessible = true)
    }

    private fun buildPill() {
        widget.forwardsTouchesToNativeView = false
        val pill = UIView()
        pill.isUserInteractionEnabled = false
        pill.backgroundColor = UIColor(red = 118.0 / 255, green = 118.0 / 255, blue = 128.0 / 255, alpha = 0.12)
        pill.layer.cornerRadius = 6.0
        val label = UILabel()
        label.font = pillFont
        label.textAlignment = NSTextAlignment.center
        label.isAccessibilityElement = false
        pill.addSubview(label)
        insertSubview(pill, at = 0)
        pillView = pill
        pillLabel = label
        refreshPill()
    }

    private fun refreshPill() {
        val label = pillLabel ?: return
        label.text = shownText()
        label.textColor = if (popover != null) (tintColor ?: UIView.defaultTintColor) else UIColor.label
        invalidateIntrinsicContentSize()
        placePill()
    }

    private fun placePill() {
        val pill = pillView ?: return
        val size = naturalSize()
        val bounds = bounds
        val x = when (contentHorizontalAlignment) {
            UIControl.ContentHorizontalAlignment.left, UIControl.ContentHorizontalAlignment.leading -> 0.0
            UIControl.ContentHorizontalAlignment.right, UIControl.ContentHorizontalAlignment.trailing -> bounds.width - size.width
            else -> (bounds.width - size.width) / 2
        }
        pill.frame = makeRect(x, (bounds.height - size.height) / 2, size.width, size.height)
        pillLabel?.frame = makeRect(0.0, 0.0, size.width, size.height)
    }

    private fun shownText(): String {
        val style = when (datePickerMode) {
            Mode.time -> DateFormat.getTimeInstance(DateFormat.SHORT, shownLocale)
            Mode.date, Mode.yearAndMonth -> DateFormat.getDateInstance(DateFormat.MEDIUM, shownLocale)
            else -> DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, shownLocale)
        }
        style.timeZone = shownTimeZone
        return style.format(java.util.Date((dateStorage.timeIntervalSince1970 * 1000).toLong()))
    }

    // The card the compact picker opens: the inline calendar (a date) or the wheels (a time), over
    // a clear layer that closes it when tapped outside.
    private fun openPopover() {
        if (popover != null) {
            return
        }
        val root = rootView()
        val overlay = UIButton(type = UIButton.ButtonType.custom)
        overlay.frame = root.bounds
        overlay.autoresizingMask = UIView.AutoresizingMask(UIView.AutoresizingMask.flexibleWidth, UIView.AutoresizingMask.flexibleHeight)
        overlay.addTarget(this, action = Selector("closePopover"), `for` = UIControl.Event.touchUpInside)
        val picker = UIDatePicker()
        picker.datePickerMode = datePickerMode
        picker.preferredDatePickerStyle = if (datePickerMode == Mode.time) UIDatePickerStyle.wheels else UIDatePickerStyle.inline
        picker.locale = locale
        picker.calendar = calendar
        picker.timeZone = timeZone
        picker.minuteInterval = minuteInterval
        picker.minimumDate = minimumDate
        picker.maximumDate = maximumDate
        picker.date = date
        picker.tintColor = tintColor
        picker.overrideUserInterfaceStyle = traitCollection.userInterfaceStyle
        picker.addTarget(this, action = Selector("popoverPicked"), `for` = UIControl.Event.valueChanged)
        val size = picker.sizeThatFits(makeSize(0.0, 0.0))
        val card = UIView()
        card.backgroundColor = if (traitCollection.userInterfaceStyle == UIUserInterfaceStyle.dark) UIColor(white = 0.17, alpha = 1.0) else UIColor.white
        card.layer.cornerRadius = 13.0
        card.layer.shadowOpacity = 0.15f
        card.layer.shadowRadius = 20.0
        card.layer.shadowOffset = makeSize(0.0, 6.0)
        val anchor = convert(bounds, to = root)
        val margin = 8.0
        val x = min(max(margin, anchor.midX - size.width / 2), root.bounds.width - size.width - margin)
        val below = anchor.maxY + margin
        val y = if (below + size.height <= root.bounds.height - margin) below else max(margin, anchor.minY - margin - size.height)
        card.frame = makeRect(x, y, size.width, size.height)
        picker.frame = makeRect(0.0, 0.0, size.width, size.height)
        card.addSubview(picker)
        overlay.addSubview(card)
        root.addSubview(overlay)
        popover = overlay
        refreshPill()
    }

    private fun popoverPicked(sender: UIDatePicker) {
        pickedByPerson(sender.date)
    }

    private fun closePopover() {
        val overlay = popover ?: return
        popover = null
        overlay.removeFromSuperview()
        refreshPill()
    }

    //
    // Nested types
    //
    enum class Mode(val rawValue: Int) {
        time(0),
        date(1),
        dateAndTime(2),
        countDownTimer(3),
        yearAndMonth(4);

        companion object {
            operator fun invoke(rawValue: Int): Mode? = entries.firstOrNull { it.rawValue == rawValue }
        }
    }

    private companion object {
        val pillFont: UIFont
            get() = UIFont.systemFont(ofSize = 17.0)

        const val pillPadding = 11.0
        const val pillHeight = 34.0
    }
}


// Backticked only in the declaration, where an entry named `inline` reads as a modifier; callers write `UIDatePickerStyle.inline`.
enum class UIDatePickerStyle(val rawValue: Int) {
    automatic(0),
    wheels(1),
    compact(2),
    `inline`(3);

    companion object {
        operator fun invoke(rawValue: Int): UIDatePickerStyle? = entries.firstOrNull { it.rawValue == rawValue }
    }
}
