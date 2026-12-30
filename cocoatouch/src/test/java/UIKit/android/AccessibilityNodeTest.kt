package UIKit.android

import Foundation.CGRect
import Foundation.IndexPath
import Foundation.Selector
import UIKit.UIAccessibility
import UIKit.UIAccessibilityCustomAction
import UIKit.UIButton
import UIKit.UIControl
import UIKit.UILabel
import UIKit.UIModalPresentationStyle
import UIKit.UISwitch
import UIKit.UITableView
import UIKit.UITableViewCell
import UIKit.UITableViewDataSource
import UIKit.UITableViewDelegate
import UIKit.UITapGestureRecognizer
import UIKit.UITextField
import UIKit.UIView
import UIKit.UIViewController
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config


// What TalkBack is told about a view: its role, its state and only the actions it has. What it
// then says and where its focus lands on a device is not part of these tests. Values are made up.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AccessibilityNodeTest {

    private class Taps {

        var count = 0

        @Suppress("unused")
        fun tapped() {
            count += 1
        }
    }

    private class Rows : UITableViewDataSource, UITableViewDelegate {

        var selected: IndexPath? = null

        override fun tableViewNumberOfRowsInSection(tableView: UITableView, numberOfRowsInSection: Int): Int {
            return 3
        }

        override fun tableViewCellForRowAt(tableView: UITableView, cellForRowAt: IndexPath): UITableViewCell {
            val cell = UITableViewCell(style = UITableViewCell.CellStyle.default, reuseIdentifier = null)
            val label = UILabel(frame = CGRect(x = 16.0, y = 0.0, width = 200.0, height = 40.0))
            label.text = "Favorecido ${cellForRowAt.row + 1}"
            cell.contentView.addSubview(label)
            return cell
        }

        override fun tableViewDidSelectRowAt(tableView: UITableView, didSelectRowAt: IndexPath) {
            selected = didSelectRowAt
        }
    }

    // A screen that moves TalkBack's focus to its error when it appears.
    private class Failing : CountingController() {

        val title = UILabel()
        val error = UILabel()

        override fun loadView() {
            super.loadView()
            title.text = "Pagamento"
            error.text = "Saldo insuficiente"
            view.addSubview(title)
            view.addSubview(error)
        }

        override fun viewDidAppear(animated: Boolean) {
            super.viewDidAppear(animated)
            UIAccessibility.post(notification = UIAccessibility.Notification.screenChanged, argument = error)
        }
    }

    private var controller: ActivityController<UIActivity>? = null
    private val taps = Taps()

    @Before
    fun setUp() {
        resetProcess()
    }

    @After
    fun tearDown() {
        controller?.pause()?.stop()?.destroy()
        resetProcess()
    }

    private fun node(view: View): AccessibilityNodeInfo {
        return view.createAccessibilityNodeInfo()
    }

    // The Activity with root on show in a visible window, and TalkBack on.
    private fun show(root: UIViewController) {
        val launched = launchActivity()
        launched.start().resume().visible()
        controller = launched
        makeWindowVisible(launched.get())
        val manager = RuntimeEnvironment.getApplication().getSystemService(AccessibilityManager::class.java)
        Shadows.shadowOf(manager).setEnabled(true)
        Shadows.shadowOf(manager).setTouchExplorationEnabled(true)
        showWindow(root)
    }

    private fun offersClick(info: AccessibilityNodeInfo): Boolean {
        return info.actionList.contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK)
    }

    private fun click(view: UIView): Boolean {
        return view.widget.performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, null)
    }

    @Test
    fun aTextThatOnlyReadsOffersNoClick() {
        val label = UILabel()
        label.text = "Saldo disponível"

        val info = node(label.widget)

        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_YES, label.widget.importantForAccessibility)
        assertEquals("android.widget.TextView", info.className)
        assertEquals("Saldo disponível", info.contentDescription.toString())
        assertFalse(info.isClickable)
        assertFalse(offersClick(info))
    }

    @Test
    fun aTextInsideSomethingTappableOffersTheTap() {
        val row = UIView()
        val label = UILabel()
        label.text = "Extrato"
        row.addSubview(label)
        row.addGestureRecognizer(UITapGestureRecognizer(target = taps, action = Selector("tapped")))

        val info = node(label.widget)

        assertTrue(info.isClickable)
        assertTrue(offersClick(info))
        assertTrue(click(label))
        assertEquals(1, taps.count)
    }

    @Test
    fun aButtonIsAButtonAndADisabledOneOffersNothing() {
        val button = UIButton(type = UIButton.ButtonType.system)
        button.setTitle("Continuar", `for` = UIControl.State.normal)
        button.addTarget(taps, action = Selector("tapped"), `for` = UIControl.Event.touchUpInside)

        val enabled = node(button.widget)
        assertEquals("android.widget.Button", enabled.className)
        assertEquals("Continuar", enabled.contentDescription.toString())
        assertTrue(enabled.isEnabled)
        assertTrue(enabled.isClickable)
        assertTrue(offersClick(enabled))
        assertTrue(click(button))
        assertEquals(1, taps.count)

        button.isEnabled = false
        val disabled = node(button.widget)
        assertEquals("android.widget.Button", disabled.className)
        assertFalse(disabled.isEnabled)
        assertFalse(offersClick(disabled))
    }

    @Test
    fun aSwitchIsCheckedOrNotAndNeverOneOrZero() {
        val switch = UISwitch()
        switch.accessibilityLabel = "Notificar por e-mail"
        switch.addTarget(taps, action = Selector("tapped"), `for` = UIControl.Event.valueChanged)

        val off = node(switch.widget)
        assertEquals("android.widget.Switch", off.className)
        assertEquals("Notificar por e-mail", off.contentDescription.toString())
        assertNull(off.stateDescription)
        assertTrue(off.isCheckable)
        assertFalse(off.isChecked)
        assertTrue(offersClick(off))

        assertTrue(click(switch))

        assertTrue(switch.isOn)
        assertEquals(1, taps.count)
        assertEquals("1", switch.accessibilityValue)
        val on = node(switch.widget)
        assertTrue(on.isChecked)
        assertNull(on.stateDescription)

        switch.isEnabled = false
        val disabled = node(switch.widget)
        assertFalse(disabled.isEnabled)
        assertFalse(offersClick(disabled))
        assertTrue(disabled.isChecked)
    }

    @Test
    fun customActionsStayOnAnyElement() {
        var copies = 0
        val label = UILabel()
        label.text = "00000000-0000-4000-8000-000000000000"
        label.accessibilityCustomActions = listOf(UIAccessibilityCustomAction(name = "Copiar") {
            copies += 1
            true
        })

        val info = node(label.widget)
        val action = info.actionList.single { it.label?.toString() == "Copiar" }

        assertFalse(offersClick(info))
        assertTrue(label.widget.performAccessibilityAction(action.id, null))
        assertEquals(1, copies)
    }

    @Test
    fun aFieldKeepsAndroidsOwnNode() {
        val field = UITextField()
        field.accessibilityLabel = "Senha do cartão"
        field.isSecureTextEntry = true
        field.text = "4321"
        val root = CountingController()
        root.view.addSubview(field)
        // Android describes a view only in a window.
        show(root)
        val native = field.widget.nativeView!!

        val info = node(native)

        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, field.widget.importantForAccessibility)
        assertTrue(native.isImportantForAccessibility)
        assertEquals("android.widget.EditText", info.className)
        assertEquals("Senha do cartão", info.contentDescription.toString())
        assertTrue(info.isEditable)
        assertTrue(info.isEnabled)
        assertTrue(info.isPassword)
        assertFalse(info.text?.toString().orEmpty().contains("4321"))

        field.isEnabled = false
        assertFalse(node(native).isEnabled)
    }

    @Test
    fun aRowThatSelectsOffersTheTapAndIsSelectedByIt() {
        val rows = Rows()
        val root = CountingController()
        val table = UITableView(frame = root.view.bounds, style = UITableView.Style.plain)
        table.rowHeight = 44.0
        table.dataSource = rows
        table.delegate = rows
        root.view.addSubview(table)
        show(root)
        idle()
        val path = IndexPath(row = 1, section = 0)
        val label = table.cellForRow(at = path)!!.contentView.subviews.first { it is UILabel }

        assertTrue(node(label.widget).isClickable)
        assertTrue(click(label))
        assertEquals(path, rows.selected)

        table.allowsSelection = false
        assertFalse(node(label.widget).isClickable)
        assertFalse(click(label))
    }

    @Test
    fun aScreenThatMovesTheFocusItselfKeepsIt() {
        val root = CountingController()
        show(root)
        val sheet = Failing()
        sheet.modalPresentationStyle = UIModalPresentationStyle.pageSheet

        root.present(sheet, animated = false)
        idle()

        assertTrue(sheet.error.widget.hasAccessibilityFocus)
        assertFalse(sheet.title.widget.hasAccessibilityFocus)
    }

    @Test
    fun aSheetOverASheetCoversItToo() {
        val hidden = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        val root = CountingController()
        show(root)
        val under = CountingController()
        val over = CountingController()
        under.modalPresentationStyle = UIModalPresentationStyle.pageSheet
        over.modalPresentationStyle = UIModalPresentationStyle.pageSheet
        root.present(under, animated = false)
        idle()
        under.present(over, animated = false)
        idle()
        val container = under.presentationController!!.containerView!!

        assertEquals(hidden, root.view.widget.importantForAccessibility)
        assertEquals(hidden, container.widget.importantForAccessibility)

        over.dismiss(animated = false)
        idle()

        assertEquals(hidden, root.view.widget.importantForAccessibility)
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, container.widget.importantForAccessibility)

        under.dismiss(animated = false)
        idle()

        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, root.view.widget.importantForAccessibility)
    }

    @Test
    fun whatASheetCoversIsNotThereAndFocusComesBack() {
        val root = CountingController()
        val open = UIButton(type = UIButton.ButtonType.system)
        open.setTitle("Detalhes", `for` = UIControl.State.normal)
        root.view.addSubview(open)
        show(root)
        assertTrue(open.widget.takeAccessibilityFocus())
        idle()
        assertTrue(open.widget.hasAccessibilityFocus)
        val sheet = CountingController()
        val title = UILabel()
        title.text = "Detalhes do pagamento"
        sheet.view.addSubview(title)
        sheet.modalPresentationStyle = UIModalPresentationStyle.pageSheet

        root.present(sheet, animated = false)
        idle()

        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS, root.view.widget.importantForAccessibility)
        assertTrue(title.widget.hasAccessibilityFocus)
        assertFalse(open.widget.hasAccessibilityFocus)

        sheet.dismiss(animated = false)
        idle()

        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, root.view.widget.importantForAccessibility)
        assertTrue(open.widget.hasAccessibilityFocus)
    }
}
