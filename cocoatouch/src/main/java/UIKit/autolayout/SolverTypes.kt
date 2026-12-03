package UIKit.autolayout


// The solver's vocabulary, as kiwi's: a variable, a linear expression over variables, and a
// constraint `expression relation 0` with a priority on Apple's scale (1000 is required).

class Variable(val name: String) {

    // Written by Solver.updateVariables().
    var value: Double = 0.0

    operator fun plus(other: Variable): Expression {
        return Expression.of(this).plus(other)
    }

    operator fun plus(constant: Double): Expression {
        return Expression.of(this).plus(constant)
    }

    operator fun minus(other: Variable): Expression {
        return Expression.of(this).minus(other)
    }

    operator fun minus(constant: Double): Expression {
        return Expression.of(this).minus(constant)
    }

    operator fun times(coefficient: Double): Expression {
        return Expression(listOf(Term(this, coefficient)), 0.0)
    }

    override fun toString(): String {
        return name
    }
}


class Term(
    val variable: Variable,
    val coefficient: Double
)


class Expression(
    val terms: List<Term>,
    val constant: Double
) {

    operator fun plus(other: Expression): Expression {
        return Expression(terms + other.terms, constant + other.constant)
    }

    operator fun plus(other: Variable): Expression {
        return Expression(terms + Term(other, 1.0), constant)
    }

    operator fun plus(other: Double): Expression {
        return Expression(terms, constant + other)
    }

    operator fun minus(other: Expression): Expression {
        return Expression(terms + other.terms.map { Term(it.variable, -it.coefficient) }, constant - other.constant)
    }

    operator fun minus(other: Variable): Expression {
        return Expression(terms + Term(other, -1.0), constant)
    }

    operator fun minus(other: Double): Expression {
        return Expression(terms, constant - other)
    }

    operator fun times(coefficient: Double): Expression {
        return Expression(terms.map { Term(it.variable, it.coefficient * coefficient) }, constant * coefficient)
    }

    override fun toString(): String {
        val parts = terms.map { "${it.coefficient}*${it.variable.name}" }
        return (parts + constant.toString()).joinToString(" + ")
    }

    companion object {

        fun of(variable: Variable): Expression {
            return Expression(listOf(Term(variable, 1.0)), 0.0)
        }

        fun constant(value: Double): Expression {
            return Expression(listOf(), value)
        }
    }
}


enum class Relation {
    lessThanOrEqual,
    equal,
    greaterThanOrEqual
}


// `expression relation 0`. Only the constant of the expression may change once the constraint is in
// a solver (Solver.setConstant), which is what makes constant changes incremental.
// weight scales the constraint's error within its own priority level only (never across levels):
// the engine uses weights near 1 to settle ties between equal priorities the way UIKit does.
class Constraint(
    expression: Expression,
    val relation: Relation,
    val priority: Double = Solver.required,
    val weight: Double = 1.0
) {

    val terms: List<Term> = expression.terms

    var constant: Double = expression.constant
        internal set

    val isRequired: Boolean
        get() {
            return priority >= Solver.required
        }

    override fun toString(): String {
        return "${Expression(terms, constant)} ${relation} 0 @${priority}"
    }

    companion object {

        fun equal(lhs: Expression, rhs: Expression, priority: Double = Solver.required): Constraint {
            return Constraint(lhs - rhs, Relation.equal, priority)
        }

        fun lessThanOrEqual(lhs: Expression, rhs: Expression, priority: Double = Solver.required): Constraint {
            return Constraint(lhs - rhs, Relation.lessThanOrEqual, priority)
        }

        fun greaterThanOrEqual(lhs: Expression, rhs: Expression, priority: Double = Solver.required): Constraint {
            return Constraint(lhs - rhs, Relation.greaterThanOrEqual, priority)
        }
    }
}


class UnsatisfiableConstraintException(val constraint: Constraint) : RuntimeException("Unsatisfiable constraint: ${constraint}")


class SolverStateException(message: String) : RuntimeException(message)
