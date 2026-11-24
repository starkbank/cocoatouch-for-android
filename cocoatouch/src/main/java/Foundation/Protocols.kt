package Foundation


// Markers: Kotlin data classes, enums and strings already have equality and hashing, so these
// only keep the Swift conformance list readable. `enum E: CaseIterable` is `enum class E`;
// `E.allCases` is `E.entries`.
interface Equatable

interface Hashable : Equatable

interface CaseIterable

interface Identifiable<ID> {
    val id: ID
}


// Codable data classes are read and written by reflection over their primary constructor
// (see JSONDecoder and JSONEncoder); a type that needs more has its own `init(from:)`.
interface Decodable

interface Encodable

interface Codable : Decodable, Encodable
