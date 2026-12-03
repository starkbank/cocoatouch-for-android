package UIKit

import Foundation.*


// The keyboard a text field or text view asks for. Android's input method gets the closest it has
// (UITextField maps these to inputType, imeOptions and autofill hints).
interface UITextInputTraits {
    var autocapitalizationType: UITextAutocapitalizationType
    var autocorrectionType: UITextAutocorrectionType
    var spellCheckingType: UITextSpellCheckingType
    var smartQuotesType: UITextSmartQuotesType
    var smartDashesType: UITextSmartDashesType
    var smartInsertDeleteType: UITextSmartInsertDeleteType
    var keyboardType: UIKeyboardType
    var keyboardAppearance: UIKeyboardAppearance
    var returnKeyType: UIReturnKeyType
    var enablesReturnKeyAutomatically: Boolean
    var isSecureTextEntry: Boolean
    var textContentType: UITextContentType?
    var passwordRules: UITextInputPasswordRules?
}


enum class UIKeyboardType(val rawValue: Int) {
    default(0),
    asciiCapable(1),
    numbersAndPunctuation(2),
    URL(3),
    numberPad(4),
    phonePad(5),
    namePhonePad(6),
    emailAddress(7),
    decimalPad(8),
    twitter(9),
    webSearch(10),
    asciiCapableNumberPad(11);

    companion object {
        operator fun invoke(rawValue: Int): UIKeyboardType? = entries.firstOrNull { it.rawValue == rawValue }
    }
}


enum class UIKeyboardAppearance(val rawValue: Int) {
    default(0),
    dark(1),
    light(2);

    companion object {
        operator fun invoke(rawValue: Int): UIKeyboardAppearance? = entries.firstOrNull { it.rawValue == rawValue }
    }
}


// `continue` is a Kotlin keyword: ``UIReturnKeyType.`continue` ``.
enum class UIReturnKeyType(val rawValue: Int) {
    default(0),
    go(1),
    google(2),
    join(3),
    next(4),
    route(5),
    search(6),
    send(7),
    yahoo(8),
    done(9),
    emergencyCall(10),
    `continue`(11);

    companion object {
        operator fun invoke(rawValue: Int): UIReturnKeyType? = entries.firstOrNull { it.rawValue == rawValue }
    }
}


enum class UITextAutocapitalizationType(val rawValue: Int) {
    none(0),
    words(1),
    sentences(2),
    allCharacters(3);

    companion object {
        operator fun invoke(rawValue: Int): UITextAutocapitalizationType? = entries.firstOrNull { it.rawValue == rawValue }
    }
}


enum class UITextAutocorrectionType(val rawValue: Int) {
    default(0),
    no(1),
    yes(2);

    companion object {
        operator fun invoke(rawValue: Int): UITextAutocorrectionType? = entries.firstOrNull { it.rawValue == rawValue }
    }
}


enum class UITextSpellCheckingType(val rawValue: Int) {
    default(0),
    no(1),
    yes(2);

    companion object {
        operator fun invoke(rawValue: Int): UITextSpellCheckingType? = entries.firstOrNull { it.rawValue == rawValue }
    }
}


enum class UITextSmartQuotesType(val rawValue: Int) {
    default(0),
    no(1),
    yes(2);

    companion object {
        operator fun invoke(rawValue: Int): UITextSmartQuotesType? = entries.firstOrNull { it.rawValue == rawValue }
    }
}


enum class UITextSmartDashesType(val rawValue: Int) {
    default(0),
    no(1),
    yes(2);

    companion object {
        operator fun invoke(rawValue: Int): UITextSmartDashesType? = entries.firstOrNull { it.rawValue == rawValue }
    }
}


enum class UITextSmartInsertDeleteType(val rawValue: Int) {
    default(0),
    no(1),
    yes(2);

    companion object {
        operator fun invoke(rawValue: Int): UITextSmartInsertDeleteType? = entries.firstOrNull { it.rawValue == rawValue }
    }
}


// Swift's UITextContentType, a String raw value: `UITextContentType.oneTimeCode`, compared by value.
class UITextContentType(val rawValue: String) {

    override fun equals(other: Any?): Boolean {
        return other is UITextContentType && other.rawValue == rawValue
    }

    override fun hashCode(): Int {
        return rawValue.hashCode()
    }

    override fun toString(): String {
        return rawValue
    }

    companion object {
        val name = UITextContentType("name")
        val givenName = UITextContentType("given-name")
        val familyName = UITextContentType("family-name")
        val nickname = UITextContentType("nickname")
        val organizationName = UITextContentType("organization")
        val jobTitle = UITextContentType("organization-title")
        val location = UITextContentType("location")
        val fullStreetAddress = UITextContentType("street-address")
        val addressCity = UITextContentType("address-level2")
        val addressState = UITextContentType("address-level1")
        val postalCode = UITextContentType("postal-code")
        val countryName = UITextContentType("country-name")
        val telephoneNumber = UITextContentType("tel")
        val emailAddress = UITextContentType("email")
        val URL = UITextContentType("url")
        val creditCardNumber = UITextContentType("cc-number")
        val username = UITextContentType("username")
        val password = UITextContentType("password")
        val newPassword = UITextContentType("new-password")
        val oneTimeCode = UITextContentType("one-time-code")
    }
}


class UITextInputPasswordRules(val passwordRulesDescriptor: String) {

    override fun equals(other: Any?): Boolean {
        return other is UITextInputPasswordRules && other.passwordRulesDescriptor == passwordRulesDescriptor
    }

    override fun hashCode(): Int {
        return passwordRulesDescriptor.hashCode()
    }
}
