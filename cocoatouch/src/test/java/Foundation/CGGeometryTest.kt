package Foundation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test


class CGGeometryTest {

    @Test
    fun edgesAndMiddles() {
        val rect = CGRect(x = 10.0, y = 20.0, width = 100.0, height = 40.0)
        assertEquals(10.0, rect.minX, 0.0)
        assertEquals(60.0, rect.midX, 0.0)
        assertEquals(110.0, rect.maxX, 0.0)
        assertEquals(20.0, rect.minY, 0.0)
        assertEquals(40.0, rect.midY, 0.0)
        assertEquals(60.0, rect.maxY, 0.0)
        assertEquals(100.0, rect.width, 0.0)
        assertEquals(40.0, rect.height, 0.0)
        assertEquals(rect, CGRect(origin = CGPoint(x = 10.0, y = 20.0), size = CGSize(width = 100.0, height = 40.0)))
    }

    @Test
    fun aNegativeSizeIsStandardized() {
        val rect = CGRect(x = 10.0, y = 10.0, width = -4.0, height = -6.0)
        assertEquals(6.0, rect.minX, 0.0)
        assertEquals(10.0, rect.maxX, 0.0)
        assertEquals(CGRect(x = 6.0, y = 4.0, width = 4.0, height = 6.0), rect.standardized)
    }

    @Test
    fun insetAndOffset() {
        val rect = CGRect(x = 0.0, y = 0.0, width = 10.0, height = 10.0)
        assertEquals(CGRect(x = 0.5, y = 0.5, width = 9.0, height = 9.0), rect.insetBy(dx = 0.5, dy = 0.5))
        assertEquals(CGRect(x = -1.0, y = -1.0, width = 12.0, height = 12.0), rect.insetBy(dx = -1.0, dy = -1.0))
        assertTrue(rect.insetBy(dx = 6.0, dy = 0.0).isNull)
        assertEquals(CGRect(x = 5.0, y = 2.0, width = 10.0, height = 10.0), rect.offsetBy(dx = 5.0, dy = 2.0))
    }

    @Test
    fun containsIncludesTheMinEdgeAndNotTheMaxEdge() {
        val rect = CGRect(x = 0.0, y = 0.0, width = 10.0, height = 10.0)
        assertTrue(rect.contains(CGPoint(x = 0.0, y = 0.0)))
        assertTrue(rect.contains(CGPoint(x = 9.9, y = 9.9)))
        assertFalse(rect.contains(CGPoint(x = 10.0, y = 5.0)))
        assertTrue(rect.contains(CGRect(x = 2.0, y = 2.0, width = 3.0, height = 3.0)))
        assertFalse(rect.contains(CGRect(x = 8.0, y = 8.0, width = 5.0, height = 5.0)))
    }

    @Test
    fun intersectionAndUnion() {
        val first = CGRect(x = 0.0, y = 0.0, width = 10.0, height = 10.0)
        val second = CGRect(x = 5.0, y = 5.0, width = 10.0, height = 10.0)
        assertTrue(first.intersects(second))
        assertEquals(CGRect(x = 5.0, y = 5.0, width = 5.0, height = 5.0), first.intersection(second))
        assertEquals(CGRect(x = 0.0, y = 0.0, width = 15.0, height = 15.0), first.union(second))
        assertFalse(first.intersects(CGRect(x = 20.0, y = 20.0, width = 1.0, height = 1.0)))
        assertTrue(first.intersection(CGRect(x = 20.0, y = 20.0, width = 1.0, height = 1.0)).isNull)
    }

    @Test
    fun nullIsTheIdentityOfUnion() {
        val covered = listOf(CGRect(x = 0.0, y = 0.0, width = 2.0, height = 2.0), CGRect(x = 5.0, y = 5.0, width = 1.0, height = 1.0))
            .reduce(CGRect.`null`) { total, rect -> total.union(rect) }
        assertEquals(CGRect(x = 0.0, y = 0.0, width = 6.0, height = 6.0), covered)
        assertTrue(CGRect.`null`.isNull)
        assertTrue(CGRect.zero.isEmpty)
        assertFalse(CGRect.zero.isNull)
    }

    @Test
    fun fieldsAreMutableAndCopyIsDeep() {
        val rect = CGRect(x = 1.0, y = 2.0, width = 3.0, height = 4.0)
        val copy = rect.copy()
        rect.origin.x = 9.0
        rect.size.width = 8.0
        assertEquals(1.0, copy.origin.x, 0.0)
        assertEquals(3.0, copy.size.width, 0.0)
        assertNotSame(rect.origin, copy.origin)
        assertEquals(CGPoint.zero, CGPoint(x = 0.0, y = 0.0))
        assertEquals(CGSize.zero, CGSize(width = 0.0, height = 0.0))
    }

    @Test
    fun theHookFiresAfterAnyFieldChangeIncludingNestedOnes() {
        val rect = CGRect(x = 1.0, y = 2.0, width = 3.0, height = 4.0)
        var fired = 0
        rect.onChange = { fired += 1 }
        rect.origin.x = 5.0
        rect.origin.y = 6.0
        rect.size.height = 7.0
        rect.origin = CGPoint(x = 0.0, y = 0.0)
        rect.origin.x = 1.0
        assertEquals(5, fired)
        assertEquals(CGRect(x = 1.0, y = 0.0, width = 3.0, height = 7.0), rect)
        assertEquals(null, rect.copy().onChange)
        val point = CGPoint(x = 1.0, y = 1.0)
        rect.origin = point
        point.x = 50.0
        assertEquals(1.0, rect.origin.x, 0.0)
        val size = CGSize(width = 1.0, height = 1.0)
        var sizeFired = false
        size.onChange = { sizeFired = true }
        size.width = 2.0
        assertEquals(true, sizeFired)
    }

    @Test
    fun integralRoundsOutward() {
        assertEquals(CGRect(x = 1.0, y = 2.0, width = 3.0, height = 3.0), CGRect(x = 1.2, y = 2.5, width = 2.5, height = 1.9).integral)
    }

    @Test
    fun transformsComposeAndInvert() {
        val move = CGAffineTransform(translationX = 10.0, y = 5.0)
        val scale = CGAffineTransform(scaleX = 2.0, y = 3.0)
        assertTrue(CGAffineTransform.identity.isIdentity)
        assertEquals(CGPoint(x = 11.0, y = 6.0), CGPoint(x = 1.0, y = 1.0).applying(move))
        // t1.concatenating(t2) applies t1 first.
        assertEquals(CGPoint(x = 22.0, y = 17.0), CGPoint(x = 6.0, y = 4.0).applying(scale.concatenating(move)))
        val back = CGPoint(x = 22.0, y = 17.0).applying(scale.concatenating(move).inverted())
        assertEquals(6.0, back.x, 1e-9)
        assertEquals(4.0, back.y, 1e-9)
        // translatedBy and scaledBy happen before the transform they are called on.
        assertEquals(CGPoint(x = 22.0, y = 18.0), CGPoint(x = 1.0, y = 1.0).applying(scale.translatedBy(x = 10.0, y = 5.0)))
        assertEquals(CGPoint(x = 12.0, y = 8.0), CGPoint(x = 1.0, y = 1.0).applying(move.scaledBy(x = 2.0, y = 3.0)))
        val flipped = CGPoint(x = 1.0, y = 2.0).applying(CGAffineTransform(rotationAngle = Math.PI))
        assertEquals(-1.0, flipped.x, 1e-9)
        assertEquals(-2.0, flipped.y, 1e-9)
        val quarter = CGPoint(x = 1.0, y = 0.0).applying(CGAffineTransform.identity.rotated(by = Math.PI / 2))
        assertEquals(0.0, quarter.x, 1e-9)
        assertEquals(1.0, quarter.y, 1e-9)
        assertEquals(scale, CGAffineTransform(a = 2.0, d = 3.0))
    }
}
