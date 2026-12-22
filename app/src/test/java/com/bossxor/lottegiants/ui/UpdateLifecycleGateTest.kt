package com.bossxor.lottegiants.ui

import com.bossxor.lottegiants.ui.UpdateLifecycleGate.Outcome
import org.junit.Assert.*
import org.junit.Test

class UpdateLifecycleGateTest {
    @Test fun permissionReturnHasOnlyResumeOwnerEvenAfterAutoInterval() {
        val gate = UpdateLifecycleGate()
        val initial = requireNotNull(gate.onStart(0))
        assertTrue(gate.finish(initial, Outcome.PERMISSION_NEEDED))
        gate.onStop()
        assertNull(gate.onStart(70_000))
        val resume = requireNotNull(gate.onResume())
        assertNull(gate.onResume())
        assertNull(gate.onStart(90_000))
        assertTrue(gate.mayShowProgress(resume))
    }

    @Test fun installerCancellationReturnDoesNotOpenInstallerAgain() {
        val gate = UpdateLifecycleGate()
        val initial = requireNotNull(gate.onStart(0))
        gate.finish(initial, Outcome.INSTALLER_LAUNCHED)
        assertFalse(gate.mayShowProgress(initial))
        gate.onStop()
        assertNull(gate.onStart(100_000))
        assertNull(gate.onResume())
        gate.onStop()
        assertNotNull(gate.onStart(120_000))
    }

    @Test fun stoppingHidesProgressButDoesNotOpenAnotherOwner() {
        val gate = UpdateLifecycleGate()
        val first = requireNotNull(gate.onStart(0))
        gate.onStop()
        assertFalse(gate.mayShowProgress(first))
        assertNull(gate.onStart(80_000))
        assertTrue(gate.finish(first, Outcome.NONE))
        assertFalse(gate.mayShowProgress(first))
        val next = requireNotNull(gate.onStart(80_001))
        assertFalse(gate.finish(first, Outcome.PERMISSION_NEEDED))
        assertTrue(gate.mayShowProgress(next))
        assertNull(gate.onResume())
    }

    @Test fun pendingPermissionIsRetainedWhenResultArrivesWhileStopped() {
        val gate = UpdateLifecycleGate()
        val initial = requireNotNull(gate.onStart(0))
        gate.onStop()
        assertTrue(gate.finish(initial, Outcome.PERMISSION_NEEDED))
        assertNull(gate.onResume())
        assertNull(gate.onStart(110_000))
        assertNotNull(gate.onResume())
    }
    @Test fun manualCheckRoutesPermissionResultThroughTheSameResumeOwner() {
        val gate = UpdateLifecycleGate()
        val automatic = requireNotNull(gate.onStart(0))
        assertNull(gate.beginManual())
        gate.finish(automatic, Outcome.NONE)
        val manual = requireNotNull(gate.beginManual())
        assertNull(gate.beginManual())
        gate.finish(manual, Outcome.PERMISSION_NEEDED)
        gate.onStop()
        assertNull(gate.onStart(60_000))
        assertNull(gate.beginManual())
        val resume = requireNotNull(gate.onResume())
        gate.finish(resume, Outcome.NONE) // user denied permission or there is no pending archive
        assertNull(gate.onResume())
        assertNotNull(gate.beginManual()) // only an explicit new tap may try manually again
    }
}
