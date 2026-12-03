package UIKit.autolayout

import kotlin.math.abs


// A Cassowary simplex solver, ported from kiwi (github.com/nucleic/kiwi), with two changes the
// layout engine needs:
//
// - Priorities are lexicographic, not weighted: every distinct optional priority is its own level
//   of the objective, so a higher priority always dominates any amount of error at lower ones
//   (summed weights over Apple's 1...999 range would lose the low levels to rounding).
// - Adding a required constraint that cannot be satisfied leaves the solver exactly as it was, so
//   the engine can log it, drop it and go on (kiwi forces the constraint in and corrupts the
//   tableau). Changing the constant of a constraint already in the solver is incremental.
class Solver {

    private val constraints = HashMap<Constraint, Tag>()
    private val rows = LinkedHashMap<Symbol, Row>()
    private val vars = LinkedHashMap<Variable, Symbol>()
    private val edits = HashMap<Variable, Constraint>()
    private val infeasibleRows = ArrayList<Symbol>()
    private val levels = Levels()
    private val objective = Objective(levels)
    private var artificial: Row? = null
    private var idTick = 1

    val constraintCount: Int
        get() {
            return constraints.size
        }

    fun hasConstraint(constraint: Constraint): Boolean {
        return constraints.containsKey(constraint)
    }

    // Throws UnsatisfiableConstraintException, leaving the solver unchanged, when a required
    // constraint conflicts with the required constraints already in it.
    fun addConstraint(constraint: Constraint) {
        if (constraints.containsKey(constraint)) {
            throw IllegalArgumentException("Duplicate constraint: ${constraint}")
        }
        val tag = Tag()
        val row = createRow(constraint, tag)
        var subject = chooseSubject(row, tag)
        if (subject == null && row.allDummies()) {
            if (!nearZero(row.constant)) {
                throw UnsatisfiableConstraintException(constraint)
            }
            subject = tag.marker
        }
        if (subject == null) {
            if (!addWithArtificialVariable(row)) {
                // Only required constraints get here (an optional one always has an error
                // variable as subject), and they put nothing in the objective.
                throw UnsatisfiableConstraintException(constraint)
            }
        }
        if (subject != null) {
            row.solveFor(subject)
            substitute(subject, row)
            rows[subject] = row
        }
        constraints[constraint] = tag
        optimize()
    }

    fun removeConstraint(constraint: Constraint) {
        val tag = constraints.remove(constraint) ?: throw IllegalArgumentException("Unknown constraint: ${constraint}")
        removeConstraintEffects(constraint, tag)
        val marker = tag.marker!!
        if (rows.remove(marker) == null) {
            val leaving = markerLeavingRow(marker) ?: throw SolverStateException("Failed to find the leaving row.")
            val row = rows.remove(leaving)!!
            row.solveFor(leaving, marker)
            substitute(marker, row)
        }
        // The other error variable no longer takes part in any constraint: when it is basic its row
        // is only its own definition, kept forever by kiwi; dropping it keeps the tableau small.
        val other = tag.other
        if (other != null) {
            rows.remove(other)
            objective.remove(other)
        }
        optimize()
    }

    // Changes the constant of the constraint's expression. An optional constraint is updated in
    // place (the Cassowary "edit constant" move, then the dual simplex); a required one is removed
    // and added again, which can throw UnsatisfiableConstraintException (the constraint is then no
    // longer in the solver).
    fun setConstant(constraint: Constraint, constant: Double) {
        val tag = constraints[constraint] ?: throw IllegalArgumentException("Unknown constraint: ${constraint}")
        if (constant == constraint.constant) {
            return
        }
        if (constraint.isRequired) {
            removeConstraint(constraint)
            constraint.constant = constant
            addConstraint(constraint)
            return
        }
        val delta = constant - constraint.constant
        constraint.constant = constant
        // With the marker m of coefficient c in the original row, the new constraint is the old one
        // with m replaced by m + delta / c.
        val marker = tag.marker!!
        val shift = delta / tag.markerCoefficient
        val markerRow = rows[marker]
        if (markerRow != null) {
            if (markerRow.add(-shift) < 0.0) {
                infeasibleRows.add(marker)
            }
            dualOptimize()
            return
        }
        for ((symbol, row) in rows) {
            val coefficient = row.coefficientFor(marker)
            if (coefficient == 0.0) {
                continue
            }
            if (row.add(coefficient * shift) < 0.0 && symbol.type != SymbolType.external) {
                infeasibleRows.add(symbol)
            }
        }
        dualOptimize()
    }

    fun addEditVariable(variable: Variable, priority: Double) {
        if (edits.containsKey(variable)) {
            throw IllegalArgumentException("Duplicate edit variable: ${variable}")
        }
        if (priority >= required) {
            throw IllegalArgumentException("An edit variable cannot be required.")
        }
        val constraint = Constraint(Expression.of(variable), Relation.equal, priority)
        addConstraint(constraint)
        edits[variable] = constraint
    }

    fun removeEditVariable(variable: Variable) {
        val constraint = edits.remove(variable) ?: throw IllegalArgumentException("Unknown edit variable: ${variable}")
        removeConstraint(constraint)
    }

    fun hasEditVariable(variable: Variable): Boolean {
        return edits.containsKey(variable)
    }

    fun suggestValue(variable: Variable, value: Double) {
        val constraint = edits[variable] ?: throw IllegalArgumentException("Unknown edit variable: ${variable}")
        setConstant(constraint, -value)
    }

    fun updateVariables() {
        for ((variable, symbol) in vars) {
            variable.value = rows[symbol]?.constant ?: 0.0
        }
    }

    // Forgets a variable no constraint uses any more, so a long-lived solver does not keep the
    // variables of views that left its hierarchy.
    fun removeVariable(variable: Variable) {
        val symbol = vars.remove(variable) ?: return
        rows.remove(symbol)
    }

    //
    // Rows
    //
    private fun createRow(constraint: Constraint, tag: Tag): Row {
        val row = Row(constraint.constant)
        for (term in constraint.terms) {
            if (nearZero(term.coefficient)) {
                continue
            }
            val symbol = symbolFor(term.variable)
            val basic = rows[symbol]
            if (basic != null) {
                row.insert(basic, term.coefficient)
                continue
            }
            row.insert(symbol, term.coefficient)
        }
        val optional = !constraint.isRequired
        val level = if (optional) levels.idFor(constraint.priority) else -1
        tag.level = level
        tag.weight = constraint.weight
        if (constraint.relation != Relation.equal) {
            val coefficient = if (constraint.relation == Relation.lessThanOrEqual) 1.0 else -1.0
            val slack = newSymbol(SymbolType.slack)
            tag.marker = slack
            tag.markerCoefficient = coefficient
            row.insert(slack, coefficient)
            if (optional) {
                val error = newSymbol(SymbolType.error)
                tag.other = error
                row.insert(error, -coefficient)
                objective.insert(error, level, constraint.weight)
            }
        }
        if (constraint.relation == Relation.equal && optional) {
            val plus = newSymbol(SymbolType.error)
            val minus = newSymbol(SymbolType.error)
            tag.marker = plus
            tag.markerCoefficient = -1.0
            tag.other = minus
            row.insert(plus, -1.0)
            row.insert(minus, 1.0)
            objective.insert(plus, level, constraint.weight)
            objective.insert(minus, level, constraint.weight)
        }
        if (constraint.relation == Relation.equal && !optional) {
            val dummy = newSymbol(SymbolType.dummy)
            tag.marker = dummy
            tag.markerCoefficient = 1.0
            row.insert(dummy, 1.0)
        }
        if (row.constant < 0.0) {
            row.reverseSign()
        }
        return row
    }

    private fun chooseSubject(row: Row, tag: Tag): Symbol? {
        var external: Symbol? = null
        row.cells.forEach { symbol, _ ->
            if (external == null && symbol.type == SymbolType.external) {
                external = symbol
            }
        }
        if (external != null) {
            return external
        }
        val marker = tag.marker
        if (marker != null && marker.isPivotable() && row.coefficientFor(marker) < 0.0) {
            return marker
        }
        val other = tag.other
        if (other != null && other.isPivotable() && row.coefficientFor(other) < 0.0) {
            return other
        }
        return null
    }

    // Kiwi's phase one, except on failure: the artificial row is then dropped as it is, which
    // removes the new constraint and leaves the previous tableau valid.
    private fun addWithArtificialVariable(row: Row): Boolean {
        val art = newSymbol(SymbolType.slack)
        rows[art] = row.copy()
        val artificialRow = row.copy()
        artificial = artificialRow
        optimizeArtificial(artificialRow)
        val success = nearZero(artificialRow.constant)
        artificial = null
        val basic = rows.remove(art)
        if (basic != null && !success) {
            return false
        }
        if (basic != null && !basic.cells.isEmpty()) {
            val entering = anyPivotableSymbol(basic) ?: return false
            basic.solveFor(art, entering)
            substitute(entering, basic)
            rows[entering] = basic
        }
        for (each in rows.values) {
            each.remove(art)
        }
        objective.remove(art)
        return success
    }

    private fun substitute(symbol: Symbol, row: Row) {
        for ((basic, each) in rows) {
            each.substitute(symbol, row)
            if (basic.type != SymbolType.external && each.constant < 0.0) {
                infeasibleRows.add(basic)
            }
        }
        objective.substitute(symbol, row)
        artificial?.substitute(symbol, row)
    }

    //
    // Simplex
    //
    private fun optimize() {
        while (true) {
            val entering = objective.enteringSymbol() ?: return
            pivot(entering)
        }
    }

    private fun optimizeArtificial(row: Row) {
        while (true) {
            var entering: Symbol? = null
            row.cells.forEach { symbol, coefficient ->
                if (entering == null && symbol.type != SymbolType.dummy && coefficient < 0.0) {
                    entering = symbol
                }
            }
            pivot(entering ?: return)
        }
    }

    private fun pivot(entering: Symbol) {
        val leaving = leavingRow(entering) ?: throw SolverStateException("The objective is unbounded.")
        val row = rows.remove(leaving)!!
        row.solveFor(leaving, entering)
        substitute(entering, row)
        rows[entering] = row
    }

    private fun dualOptimize() {
        while (infeasibleRows.isNotEmpty()) {
            val leaving = infeasibleRows.removeAt(infeasibleRows.size - 1)
            val row = rows[leaving] ?: continue
            if (nearZero(row.constant) || row.constant >= 0.0) {
                continue
            }
            val entering = dualEnteringSymbol(row) ?: throw SolverStateException("Dual optimize failed.")
            rows.remove(leaving)
            row.solveFor(leaving, entering)
            substitute(entering, row)
            rows[entering] = row
        }
    }

    private fun dualEnteringSymbol(row: Row): Symbol? {
        var entering: Symbol? = null
        var best: DoubleArray? = null
        row.cells.forEach { symbol, coefficient ->
            if (coefficient <= 0.0 || symbol.type == SymbolType.dummy) {
                return@forEach
            }
            val ratio = objective.ratio(symbol, coefficient)
            if (best == null || levels.compare(ratio, best!!) < 0) {
                best = ratio
                entering = symbol
            }
        }
        return entering
    }

    private fun leavingRow(entering: Symbol): Symbol? {
        var ratio = Double.MAX_VALUE
        var found: Symbol? = null
        for ((symbol, row) in rows) {
            if (symbol.type == SymbolType.external) {
                continue
            }
            val coefficient = row.coefficientFor(entering)
            if (coefficient >= 0.0) {
                continue
            }
            val candidate = -row.constant / coefficient
            if (candidate < ratio) {
                ratio = candidate
                found = symbol
            }
        }
        return found
    }

    private fun markerLeavingRow(marker: Symbol): Symbol? {
        var firstRatio = Double.MAX_VALUE
        var secondRatio = Double.MAX_VALUE
        var first: Symbol? = null
        var second: Symbol? = null
        var third: Symbol? = null
        for ((symbol, row) in rows) {
            val coefficient = row.coefficientFor(marker)
            if (coefficient == 0.0) {
                continue
            }
            if (symbol.type == SymbolType.external) {
                third = symbol
                continue
            }
            if (coefficient < 0.0) {
                val ratio = -row.constant / coefficient
                if (ratio < firstRatio) {
                    firstRatio = ratio
                    first = symbol
                }
                continue
            }
            val ratio = row.constant / coefficient
            if (ratio < secondRatio) {
                secondRatio = ratio
                second = symbol
            }
        }
        return first ?: second ?: third
    }

    private fun removeConstraintEffects(constraint: Constraint, tag: Tag) {
        if (constraint.isRequired) {
            return
        }
        removeMarkerEffects(tag.marker!!, tag.level, tag.weight)
        val other = tag.other
        if (other != null && other.type == SymbolType.error) {
            removeMarkerEffects(other, tag.level, tag.weight)
        }
    }

    private fun removeMarkerEffects(marker: Symbol, level: Int, weight: Double) {
        if (marker.type != SymbolType.error) {
            return
        }
        val row = rows[marker]
        if (row != null) {
            objective.insert(row, level, -weight)
            return
        }
        objective.insert(marker, level, -weight)
    }

    private fun anyPivotableSymbol(row: Row): Symbol? {
        var found: Symbol? = null
        row.cells.forEach { symbol, _ ->
            if (found == null && symbol.isPivotable()) {
                found = symbol
            }
        }
        return found
    }

    private fun symbolFor(variable: Variable): Symbol {
        return vars.getOrPut(variable) { newSymbol(SymbolType.external) }
    }

    private fun newSymbol(type: SymbolType): Symbol {
        return Symbol(idTick++, type)
    }

    // The marker of a constraint (slack, dummy or the positive error) and its other error variable.
    private class Tag {
        var marker: Symbol? = null
        var markerCoefficient = 1.0
        var other: Symbol? = null
        var level = -1
        var weight = 1.0
    }

    companion object {

        const val required = 1000.0
    }
}


internal enum class SymbolType {
    external,
    slack,
    error,
    dummy
}


internal class Symbol(
    val id: Int,
    val type: SymbolType
) {

    fun isPivotable(): Boolean {
        return type == SymbolType.slack || type == SymbolType.error
    }

    override fun hashCode(): Int {
        return id
    }

    override fun equals(other: Any?): Boolean {
        return this === other
    }
}


internal const val epsilon = 1.0e-8


internal fun nearZero(value: Double): Boolean {
    return abs(value) < epsilon
}


internal class Row(var constant: Double) {

    val cells = CellMap()

    fun copy(): Row {
        val row = Row(constant)
        row.cells.putAll(cells)
        return row
    }

    fun add(value: Double): Double {
        constant += value
        return constant
    }

    fun insert(symbol: Symbol, coefficient: Double) {
        val value = cells.get(symbol) + coefficient
        if (nearZero(value)) {
            cells.remove(symbol)
            return
        }
        cells.put(symbol, value)
    }

    fun insert(other: Row, coefficient: Double) {
        constant += other.constant * coefficient
        other.cells.forEach { symbol, value ->
            insert(symbol, value * coefficient)
        }
    }

    fun remove(symbol: Symbol) {
        cells.remove(symbol)
    }

    fun reverseSign() {
        constant = -constant
        cells.scale(-1.0)
    }

    fun solveFor(symbol: Symbol) {
        val coefficient = -1.0 / cells.get(symbol)
        cells.remove(symbol)
        constant *= coefficient
        cells.scale(coefficient)
    }

    fun solveFor(lhs: Symbol, rhs: Symbol) {
        insert(lhs, -1.0)
        solveFor(rhs)
    }

    fun coefficientFor(symbol: Symbol): Double {
        return cells.get(symbol)
    }

    fun substitute(symbol: Symbol, row: Row) {
        val coefficient = cells.get(symbol)
        if (coefficient == 0.0) {
            return
        }
        cells.remove(symbol)
        insert(row, coefficient)
    }

    fun allDummies(): Boolean {
        var all = true
        cells.forEach { symbol, _ ->
            if (symbol.type != SymbolType.dummy) {
                all = false
            }
        }
        return all
    }
}


// The priority levels of the objective, in the order they were first seen; `order` lists them from
// the highest priority down, which is the order every comparison reads them in.
internal class Levels {

    private val priorities = ArrayList<Double>()
    var order = IntArray(0)
        private set

    val count: Int
        get() {
            return priorities.size
        }

    fun idFor(priority: Double): Int {
        val index = priorities.indexOf(priority)
        if (index >= 0) {
            return index
        }
        priorities.add(priority)
        order = priorities.indices.sortedByDescending { priorities[it] }.toIntArray()
        return priorities.size - 1
    }

    fun sign(vector: DoubleArray): Int {
        for (level in order) {
            val value = if (level < vector.size) vector[level] else 0.0
            if (value < -epsilon) {
                return -1
            }
            if (value > epsilon) {
                return 1
            }
        }
        return 0
    }

    fun compare(a: DoubleArray, b: DoubleArray): Int {
        for (level in order) {
            val left = if (level < a.size) a[level] else 0.0
            val right = if (level < b.size) b[level] else 0.0
            val difference = left - right
            if (difference < -epsilon) {
                return -1
            }
            if (difference > epsilon) {
                return 1
            }
        }
        return 0
    }
}


// The objective row: each coefficient is a vector with one weight per priority level.
internal class Objective(private val levels: Levels) {

    private val cells = LinkedHashMap<Symbol, DoubleArray>()

    fun insert(symbol: Symbol, level: Int, weight: Double) {
        val vector = vectorFor(symbol)
        vector[level] += weight
        store(symbol, vector)
    }

    // Adds row * weight at one level.
    fun insert(row: Row, level: Int, weight: Double) {
        row.cells.forEach { symbol, coefficient ->
            val vector = vectorFor(symbol)
            vector[level] += coefficient * weight
            store(symbol, vector)
        }
    }

    fun remove(symbol: Symbol) {
        cells.remove(symbol)
    }

    fun substitute(symbol: Symbol, row: Row) {
        val factor = cells.remove(symbol) ?: return
        row.cells.forEach { each, coefficient ->
            val vector = vectorFor(each)
            for (level in factor.indices) {
                vector[level] += factor[level] * coefficient
            }
            store(each, vector)
        }
    }

    fun enteringSymbol(): Symbol? {
        for ((symbol, vector) in cells) {
            if (symbol.type != SymbolType.dummy && levels.sign(vector) < 0) {
                return symbol
            }
        }
        return null
    }

    fun ratio(symbol: Symbol, divisor: Double): DoubleArray {
        val vector = cells[symbol] ?: return DoubleArray(0)
        return DoubleArray(vector.size) { vector[it] / divisor }
    }

    private fun vectorFor(symbol: Symbol): DoubleArray {
        val vector = cells[symbol]
        if (vector != null && vector.size >= levels.count) {
            return vector
        }
        val grown = DoubleArray(levels.count)
        vector?.copyInto(grown)
        return grown
    }

    private fun store(symbol: Symbol, vector: DoubleArray) {
        if (vector.all { nearZero(it) }) {
            cells.remove(symbol)
            return
        }
        cells[symbol] = vector
    }
}


// Symbol -> coefficient, open addressing: rows are rewritten on every pivot, and boxing a Double per
// cell in a HashMap would dominate the solve. Iteration follows the slots, so it is deterministic.
internal class CellMap {

    @JvmField internal var keys = arrayOfNulls<Symbol>(8)
    @JvmField internal var values = DoubleArray(8)
    var size = 0
        private set

    fun isEmpty(): Boolean {
        return size == 0
    }

    fun get(symbol: Symbol): Double {
        val slot = slotOf(symbol)
        if (keys[slot] == null) {
            return 0.0
        }
        return values[slot]
    }

    fun put(symbol: Symbol, value: Double) {
        var slot = slotOf(symbol)
        if (keys[slot] == null) {
            if ((size + 1) * 4 > keys.size * 3) {
                grow()
                slot = slotOf(symbol)
            }
            keys[slot] = symbol
            size += 1
        }
        values[slot] = value
    }

    fun putAll(other: CellMap) {
        other.forEach { symbol, value ->
            put(symbol, value)
        }
    }

    fun remove(symbol: Symbol) {
        var hole = slotOf(symbol)
        if (keys[hole] == null) {
            return
        }
        keys[hole] = null
        size -= 1
        // Backward-shift deletion: move up every following entry whose home slot is not between
        // the hole and itself, so lookups never stop at the hole.
        val mask = keys.size - 1
        var index = hole
        while (true) {
            index = (index + 1) and mask
            val key = keys[index] ?: return
            val home = homeOf(key, mask)
            val staysPut = if (hole <= index) home in (hole + 1)..index else home > hole || home <= index
            if (staysPut) {
                continue
            }
            keys[hole] = key
            values[hole] = values[index]
            keys[index] = null
            hole = index
        }
    }

    fun scale(factor: Double) {
        for (index in keys.indices) {
            if (keys[index] != null) {
                values[index] *= factor
            }
        }
    }

    inline fun forEach(action: (Symbol, Double) -> Unit) {
        val keys = keys
        val values = values
        for (index in keys.indices) {
            val key = keys[index] ?: continue
            action(key, values[index])
        }
    }

    private fun slotOf(symbol: Symbol): Int {
        val mask = keys.size - 1
        var index = homeOf(symbol, mask)
        while (true) {
            val key = keys[index] ?: return index
            if (key === symbol) {
                return index
            }
            index = (index + 1) and mask
        }
    }

    private fun homeOf(symbol: Symbol, mask: Int): Int {
        val hash = symbol.id * -1640531527
        return (hash xor (hash ushr 16)) and mask
    }

    private fun grow() {
        val oldKeys = keys
        val oldValues = values
        keys = arrayOfNulls(oldKeys.size * 2)
        values = DoubleArray(oldKeys.size * 2)
        size = 0
        for (index in oldKeys.indices) {
            val key = oldKeys[index] ?: continue
            put(key, oldValues[index])
        }
    }
}
