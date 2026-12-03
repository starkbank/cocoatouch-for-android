package UIKit.autolayout

import Foundation.*
import UIKit.NSLayoutConstraint.Attribute
import UIKit.NSLayoutConstraint.Relation
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.math.ceil


class LayoutEngineTest {

    private val logged = ArrayList<String>()
    private var previousLogger: (String) -> Unit = {}

    @Before
    fun captureLogs() {
        previousLogger = conflictLogger
        conflictLogger = { logged.add(it) }
    }

    @After
    fun restoreLogs() {
        conflictLogger = previousLogger
    }

    @Test
    fun centersAViewByItsIntrinsicSize() {
        val root = FakeView("root", rect(0.0, 0.0, 300.0, 200.0))
        val child = root.add(FakeView("child"))
        child.intrinsic = CGSize(width = 100.0, height = 40.0)
        constrain(child, Attribute.centerX, second = root)
        constrain(child, Attribute.centerY, second = root)
        layout(root)
        assertEquals(rect(100.0, 80.0, 100.0, 40.0), child.frame)
    }

    @Test
    fun anInequalityLimitsAViewThatWouldOverflow() {
        val root = FakeView("root", rect(0.0, 0.0, 300.0, 200.0))
        val label = root.add(FakeView("label"))
        label.intrinsic = CGSize(width = 500.0, height = 20.0)
        constrain(label, Attribute.leading, second = root, constant = 16.0)
        constrain(label, Attribute.top, second = root, constant = 10.0)
        constrain(label, Attribute.trailing, Relation.lessThanOrEqual, second = root, constant = -16.0)
        layout(root)
        assertEquals(rect(16.0, 10.0, 268.0, 20.0), label.frame)
        label.intrinsic = CGSize(width = 100.0, height = 20.0)
        layout(root)
        assertEquals(rect(16.0, 10.0, 100.0, 20.0), label.frame)
    }

    @Test
    fun theLowerHuggingStretchesAndTheLowerCompressionShrinks() {
        val root = FakeView("root", rect(0.0, 0.0, 300.0, 100.0))
        val first = root.add(FakeView("first"))
        val second = root.add(FakeView("second"))
        first.layoutState.hugging[0] = 251f
        first.layoutState.compressionResistance[0] = 751f
        first.intrinsic = CGSize(width = 50.0, height = 20.0)
        second.intrinsic = CGSize(width = 50.0, height = 20.0)
        constrain(first, Attribute.leading, second = root)
        constrain(second, Attribute.leading, second = first, secondAttribute = Attribute.trailing)
        constrain(second, Attribute.trailing, second = root)
        constrain(first, Attribute.top, second = root)
        constrain(second, Attribute.top, second = root)
        layout(root)
        assertEquals(50.0, first.frame.size.width, 0.0)
        assertEquals(rect(50.0, 0.0, 250.0, 20.0), second.frame)
        first.intrinsic = CGSize(width = 200.0, height = 20.0)
        second.intrinsic = CGSize(width = 200.0, height = 20.0)
        layout(root)
        assertEquals(200.0, first.frame.size.width, 0.0)
        assertEquals(rect(200.0, 0.0, 100.0, 20.0), second.frame)
    }

    @Test
    fun aStackFillsWithTheViewThatHugsLeast() {
        val stack = FakeView("stack", rect(0.0, 0.0, 300.0, 40.0))
        val items = arranged(stack, 2, width = 50.0, height = 20.0)
        items[0].layoutState.hugging[0] = 251f
        stack.arrangement = arrangement(items, spacing = 10.0)
        layout(stack)
        assertEquals(rect(0.0, 0.0, 50.0, 40.0), items[0].frame)
        assertEquals(rect(60.0, 0.0, 240.0, 40.0), items[1].frame)
    }

    @Test
    fun aStackDistributesEqually() {
        val stack = FakeView("stack", rect(0.0, 0.0, 300.0, 40.0))
        val items = arranged(stack, 3, width = 30.0, height = 20.0)
        stack.arrangement = arrangement(items, spacing = 15.0, distribution = StackDistribution.fillEqually)
        layout(stack)
        assertEquals(listOf(0.0, 105.0, 210.0), items.map { it.frame.origin.x })
        assertEquals(listOf(90.0, 90.0, 90.0), items.map { it.frame.size.width })
    }

    @Test
    fun aStackSpacesEquallyAndCentersEqually() {
        val stack = FakeView("stack", rect(0.0, 0.0, 300.0, 40.0))
        val items = arranged(stack, 3, width = 50.0, height = 20.0)
        stack.arrangement = arrangement(items, spacing = 8.0, distribution = StackDistribution.equalSpacing)
        layout(stack)
        assertEquals(listOf(0.0, 125.0, 250.0), items.map { it.frame.origin.x })
        items[0].intrinsic = CGSize(width = 20.0, height = 20.0)
        items[1].intrinsic = CGSize(width = 60.0, height = 20.0)
        items[2].intrinsic = CGSize(width = 20.0, height = 20.0)
        stack.arrangement = arrangement(items, spacing = 8.0, distribution = StackDistribution.equalCentering)
        layout(stack)
        assertEquals(listOf(0.0, 120.0, 280.0), items.map { it.frame.origin.x })
    }

    @Test
    fun aStackFillsProportionally() {
        val stack = FakeView("stack", rect(0.0, 0.0, 630.0, 40.0))
        val items = arranged(stack, 2, width = 100.0, height = 20.0)
        items[1].intrinsic = CGSize(width = 200.0, height = 20.0)
        stack.arrangement = arrangement(items, spacing = 30.0, distribution = StackDistribution.fillProportionally)
        layout(stack)
        assertEquals(rect(0.0, 0.0, 200.0, 40.0), items[0].frame)
        assertEquals(rect(230.0, 0.0, 400.0, 40.0), items[1].frame)
    }

    @Test
    fun aStackAlignsAcrossItsAxis() {
        val stack = FakeView("stack", rect(0.0, 0.0, 300.0, 100.0))
        val items = arranged(stack, 2, width = 50.0, height = 20.0)
        items[1].intrinsic = CGSize(width = 50.0, height = 40.0)
        stack.arrangement = arrangement(items, alignment = StackAlignment.center)
        layout(stack)
        assertEquals(listOf(40.0, 30.0), items.map { it.frame.origin.y })
        stack.arrangement = arrangement(items, alignment = StackAlignment.leading)
        layout(stack)
        assertEquals(listOf(0.0, 0.0), items.map { it.frame.origin.y })
        stack.arrangement = arrangement(items, alignment = StackAlignment.trailing)
        layout(stack)
        assertEquals(listOf(80.0, 60.0), items.map { it.frame.origin.y })
        assertEquals(listOf(20.0, 40.0), items.map { it.frame.size.height })
    }

    @Test
    fun aStackAlignsLastBaselinesAndHugsItsTallestView() {
        val root = FakeView("root", rect(0.0, 0.0, 300.0, 500.0))
        val stack = root.add(FakeView("stack"))
        constrain(stack, Attribute.leading, second = root)
        constrain(stack, Attribute.top, second = root)
        val items = arranged(stack, 2, width = 50.0, height = 40.0)
        items[0].baseline = 30.0
        items[1].intrinsic = CGSize(width = 50.0, height = 20.0)
        items[1].baseline = 15.0
        stack.arrangement = arrangement(items, spacing = 6.0, alignment = StackAlignment.lastBaseline)
        layout(root)
        assertEquals(rect(0.0, 0.0, 106.0, 40.0), stack.frame)
        assertEquals(rect(0.0, 0.0, 50.0, 40.0), items[0].frame)
        assertEquals(rect(56.0, 15.0, 50.0, 20.0), items[1].frame)
    }

    @Test
    fun aHiddenArrangedViewTakesNoRoomAndNoSpacing() {
        val root = FakeView("root", rect(0.0, 0.0, 100.0, 500.0))
        val stack = root.add(FakeView("stack"))
        constrain(stack, Attribute.leading, second = root)
        constrain(stack, Attribute.trailing, second = root)
        constrain(stack, Attribute.top, second = root)
        val items = arranged(stack, 3, width = 100.0, height = 20.0)
        items[1].intrinsic = CGSize(width = 100.0, height = 30.0)
        items[2].intrinsic = CGSize(width = 100.0, height = 40.0)
        stack.arrangement = arrangement(items, axis = StackAxis.vertical, spacing = 10.0)
        layout(root)
        assertEquals(110.0, stack.frame.size.height, 0.0)
        assertEquals(listOf(0.0, 30.0, 70.0), items.map { it.frame.origin.y })
        items[1].hidden = true
        layout(root)
        assertEquals(70.0, stack.frame.size.height, 0.0)
        assertEquals(rect(0.0, 30.0, 100.0, 40.0), items[2].frame)
    }

    @Test
    fun aWrappingViewGetsItsHeightForTheSolvedWidth() {
        val root = FakeView("root", rect(0.0, 0.0, 200.0, 500.0))
        val label = root.add(FakeView("label"))
        label.intrinsic = CGSize(width = 400.0, height = 20.0)
        label.heightForWidth = { width -> ceil(400.0 / width) * 20.0 }
        constrain(label, Attribute.leading, second = root)
        constrain(label, Attribute.trailing, second = root)
        constrain(label, Attribute.top, second = root)
        layout(root)
        assertEquals(rect(0.0, 0.0, 200.0, 40.0), label.frame)
        val questions = label.heightQuestions
        layout(root)
        assertEquals(questions, label.heightQuestions)
        root.frame = rect(0.0, 0.0, 100.0, 500.0)
        layout(root)
        assertEquals(rect(0.0, 0.0, 100.0, 80.0), label.frame)
    }

    @Test
    fun fittingSizeWrapsTheContentAndWritesNothing() {
        val cell = FakeView("cell")
        val label = cell.add(FakeView("label"))
        label.intrinsic = CGSize(width = 120.0, height = 20.0)
        for (attribute in listOf(Attribute.leading, Attribute.top)) {
            constrain(label, attribute, second = cell, constant = 16.0)
        }
        for (attribute in listOf(Attribute.trailing, Attribute.bottom)) {
            constrain(label, attribute, second = cell, constant = -16.0)
        }
        assertEquals(CGSize(width = 152.0, height = 52.0), fit(cell, CGSize(width = 0.0, height = 0.0), 50.0, 50.0))
        assertEquals(CGSize(width = 300.0, height = 52.0), fit(cell, CGSize(width = 300.0, height = 0.0), 1000.0, 50.0))
        label.heightForWidth = { width -> ceil(400.0 / width) * 20.0 }
        assertEquals(CGSize(width = 100.0, height = 152.0), fit(cell, CGSize(width = 100.0, height = 0.0), 1000.0, 50.0))
        assertEquals(0, label.frameWrites)
        assertEquals(0, cell.frameWrites)
        val solver = cell.layoutState.root!!.solver
        fit(cell, CGSize(width = 200.0, height = 0.0), 1000.0, 50.0)
        assertSame(solver, cell.layoutState.root!!.solver)
    }

    @Test
    fun anUnsatisfiableConstraintIsLoggedOnceAndBroken() {
        val root = FakeView("root", rect(0.0, 0.0, 300.0, 200.0))
        val child = root.add(FakeView("child"))
        constrain(child, Attribute.leading, second = root)
        constrain(child, Attribute.top, second = root)
        constrain(child, Attribute.height, constant = 10.0)
        constrain(child, Attribute.width, constant = 100.0)
        val conflicting = constrain(child, Attribute.width, constant = 200.0)
        conflicting.identifier = "tooWide"
        layout(root)
        layout(root)
        assertEquals(rect(0.0, 0.0, 100.0, 10.0), child.frame)
        assertEquals(1, logged.size)
        assertTrue(logged[0].contains("tooWide"))
    }

    @Test
    fun aConstantChangeIsIncremental() {
        val root = FakeView("root", rect(0.0, 0.0, 300.0, 200.0))
        val child = root.add(FakeView("child"))
        val leading = constrain(child, Attribute.leading, second = root, constant = 10.0)
        constrain(child, Attribute.top, second = root)
        constrain(child, Attribute.width, constant = 50.0)
        constrain(child, Attribute.height, constant = 50.0)
        layout(root)
        val solver = root.layoutState.root!!.solver
        leading.constant = 70.0
        layout(root)
        assertEquals(rect(70.0, 0.0, 50.0, 50.0), child.frame)
        leading.isActive = false
        constrain(child, Attribute.trailing, second = root)
        layout(root)
        assertEquals(rect(250.0, 0.0, 50.0, 50.0), child.frame)
        assertSame(solver, root.layoutState.root!!.solver)
    }

    @Test
    fun anAutoresizingViewFollowsItsSuperviewAndCarriesItsConstrainedSubviews() {
        // The holder is sized by the engine, so its old size is the base of the container's mask
        // (a frame set by code is autoresized by UIView itself before the pass).
        val root = FakeView("root", rect(0.0, 0.0, 300.0, 200.0))
        val holder = root.add(FakeView("holder"))
        for (attribute in listOf(Attribute.leading, Attribute.trailing, Attribute.top, Attribute.bottom)) {
            constrain(holder, attribute, second = root)
        }
        layout(root)
        val container = holder.add(FakeView("container", rect(10.0, 10.0, 280.0, 180.0)))
        container.translatesMask = true
        container.mask = AutoresizingFlags.flexibleWidth or AutoresizingFlags.flexibleHeight
        val content = container.add(FakeView("content"))
        for (attribute in listOf(Attribute.leading, Attribute.trailing, Attribute.top, Attribute.bottom)) {
            constrain(content, attribute, second = container)
        }
        layout(root)
        assertEquals(rect(0.0, 0.0, 280.0, 180.0), content.frame)
        assertEquals(0, container.frameWrites)
        root.frame = rect(0.0, 0.0, 400.0, 300.0)
        layout(root)
        assertEquals(rect(10.0, 10.0, 380.0, 280.0), container.frame)
        assertEquals(rect(0.0, 0.0, 380.0, 280.0), content.frame)
    }

    @Test
    fun aScrollViewsEdgesAreItsContentForWhatIsInside() {
        val root = FakeView("root", rect(0.0, 0.0, 320.0, 480.0))
        val scroll = root.add(FakeView("scroll"))
        scroll.isScroll = true
        for (attribute in listOf(Attribute.leading, Attribute.trailing, Attribute.top, Attribute.bottom)) {
            constrain(scroll, attribute, second = root)
        }
        val column = scroll.add(FakeView("column"))
        column.intrinsic = CGSize(width = -1.0, height = 1000.0)
        for (attribute in listOf(Attribute.leading, Attribute.trailing, Attribute.top, Attribute.bottom)) {
            constrain(column, attribute, second = scroll)
        }
        constrain(column, Attribute.width, second = scroll)
        layout(root)
        assertEquals(rect(0.0, 0.0, 320.0, 480.0), scroll.frame)
        assertEquals(rect(0.0, 0.0, 320.0, 1000.0), column.frame)
        val content = scroll.layoutState.systemGuides[GuideRole.content]!!.item
        assertEquals(CGSize(width = 320.0, height = 1000.0), content.layoutState.guideFrame!!.size)
    }

    @Test
    fun theKeyboardGuideFollowsTheKeyboardAndTheSafeArea() {
        val root = FakeView("root", rect(0.0, 0.0, 400.0, 800.0))
        root.safeArea = LayoutInsets(top = 0.0, left = 0.0, bottom = 34.0, right = 0.0)
        val button = root.add(FakeView("button"))
        val keyboard = systemGuide(root, GuideRole.keyboard)
        constrain(button, Attribute.leading, second = root)
        constrain(button, Attribute.width, constant = 100.0)
        constrain(button, Attribute.height, constant = 50.0)
        constrain(button, Attribute.bottom, second = keyboard, secondAttribute = Attribute.top, constant = -8.0)
        layout(root)
        assertEquals(708.0, button.frame.origin.y, 0.0)
        root.layoutState.keyboardFrame = rect(0.0, 500.0, 400.0, 300.0)
        layout(root)
        assertEquals(442.0, button.frame.origin.y, 0.0)
        assertEquals(rect(0.0, 500.0, 400.0, 300.0), keyboard.layoutState.guideFrame)
        root.layoutState.keyboardFrame = null
        layout(root)
        assertEquals(708.0, button.frame.origin.y, 0.0)
    }

    @Test
    fun marginsAndSafeAreaInsetTheirGuides() {
        val root = FakeView("root", rect(0.0, 0.0, 300.0, 600.0))
        root.margins = LayoutInsets(top = 0.0, left = 20.0, bottom = 0.0, right = 24.0)
        root.safeArea = LayoutInsets(top = 47.0, left = 0.0, bottom = 34.0, right = 0.0)
        val child = root.add(FakeView("child"))
        constrain(child, Attribute.leading, second = root, secondAttribute = Attribute.leadingMargin)
        constrain(child, Attribute.trailingMargin, second = root, secondAttribute = Attribute.trailingMargin)
        constrain(child, Attribute.top, second = systemGuide(root, GuideRole.safeArea))
        constrain(child, Attribute.bottom, second = systemGuide(root, GuideRole.safeArea))
        layout(root)
        assertEquals(rect(20.0, 47.0, 256.0, 519.0), child.frame)
    }

    @Test
    fun aConstraintWhoseViewLeftTheOwnerIsDeactivated() {
        val root = FakeView("root", rect(0.0, 0.0, 300.0, 200.0))
        val first = root.add(FakeView("first"))
        val second = root.add(FakeView("second"))
        val between = constrain(second, Attribute.leading, second = first, secondAttribute = Attribute.trailing)
        assertTrue(root.layoutState.constraints.contains(between))
        root.children.remove(second)
        second.parent = null
        layout(root)
        assertFalse(between.isActive)
        assertFalse(root.layoutState.constraints.contains(between))
    }

    @Test
    fun aScreenOfThreeHundredConstraintsLaysOutQuickly() {
        val root = FakeView("root", rect(0.0, 0.0, 375.0, 5000.0))
        var previous: FakeView? = null
        val tops = ArrayList<UIKit.NSLayoutConstraint>()
        for (index in 0 until 100) {
            val row = root.add(FakeView("row${index}"))
            row.intrinsic = CGSize(width = 200.0, height = 20.0)
            constrain(row, Attribute.leading, second = root, constant = 16.0)
            constrain(row, Attribute.trailing, Relation.lessThanOrEqual, second = root, constant = -16.0)
            val anchor = previous ?: root
            tops.add(constrain(row, Attribute.top, second = anchor, secondAttribute = if (previous == null) Attribute.top else Attribute.bottom, constant = 8.0))
            previous = row
        }
        val start = System.nanoTime()
        layout(root)
        val first = (System.nanoTime() - start) / 1.0e6
        assertEquals(8.0 + 99 * 28.0, previous!!.frame.origin.y, 0.0)
        var relayout = 0.0
        for (round in 0 until 20) {
            tops[0].constant = 8.0 + round
            val again = System.nanoTime()
            layout(root)
            relayout = (System.nanoTime() - again) / 1.0e6
        }
        assertEquals(27.0 + 99 * 28.0, previous.frame.origin.y, 0.0)
        println("300 constraints: first layout ${first} ms, relayout ${relayout} ms")
        assertTrue("relayout took ${relayout} ms", relayout < 50.0)
    }

    private fun layout(root: FakeView) {
        LayoutEngine.layoutItems(root, scale = 2.0)
    }

    private fun fit(root: FakeView, target: CGSize, horizontal: Double, vertical: Double): CGSize {
        return LayoutEngine.fitItems(root, target, horizontal, vertical, scale = 2.0)
    }

    private fun arranged(stack: FakeView, count: Int, width: Double, height: Double): List<FakeView> {
        return List(count) { index ->
            val item = stack.add(FakeView("${stack.name}[${index}]"))
            item.intrinsic = CGSize(width = width, height = height)
            item
        }
    }

    private fun arrangement(
        items: List<FakeView>,
        axis: StackAxis = StackAxis.horizontal,
        spacing: Double = 0.0,
        distribution: StackDistribution = StackDistribution.fill,
        alignment: StackAlignment = StackAlignment.fill
    ): StackArrangement {
        return StackArrangement(
            axis = axis,
            distribution = distribution,
            alignment = alignment,
            spacing = spacing,
            customSpacing = mapOf(),
            arranged = items,
            isLayoutMarginsRelative = false
        )
    }
}
