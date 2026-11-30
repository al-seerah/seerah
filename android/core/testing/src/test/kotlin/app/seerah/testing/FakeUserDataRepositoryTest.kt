package app.seerah.testing

import app.cash.turbine.test
import app.seerah.userdata.ExploreFocus
import app.seerah.userdata.ExploreSession
import app.seerah.userdata.UserDataResult
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlinx.coroutines.test.runTest
import org.junit.Test

class FakeUserDataRepositoryTest {
    private val savedSession = ExploreSession(focus = ExploreFocus.Event("example-first-event"))
    private val failures = listOf(
        UserDataResult.IoFailure,
        UserDataResult.UnreadableData,
        UserDataResult.UnsupportedFormat(version = 2),
    )

    @Test
    fun `read failures emit once and a new collection can retry`() = runTest {
        for (failure in failures) {
            val repository = FakeUserDataRepository(savedSession).apply { readFailure = failure }
            val sessions = repository.observeSession()

            sessions.test {
                assertEquals(failure, awaitItem())
                awaitComplete()
            }

            repository.readFailure = null
            sessions.test {
                assertEquals(UserDataResult.Success(savedSession), awaitItem())
            }
        }
    }

    @Test
    fun `an active collection ends when a read fails`() = runTest {
        val repository = FakeUserDataRepository(savedSession)

        repository.observeSession().test {
            assertEquals(UserDataResult.Success(savedSession), awaitItem())
            repository.readFailure = UserDataResult.IoFailure
            assertEquals(UserDataResult.IoFailure, awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun `write failures preserve the session and skip the transform`() = runTest {
        for (failure in failures) {
            val repository = FakeUserDataRepository(savedSession).apply { writeFailure = failure }

            assertEquals(failure, repository.updateSession { error("Transform must not run") })
            repository.observeSession().test {
                assertEquals(UserDataResult.Success(savedSession), awaitItem())
            }
        }
    }

    @Test
    fun `a successful write transforms the latest session and publishes the commit`() = runTest {
        val repository = FakeUserDataRepository()

        repository.observeSession().test {
            assertEquals(UserDataResult.Success(ExploreSession()), awaitItem())
            assertEquals(UserDataResult.Success(savedSession), repository.updateSession { savedSession })
            assertEquals(UserDataResult.Success(savedSession), awaitItem())

            val nextSession = savedSession.copy(focus = ExploreFocus.Place("example-port"))
            assertEquals(
                UserDataResult.Success(nextSession),
                repository.updateSession { current ->
                    assertEquals(savedSession, current)
                    current.copy(focus = ExploreFocus.Place("example-port"))
                },
            )
            assertEquals(UserDataResult.Success(nextSession), awaitItem())
        }
    }

    @Test
    fun `a transform exception propagates and leaves the saved session intact`() = runTest {
        val repository = FakeUserDataRepository(savedSession)
        val failure = IOException("Synthetic transform failure")

        assertSame(failure, assertFailsWith<IOException> { repository.updateSession { throw failure } })
        repository.observeSession().test {
            assertEquals(UserDataResult.Success(savedSession), awaitItem())
        }
    }
}
