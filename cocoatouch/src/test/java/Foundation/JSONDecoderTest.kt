package Foundation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test


private enum class Kind(val rawValue: String) {
    card("card"),
    holder("holder");

    companion object {
        operator fun invoke(rawValue: String): Kind? = entries.firstOrNull { it.rawValue == rawValue }
    }
}

private data class Workspace(val id: String, val name: String) : Decodable

private data class WorkspaceList(val workspaces: List<Workspace>) : Decodable

private data class Rule(
    val id: String,
    val amount: Long,
    val count: Int,
    val note: String?,
    val kind: Kind,
    val tags: List<String>?,
    val limits: Map<String, Int>?,
    val inner: Workspace?,
    val ratio: Double
) : Decodable

private data class Defaults(val fixed: Int = 7, var changing: Int = 1, var maybe: Int? = null) : Decodable

private class LogError : Decodable {

    val message: String

    private enum class CodingKeys : CodingKey {
        message
    }

    constructor(from: Decoder) {
        val text = tryOrNull { from.singleValueContainer().decode(String::class) }
        if (text != null) {
            message = text
            return
        }
        message = from.container(keyedBy = CodingKeys::class).decode(String::class, forKey = CodingKeys.message)
    }
}

private class Log : Decodable {

    val id: String
    val user: Workspace?
    val errors: List<String>

    private enum class CodingKeys : CodingKey {
        id, user, errors
    }

    constructor(from: Decoder) {
        val container = from.container(keyedBy = CodingKeys::class)
        id = container.decode(String::class, forKey = CodingKeys.id)
        user = container.decodeIfPresent(Workspace::class, forKey = CodingKeys.user)
        errors = (container.decodeIfPresent(ListOf(LogError::class), forKey = CodingKeys.errors) ?: listOf()).map { it.message }
    }
}

private class Token : Decodable {

    val fee: Map<String, Int>

    private enum class CodingKeys : CodingKey {
        fee
    }

    constructor(from: Decoder) {
        val container = from.container(keyedBy = CodingKeys::class)
        if (container.allKeys.isEmpty) {
            throw DecodingError.dataCorrupted(DecodingError.Context(codingPath = from.codingPath, debugDescription = "not a token"))
        }
        fee = container.decodeIfPresent(MapOf(String::class, Int::class), forKey = CodingKeys.fee) ?: mapOf()
    }
}

private class Named(val id: String, val name: String) : Codable {

    private enum class CodingKeys(val rawValue: String) : CodingKey {
        id("id"), nameKey("name")
    }
}

private data class Renamed(val firstName: String, val skipped: Int = 3) : Codable {

    private enum class CodingKeys : CodingKey {
        firstName {
            override val stringValue: String
                get() = "first_name"
        }
    }
}


class JSONDecoderTest {

    private fun data(text: String): Data {
        return Data(text.utf8)
    }

    @Test
    fun decodesTheExampleOfTheTranslationRules() {
        val decoded = tryOrNull { JSONDecoder().decode(WorkspaceList::class, from = data("""{"workspaces":[{"id":"1","name":"Stark"}]}""")) }
        assertEquals(Workspace("1", "Stark"), decoded?.workspaces?.first)
    }

    @Test
    fun aMissingKeyForANonOptionalThrowsKeyNotFound() {
        assertThrows(DecodingError.keyNotFound::class.java) { JSONDecoder().decode(Workspace::class, from = data("""{"id":"1"}""")) }
    }

    @Test
    fun aNullForANonOptionalThrowsValueNotFound() {
        assertThrows(DecodingError.valueNotFound::class.java) { JSONDecoder().decode(Workspace::class, from = data("""{"id":"1","name":null}""")) }
    }

    @Test
    fun aWrongTypeThrowsTypeMismatch() {
        assertThrows(DecodingError.typeMismatch::class.java) { JSONDecoder().decode(Workspace::class, from = data("""{"id":1,"name":"x"}""")) }
        assertThrows(DecodingError.typeMismatch::class.java) { JSONDecoder().decode(Workspace::class, from = data("[]")) }
    }

    @Test
    fun invalidJsonThrowsDataCorrupted() {
        assertThrows(DecodingError.dataCorrupted::class.java) { JSONDecoder().decode(Workspace::class, from = data("{")) }
    }

    @Test
    fun optionalsBecomeNullWhenMissingOrNull() {
        val json = """{"id":"7","amount":10000,"count":2,"kind":"card","ratio":2,"note":null}"""
        val rule = JSONDecoder().decode(Rule::class, from = data(json))
        assertEquals(Rule("7", 10000L, 2, null, Kind.card, null, null, null, 2.0), rule)
    }

    @Test
    fun nestedValuesListsMapsAndEnumsAreRead() {
        val json = """{"id":"7","amount":3000000000,"count":2,"kind":"holder","ratio":0.5,"note":"n","tags":["a","b"],"limits":{"x":1,"y":2},"inner":{"id":"1","name":"W"}}"""
        val rule = JSONDecoder().decode(Rule::class, from = data(json))
        assertEquals(3000000000L, rule.amount)
        assertEquals(Kind.holder, rule.kind)
        assertEquals(listOf("a", "b"), rule.tags)
        assertEquals(mapOf("x" to 1, "y" to 2), rule.limits)
        assertEquals(Workspace("1", "W"), rule.inner)
    }

    @Test
    fun anIntegerPropertyRefusesAFraction() {
        val json = """{"id":"7","amount":1,"count":2.5,"kind":"card","ratio":1}"""
        assertThrows(DecodingError.typeMismatch::class.java) { JSONDecoder().decode(Rule::class, from = data(json)) }
    }

    @Test
    fun anUnknownEnumValueIsDataCorrupted() {
        val json = """{"id":"7","amount":1,"count":2,"kind":"other","ratio":1}"""
        assertThrows(DecodingError.dataCorrupted::class.java) { JSONDecoder().decode(Rule::class, from = data(json)) }
    }

    @Test
    fun aValWithADefaultIsNotDecodedAndAVarWithADefaultIsRequired() {
        assertThrows(DecodingError.keyNotFound::class.java) { JSONDecoder().decode(Defaults::class, from = data("{}")) }
        val decoded = JSONDecoder().decode(Defaults::class, from = data("""{"fixed":99,"changing":5}"""))
        assertEquals(Defaults(fixed = 7, changing = 5, maybe = null), decoded)
    }

    @Test
    fun typeTokensDecodeListsAndDictionaries() {
        val workspaces = JSONDecoder().decode(ListOf(Workspace::class), from = data("""[{"id":"1","name":"A"},{"id":"2","name":"B"}]"""))
        assertEquals(listOf("1", "2"), workspaces.map { it.id })
        val grid = JSONDecoder().decode(ListOf(ListOf(Int::class)), from = data("[[1,2],[3]]"))
        assertEquals(listOf(listOf(1, 2), listOf(3)), grid)
        val byName = JSONDecoder().decode(MapOf(String::class, Workspace::class), from = data("""{"a":{"id":"1","name":"A"}}"""))
        assertEquals(Workspace("1", "A"), byName["a"])
    }

    @Test
    fun anErrorInsideAListNamesThePath() {
        val error = assertThrows(DecodingError.keyNotFound::class.java) {
            JSONDecoder().decode(WorkspaceList::class, from = data("""{"workspaces":[{"id":"1","name":"A"},{"id":"2"}]}"""))
        }
        assertEquals(listOf("workspaces", "Index 1", "name"), error.context.codingPath.map { it.stringValue })
    }

    @Test
    fun aCustomInitFromDecoderIsCalled() {
        val log = JSONDecoder().decode(Log::class, from = data("""{"id":"x","errors":["plain",{"message":"object"}]}"""))
        assertEquals("x", log.id)
        assertNull(log.user)
        assertEquals(listOf("plain", "object"), log.errors)
        val withoutErrors = JSONDecoder().decode(Log::class, from = data("""{"id":"y","user":{"id":"1","name":"N"}}"""))
        assertEquals(listOf<String>(), withoutErrors.errors)
        assertEquals("N", withoutErrors.user?.name)
    }

    @Test
    fun aCustomInitCanRefuseAndSeesAllKeys() {
        assertThrows(DecodingError.dataCorrupted::class.java) { JSONDecoder().decode(Token::class, from = data("{}")) }
        assertEquals(mapOf("pix" to 5), JSONDecoder().decode(Token::class, from = data("""{"fee":{"pix":5}}""")).fee)
    }

    @Test
    fun aCustomInitThrowsWhatItThrowsNotAReflectionWrapper() {
        assertThrows(DecodingError.keyNotFound::class.java) { JSONDecoder().decode(Log::class, from = data("{}")) }
    }

    @Test
    fun codingKeysRenameAndLimitTheKeys() {
        val value = JSONDecoder().decode(Renamed::class, from = data("""{"first_name":"Ana"}"""))
        assertEquals(Renamed("Ana", 3), value)
        assertThrows(DecodingError.keyNotFound::class.java) { JSONDecoder().decode(Renamed::class, from = data("""{"firstName":"Ana"}""")) }
    }

    @Test
    fun theEncoderWritesWhatTheDecoderReads() {
        val encoder = JSONEncoder()
        encoder.outputFormatting = JSONEncoder.OutputFormatting(JSONEncoder.OutputFormatting.sortedKeys)
        val rule = Rule("7", 10000L, 2, null, Kind.card, listOf("a"), mapOf("x" to 1), Workspace("1", "W"), 0.5)
        val json = String(decoding = encoder.encode(rule), `as` = UTF8::class)
        assertEquals(
            """{"amount":10000,"count":2,"id":"7","inner":{"id":"1","name":"W"},"kind":"card","limits":{"x":1},"ratio":0.5,"tags":["a"]}""",
            json
        )
        assertEquals(rule, JSONDecoder().decode(Rule::class, from = Data(json.utf8)))
        assertEquals("""{"first_name":"Ana"}""", String(decoding = JSONEncoder().encode(Renamed("Ana")), `as` = UTF8::class))
    }

    @Test
    fun aCaseThatCannotTakeItsPropertysNameIsWrittenUnderItsKey() {
        val encoder = JSONEncoder()
        encoder.outputFormatting = JSONEncoder.OutputFormatting(JSONEncoder.OutputFormatting.sortedKeys)
        assertEquals("""{"id":"1","name":"Ana"}""", String(decoding = encoder.encode(Named("1", "Ana")), `as` = UTF8::class))
    }

    @Test
    fun theEncoderKeepsDeclarationOrderWithoutSortedKeys() {
        assertEquals("""{"id":"1","name":"W"}""", String(decoding = JSONEncoder().encode(Workspace("1", "W")), `as` = UTF8::class))
        assertTrue(String(decoding = JSONEncoder().encode(listOf(Workspace("1", "W"))), `as` = UTF8::class).startsWith("[{"))
    }
}
