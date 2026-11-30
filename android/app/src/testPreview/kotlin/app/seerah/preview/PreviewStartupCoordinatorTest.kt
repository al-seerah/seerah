package app.seerah.preview

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import app.seerah.BuildConfig
import app.seerah.content.preview.PreviewContentController
import app.seerah.content.preview.PreviewLoadStatus
import app.seerah.startup.StartupCoordinator
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Test

class PreviewStartupCoordinatorTest {
    @Test
    fun `startup delegates to local preview with no update configuration or foreground work`() {
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry.createUnsafe(this)
        }
        var starts = 0
        var reloads = 0
        val controller = object : PreviewContentController {
            override val status = MutableStateFlow(PreviewLoadStatus.Idle)

            override fun start() {
                starts++
            }

            override fun reload() {
                reloads++
            }
        }

        StartupCoordinator(controller).start(owner.lifecycle)
        owner.lifecycle.currentState = Lifecycle.State.RESUMED
        owner.lifecycle.currentState = Lifecycle.State.CREATED
        owner.lifecycle.currentState = Lifecycle.State.RESUMED

        assertEquals(1, starts)
        assertEquals(0, reloads)
        assertFalse(BuildConfig::class.java.declaredFields.any { it.name.startsWith("UPDATE_") })
    }
}
