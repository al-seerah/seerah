package app.seerah.startup

import kotlin.test.assertEquals
import org.junit.Test

class LeftToRightIsolateTest {
    @Test
    fun aVersionLabel_isWrappedInALeftToRightIsolate() {
        assertEquals("⁦0.0.0-example⁩", "0.0.0-example".leftToRightIsolated())
    }
}
