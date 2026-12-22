package com.bossxor.lottegiants.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeOpenRequestTest {
    @Test fun ordinaryLaunchAndRestoredLinkDoNotOverrideSavedTab() {
        assertNull(resolveHomeOpenRequest(0, 0, requestedTab = 0, openEntry = false, openGameId = null))
        assertNull(resolveHomeOpenRequest(2, 2, requestedTab = 0, openEntry = false, openGameId = "20261219LT"))
        assertNull(resolveHomeOpenRequest(1, 2, requestedTab = 3, openEntry = false, openGameId = null))
    }

    @Test fun newlyDeliveredLinkStillOverridesRestoredTab() {
        assertEquals(
            HomeOpenRequest(3, 3, openEntry = false, gameId = "20261219LT"),
            resolveHomeOpenRequest(3, 2, requestedTab = 3, openEntry = false, openGameId = " 20261219LT "),
        )
    }

    @Test fun entryBoardTakesPrecedenceAndBlankGameIdsAreNotOpened() {
        assertEquals(
            HomeOpenRequest(1, 0, openEntry = true, gameId = null),
            resolveHomeOpenRequest(1, 0, requestedTab = 0, openEntry = true, openGameId = "ignored"),
        )
        assertEquals(
            HomeOpenRequest(1, 4, openEntry = false, gameId = null),
            resolveHomeOpenRequest(1, 0, requestedTab = 4, openEntry = false, openGameId = " "),
        )
    }
}
