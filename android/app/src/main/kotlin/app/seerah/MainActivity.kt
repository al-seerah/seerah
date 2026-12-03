package app.seerah

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ProcessLifecycleOwner
import app.seerah.session.SeerahSessionController
import app.seerah.startup.StartupCoordinator
import app.seerah.startup.previewControls
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** The app's only activity; everything on screen is Compose (ADR 0003). */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var startupCoordinator: StartupCoordinator

    @Inject
    lateinit var sessionController: SeerahSessionController

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        startupCoordinator.start(ProcessLifecycleOwner.get().lifecycle)
        sessionController.start()
        setContent {
            SeerahApp(previewControls = startupCoordinator.previewControls())
        }
    }
}
