package com.bossxor.lottegiants.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateArchiveVersionTest {
    @Test fun acceptsMatchingNewerPackage() {
        assertNull(updateArchiveProblem("lotte", 2083, "lotte", 2084, 2084))
    }

    @Test fun rejectsAReleaseAssetFromAnotherPackage() {
        assertEquals(UpdateArchiveProblem.DifferentPackage, updateArchiveProblem("lotte", 2083, "other", 2084, 2084))
    }

    @Test fun rejectsCachedOldOrSameVersion() {
        assertEquals(UpdateArchiveProblem.NotANewerVersion, updateArchiveProblem("lotte", 2083, "lotte", 2082, 2084))
        assertEquals(UpdateArchiveProblem.NotANewerVersion, updateArchiveProblem("lotte", 2083, "lotte", 2083, 2084))
    }

    @Test fun rejectsADownloadThatDoesNotMatchTheAdvertisedVersion() {
        assertEquals(UpdateArchiveProblem.VersionMismatch, updateArchiveProblem("lotte", 2083, "lotte", 2085, 2084))
    }

    @Test fun manualDownloadStillNeedsANewerMatchingPackage() {
        assertNull(updateArchiveProblem("lotte", 2083, "lotte", 2084, 0))
        assertEquals(UpdateArchiveProblem.NotANewerVersion, updateArchiveProblem("lotte", 2083, "lotte", 2083, 0))
    }
}
