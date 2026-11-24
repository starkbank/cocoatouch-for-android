package Foundation


class CharacterSet private constructor(private val matches: (Int) -> Boolean) {

    companion object {

        val whitespaces = CharacterSet { scalar ->
            scalar == 0x09 || java.lang.Character.getType(scalar) == java.lang.Character.SPACE_SEPARATOR.toInt()
        }

        val whitespacesAndNewlines = CharacterSet { scalar ->
            whitespaces.matches(scalar) || scalar in 0x0A..0x0D || scalar == 0x85 || scalar == 0x2028 || scalar == 0x2029
        }

        val newlines = CharacterSet { scalar ->
            scalar in 0x0A..0x0D || scalar == 0x85 || scalar == 0x2028 || scalar == 0x2029
        }

        val decimalDigits = CharacterSet { scalar ->
            java.lang.Character.getType(scalar) == java.lang.Character.DECIMAL_DIGIT_NUMBER.toInt()
        }

        val letters = CharacterSet { scalar ->
            java.lang.Character.isLetter(scalar)
        }

        // Letters, marks and numbers.
        val alphanumerics = CharacterSet { scalar ->
            when (java.lang.Character.getType(scalar).toByte()) {
                java.lang.Character.UPPERCASE_LETTER, java.lang.Character.LOWERCASE_LETTER, java.lang.Character.TITLECASE_LETTER,
                java.lang.Character.MODIFIER_LETTER, java.lang.Character.OTHER_LETTER,
                java.lang.Character.NON_SPACING_MARK, java.lang.Character.COMBINING_SPACING_MARK, java.lang.Character.ENCLOSING_MARK,
                java.lang.Character.DECIMAL_DIGIT_NUMBER, java.lang.Character.LETTER_NUMBER, java.lang.Character.OTHER_NUMBER -> true
                else -> false
            }
        }

        operator fun invoke(charactersIn: String): CharacterSet {
            val scalars = HashSet<Int>()
            charactersIn.forEachScalar { scalars.add(it) }
            return CharacterSet { scalar -> scalars.contains(scalar) }
        }
    }

    fun contains(member: UnicodeScalar): Boolean {
        return matches(member.value)
    }

    val inverted: CharacterSet
        get() {
            return CharacterSet { scalar -> !matches(scalar) }
        }
}
