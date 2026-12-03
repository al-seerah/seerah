package app.seerah.trial

import android.app.Application

/**
 * Isolated application class for the `benchmark` map-trial build type (app-shell spec D8), keeping
 * shell Hilt bindings and startup work out of the map trial's performance measurements.
 */
class TrialApplication : Application()
