package UIKit.android

import Foundation.*
import UIKit.UIColor
import UIKit.UIResponder
import UIKit.UIView


// Shows a responder's inputView (with its inputAccessoryView above it) where the keyboard would
// be: at the bottom of the window, over everything. It moves the keyboard through Keyboard, as the
// IME does, so the keyboard layout guide and the notifications are the same for both. One at a
// time, as there is one keyboard.
internal object InputViewPresenter {

    private var container: UIView? = null
    private var owner: UIResponder? = null

    fun show(inputView: UIView?, accessory: UIView?, `for`: UIResponder, from: UIView) {
        if (inputView == null && accessory == null) {
            return hide(`for` = owner ?: return)
        }
        removeContainer()
        val root = from.rootView()
        val width = root.bounds.width
        val accessoryHeight = accessory?.let { height(of = it, width = width, fallback = 44.0) } ?: 0.0
        val inputHeight = inputView?.let { height(of = it, width = width, fallback = 216.0) } ?: 0.0
        val bottom = root.safeAreaInsets.bottom
        val total = accessoryHeight + inputHeight + bottom
        val end = makeRect(0.0, root.bounds.height - total, width, total)
        val box = UIView(frame = end)
        box.backgroundColor = keyboardBackground
        box.autoresizingMask = UIView.AutoresizingMask(UIView.AutoresizingMask.flexibleWidth, UIView.AutoresizingMask.flexibleTopMargin)
        if (accessory != null) {
            accessory.removeFromSuperview()
            accessory.frame = makeRect(0.0, 0.0, width, accessoryHeight)
            accessory.autoresizingMask = UIView.AutoresizingMask(UIView.AutoresizingMask.flexibleWidth)
            box.addSubview(accessory)
        }
        if (inputView != null) {
            inputView.removeFromSuperview()
            inputView.frame = makeRect(0.0, accessoryHeight, width, inputHeight)
            inputView.autoresizingMask = UIView.AutoresizingMask(UIView.AutoresizingMask.flexibleWidth)
            box.addSubview(inputView)
        }
        root.addSubview(box)
        container = box
        owner = `for`
        Keyboard.inputViewWillMove(to = total, duration = duration)
        Keyboard.didMove()
    }

    fun hide(`for`: UIResponder) {
        if (owner !== `for`) {
            return
        }
        if (container == null) {
            return
        }
        removeContainer()
        Keyboard.inputViewWillMove(to = 0.0, duration = duration)
        Keyboard.didMove()
    }

    fun isShowing(`for`: UIResponder): Boolean {
        return owner === `for` && container != null
    }

    private fun removeContainer() {
        val box = container ?: return
        for (subview in box.subviews) {
            subview.removeFromSuperview()
        }
        box.removeFromSuperview()
        container = null
        owner = null
    }

    // A view's own height when it has one (a picker after sizeToFit), else what it says fits.
    private fun height(of: UIView, width: Double, fallback: Double): Double {
        if (of.frame.h > 0) {
            return of.frame.h
        }
        val intrinsic = of.intrinsicContentSize.height
        if (intrinsic > 0) {
            return intrinsic
        }
        val fitted = of.sizeThatFits(makeSize(width, 0.0)).height
        return if (fitted > 0) fitted else fallback
    }

    private const val duration: TimeInterval = 0.25

    // The grey of UIKit's keyboard, light appearance.
    private val keyboardBackground: UIColor
        get() = UIColor(red = 209.0 / 255, green = 211.0 / 255, blue = 217.0 / 255, alpha = 1.0)
}
