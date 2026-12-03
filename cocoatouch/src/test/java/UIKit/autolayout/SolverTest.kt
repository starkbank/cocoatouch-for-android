package UIKit.autolayout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test


class SolverTest {

    private val tolerance = 1.0e-6

    @Test
    fun solvesEqualities() {
        val solver = Solver()
        val x = Variable("x")
        val y = Variable("y")
        solver.addConstraint(Constraint.equal(Expression.of(x), Expression.constant(10.0)))
        solver.addConstraint(Constraint.equal(Expression.of(y), x * 2.0 + 5.0))
        solver.updateVariables()
        assertEquals(10.0, x.value, tolerance)
        assertEquals(25.0, y.value, tolerance)
    }

    @Test
    fun solvesInequalitiesAgainstPreferences() {
        val solver = Solver()
        val x = Variable("x")
        solver.addConstraint(Constraint.greaterThanOrEqual(Expression.of(x), Expression.constant(20.0)))
        solver.addConstraint(Constraint.lessThanOrEqual(Expression.of(x), Expression.constant(80.0)))
        solver.addConstraint(Constraint.equal(Expression.of(x), Expression.constant(100.0), priority = 500.0))
        solver.updateVariables()
        assertEquals(80.0, x.value, tolerance)
    }

    @Test
    fun higherPriorityDominatesAnyNumberOfLowerOnes() {
        val solver = Solver()
        val x = Variable("x")
        solver.addConstraint(Constraint.equal(Expression.of(x), Expression.constant(10.0), priority = 751.0))
        for (index in 0 until 20) {
            solver.addConstraint(Constraint.equal(Expression.of(x), Expression.constant(50.0), priority = 750.0))
        }
        solver.updateVariables()
        assertEquals(10.0, x.value, tolerance)
    }

    @Test
    fun lowerPrioritiesStillCountOnceHigherOnesAreMet() {
        val solver = Solver()
        val width = Variable("width")
        // Compression resistance (750) keeps the width at 100 or more; hugging (250) pulls it down;
        // a weak preference (50) for 300 must not win against hugging.
        solver.addConstraint(Constraint.greaterThanOrEqual(Expression.of(width), Expression.constant(100.0), priority = 750.0))
        solver.addConstraint(Constraint.lessThanOrEqual(Expression.of(width), Expression.constant(100.0), priority = 250.0))
        solver.addConstraint(Constraint.equal(Expression.of(width), Expression.constant(300.0), priority = 50.0))
        solver.updateVariables()
        assertEquals(100.0, width.value, tolerance)
    }

    @Test
    fun editVariablesFollowSuggestions() {
        val solver = Solver()
        val left = Variable("left")
        val width = Variable("width")
        solver.addConstraint(Constraint.equal(Expression.of(width), Expression.constant(40.0)))
        solver.addConstraint(Constraint.greaterThanOrEqual(Expression.of(left), Expression.constant(0.0)))
        solver.addEditVariable(left, priority = 999.0)
        solver.suggestValue(left, 30.0)
        solver.updateVariables()
        assertEquals(30.0, left.value, tolerance)
        solver.suggestValue(left, -10.0)
        solver.updateVariables()
        assertEquals(0.0, left.value, tolerance)
        solver.suggestValue(left, 70.0)
        solver.updateVariables()
        assertEquals(70.0, left.value, tolerance)
        assertTrue(solver.hasEditVariable(left))
        solver.removeEditVariable(left)
        assertFalse(solver.hasEditVariable(left))
    }

    @Test
    fun removingAConstraintReleasesItsVariables() {
        val solver = Solver()
        val x = Variable("x")
        val fixed = Constraint.equal(Expression.of(x), Expression.constant(10.0))
        solver.addConstraint(fixed)
        solver.addConstraint(Constraint.equal(Expression.of(x), Expression.constant(40.0), priority = 250.0))
        solver.updateVariables()
        assertEquals(10.0, x.value, tolerance)
        solver.removeConstraint(fixed)
        solver.updateVariables()
        assertEquals(40.0, x.value, tolerance)
        assertFalse(solver.hasConstraint(fixed))
    }

    @Test
    fun anUnsatisfiableRequiredConstraintLeavesTheSolverAsItWas() {
        val solver = Solver()
        val x = Variable("x")
        val y = Variable("y")
        solver.addConstraint(Constraint.equal(Expression.of(x), Expression.constant(10.0)))
        solver.addConstraint(Constraint.equal(Expression.of(y), x + 5.0))
        val conflicting = Constraint.greaterThanOrEqual(Expression.of(y), Expression.constant(30.0))
        try {
            solver.addConstraint(conflicting)
            fail("expected an unsatisfiable constraint")
        } catch (error: UnsatisfiableConstraintException) {
            assertTrue(error.constraint === conflicting)
        }
        val equalConflict = Constraint.equal(Expression.of(x), Expression.constant(20.0))
        try {
            solver.addConstraint(equalConflict)
            fail("expected an unsatisfiable constraint")
        } catch (error: UnsatisfiableConstraintException) {
            assertTrue(error.constraint === equalConflict)
        }
        solver.addConstraint(Constraint.equal(Expression.of(y), Expression.constant(100.0), priority = 500.0))
        solver.updateVariables()
        assertEquals(10.0, x.value, tolerance)
        assertEquals(15.0, y.value, tolerance)
    }

    @Test
    fun constantsChangeInPlace() {
        val solver = Solver()
        val left = Variable("left")
        val right = Variable("right")
        val leading = Constraint.equal(Expression.of(left), Expression.constant(8.0))
        val gap = Constraint.equal(Expression.of(right), left + 100.0, priority = 750.0)
        val limit = Constraint.lessThanOrEqual(Expression.of(right), Expression.constant(500.0))
        solver.addConstraint(leading)
        solver.addConstraint(gap)
        solver.addConstraint(limit)
        solver.updateVariables()
        assertEquals(108.0, right.value, tolerance)
        // The expression is `right - left - 100`; its constant becomes -300.
        solver.setConstant(gap, -300.0)
        solver.updateVariables()
        assertEquals(308.0, right.value, tolerance)
        solver.setConstant(leading, -400.0)
        solver.updateVariables()
        assertEquals(400.0, left.value, tolerance)
        assertEquals(500.0, right.value, tolerance)
        solver.setConstant(limit, -1000.0)
        solver.updateVariables()
        assertEquals(700.0, right.value, tolerance)
    }

    @Test
    fun aChangedRequiredConstantThatConflictsIsDropped() {
        val solver = Solver()
        val x = Variable("x")
        solver.addConstraint(Constraint.lessThanOrEqual(Expression.of(x), Expression.constant(50.0)))
        val floor = Constraint.greaterThanOrEqual(Expression.of(x), Expression.constant(10.0))
        solver.addConstraint(floor)
        try {
            solver.setConstant(floor, -80.0)
            fail("expected an unsatisfiable constraint")
        } catch (error: UnsatisfiableConstraintException) {
            assertFalse(solver.hasConstraint(floor))
        }
        solver.addConstraint(Constraint.equal(Expression.of(x), Expression.constant(30.0), priority = 250.0))
        solver.updateVariables()
        assertEquals(30.0, x.value, tolerance)
    }

    @Test
    fun manyAddsAndRemovesKeepTheTableauSmall() {
        val solver = Solver()
        val x = Variable("x")
        solver.addConstraint(Constraint.greaterThanOrEqual(Expression.of(x), Expression.constant(0.0)))
        for (index in 0 until 500) {
            val preference = Constraint.equal(Expression.of(x), Expression.constant(index.toDouble()), priority = 500.0)
            solver.addConstraint(preference)
            solver.updateVariables()
            assertEquals(index.toDouble(), x.value, tolerance)
            solver.removeConstraint(preference)
        }
        assertEquals(1, solver.constraintCount)
    }
}
