package app.seerah.testing

import app.seerah.content.InstalledPackageState
import app.seerah.content.PackageFailure
import app.seerah.content.PackageKind
import app.seerah.content.PackageResult
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Test

class FakePackageStorageTest {
    @Test
    fun `current installed waits for its own slot to finish loading`() = runTest {
        val storage = FakePackageStorage()
        storage.setInstalledState(PackageKind.MAP, InstalledPackageState.Loading)
        val currentMap = async(start = CoroutineStart.UNDISPATCHED) { storage.currentInstalled(PackageKind.MAP) }

        assertFalse(currentMap.isCompleted)
        assertNull(storage.currentInstalled(PackageKind.CONTENT))

        val map = exampleInstalledPackageInfo(PackageKind.MAP)
        storage.setInstalledState(PackageKind.MAP, InstalledPackageState.Installed(map))
        assertEquals(map, currentMap.await())
    }

    @Test
    fun `active map metadata returns the configured result`() = runTest {
        val storage = FakePackageStorage()
        val map = exampleInstalledPackageInfo(PackageKind.MAP)
        val result = PackageResult.Success(exampleMapMetadata())

        storage.activeMapMetadataResult = result

        assertEquals(result, storage.readActiveMapMetadata(map))
    }

    @Test
    fun `cleanup counts every call including failures`() = runTest {
        val maintenance = FakePackageStorageMaintenance()
        val failure = PackageResult.Failure(PackageFailure.IoFailure("Synthetic cleanup failure"))

        assertEquals(PackageResult.Success(Unit), maintenance.cleanupOrphanedFiles())
        maintenance.cleanupResult = failure
        assertEquals(failure, maintenance.cleanupOrphanedFiles())
        assertEquals(2, maintenance.cleanupCalls)
    }
}
