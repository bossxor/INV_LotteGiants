package com.bossxor.lottegiants.data

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test

class InstallLaunchGateTest {
    private fun legacy(path: String) = InstallLaunchKey.checked("com.example", 0, path)

    @Test fun concurrentHostsClaimSamePathOnlyOnce() {
        val gate = InstallLaunchGate()
        val start = CountDownLatch(1)
        val threads = Executors.newFixedThreadPool(2)
        try {
            val futures = listOf(false, true).map { explicit ->
                threads.submit<InstallLaunchGate.Ticket?> {
                    check(start.await(5, TimeUnit.SECONDS))
                    gate.claim(legacy("update-a.apk"), explicit)
                }
            }
            start.countDown()
            assertEquals(1, futures.count { it.get(5, TimeUnit.SECONDS) != null })
        } finally {
            threads.shutdownNow()
        }
    }

    @Test fun handoffSurvivesCallerCancellationButAnExplicitRetryWorks() {
        val gate = InstallLaunchGate()
        val first = requireNotNull(gate.claim(legacy("update-a.apk"), false))
        gate.markHandedOff(first)
        gate.releaseIfNotHandedOff(first) // finally after coroutine cancellation
        assertNull(gate.claim(legacy("update-a.apk"), false))
        val explicit = requireNotNull(gate.claim(legacy("update-a.apk"), true))
        assertNull(gate.claim(legacy("update-a.apk"), true))
        assertNull(gate.claim(legacy("update-a.apk"), false))
        gate.markHandedOff(first) // a stale owner cannot mutate the current attempt
        gate.releaseIfNotHandedOff(first)
        gate.releaseIfNotHandedOff(explicit)
        assertNull(gate.claim(legacy("update-a.apk"), false))
        assertNotNull(gate.claim(legacy("update-a.apk"), true))
    }

    @Test fun actualFailureReleasesOwnerAndDoesNotTouchAnotherArchive() {
        val gate = InstallLaunchGate()
        val first = requireNotNull(gate.claim(legacy("update-a.apk"), false))
        val other = requireNotNull(gate.claim(legacy("update-b.apk"), false))
        gate.markHandedOff(other)
        gate.releaseIfNotHandedOff(first)
        assertNotNull(gate.claim(legacy("update-a.apk"), false))
        assertNull(gate.claim(legacy("update-b.apk"), false))
    }
    @Test fun checkedReleaseIsSharedAcrossDownloadPathsButLegacyStillUsesThePath() {
        val gate = InstallLaunchGate()
        val first = InstallLaunchKey.checked("com.example", 85, "/cache/update-first.apk")
        val second = InstallLaunchKey.checked("com.example", 85, "/cache/update-second.apk")
        val newer = InstallLaunchKey.checked("com.example", 86, "/cache/update-new.apk")
        val ticket = requireNotNull(gate.claim(first, false))
        assertNull(gate.claim(second, false))
        assertNotNull(gate.claim(newer, false))
        gate.markHandedOff(ticket)
        assertNull(gate.claim(second, false))
        assertNotNull(gate.claim(second, true))
        assertNotEquals(legacy("/cache/update-first.apk"), legacy("/cache/update-second.apk"))
    }
}
