package app.seerah.testing

import app.seerah.content.InstalledPackageInfo
import app.seerah.content.InstalledPackageState
import app.seerah.content.PackageFailure
import app.seerah.content.PackageKind
import app.seerah.content.PackageResult
import app.seerah.content.PackageStorage
import app.seerah.model.MapMetadata
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

/** Simulates independent installed package slots and configurable map metadata. */
class FakePackageStorage : PackageStorage {
    private val installed = PackageKind.entries.associateWith {
        MutableStateFlow<InstalledPackageState>(InstalledPackageState.NotInstalled)
    }

    /** Result returned on each map metadata read. */
    var activeMapMetadataResult: PackageResult<MapMetadata> =
        PackageResult.Failure(PackageFailure.IoFailure("No map metadata configured"))

    /** Publishes [state] for [kind] and releases any waiting reads when loading ends. */
    fun setInstalledState(kind: PackageKind, state: InstalledPackageState) {
        installed.getValue(kind).value = state
    }

    override fun observeInstalled(kind: PackageKind): StateFlow<InstalledPackageState> =
        installed.getValue(kind).asStateFlow()

    override suspend fun currentInstalled(kind: PackageKind): InstalledPackageInfo? {
        val state = installed.getValue(kind).first { it != InstalledPackageState.Loading }
        return (state as? InstalledPackageState.Installed)?.info
    }

    override suspend fun readActiveMapMetadata(info: InstalledPackageInfo): PackageResult<MapMetadata> =
        activeMapMetadataResult
}
