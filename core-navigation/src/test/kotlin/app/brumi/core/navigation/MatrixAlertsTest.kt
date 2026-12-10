package app.brumi.core.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MatrixAlertsTest {
    @Test
    fun `a sign with another speed than the limit sounds once`() {
        val a = MatrixAlerts()
        assertEquals(AlertSound.MATRIX, a.next(NextSign("1", 70), currentLimitKmh = 100)?.sound)
        assertNull(a.next(NextSign("1", 70), currentLimitKmh = 100))
    }

    @Test
    fun `a sign repeating the limit stays silent`() {
        val a = MatrixAlerts()
        assertNull(a.next(NextSign("1", 100), currentLimitKmh = 100))
        assertNull(a.next(NextSign("2", null), currentLimitKmh = 100))
    }

    @Test
    fun `a sign that changes while approaching sounds again`() {
        val a = MatrixAlerts()
        assertNull(a.next(NextSign("1", 100), currentLimitKmh = 100))
        assertEquals(AlertSound.MATRIX, a.next(NextSign("1", 80), currentLimitKmh = 100)?.sound)
        assertNull(a.next(NextSign("1", 80), currentLimitKmh = 100))
    }

    @Test
    fun `the next sign lowering the signed limit sounds`() {
        val a = MatrixAlerts()
        a.next(NextSign("1", 90), currentLimitKmh = 130)
        // Under sign 1 the limit is now 90; sign 2 shows 70.
        assertEquals(AlertSound.MATRIX, a.next(NextSign("2", 70), currentLimitKmh = 90)?.sound)
        assertNull(a.next(NextSign("3", 70), currentLimitKmh = 70))
    }
}
