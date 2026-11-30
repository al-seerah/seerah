package app.seerah.testing

import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.Description
import org.junit.runners.model.Statement

class MainDispatcherRuleTest {
    @Test
    fun `the rule shares its scheduler while active and resets Main after a failure`() {
        val dispatcher = StandardTestDispatcher()
        val rule = MainDispatcherRule(dispatcher)
        val statement = object : Statement() {
            override fun evaluate() {
                runTest {
                    assertSame(dispatcher.scheduler, testScheduler)
                }
                error("Synthetic test failure")
            }
        }

        assertFailsWith<IllegalStateException>("Synthetic test failure") {
            rule.apply(statement, Description.EMPTY).evaluate()
        }
        assertNotSame(dispatcher.scheduler, StandardTestDispatcher().scheduler)
    }
}
