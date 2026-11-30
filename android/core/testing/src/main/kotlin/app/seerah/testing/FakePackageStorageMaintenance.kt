package app.seerah.testing

import app.seerah.content.PackageResult
import app.seerah.content.PackageStorageMaintenance
import java.util.concurrent.atomic.AtomicInteger

/** Records cleanup attempts and supplies their configured result without touching disk. */
class FakePackageStorageMaintenance : PackageStorageMaintenance {
    private val cleanupCount = AtomicInteger()

    /** Number of cleanup attempts, including unsuccessful ones. */
    val cleanupCalls: Int get() = cleanupCount.get()

    /** Result returned on each cleanup attempt. */
    var cleanupResult: PackageResult<Unit> = PackageResult.Success(Unit)

    override suspend fun cleanupOrphanedFiles(): PackageResult<Unit> {
        cleanupCount.incrementAndGet()
        return cleanupResult
    }
}
