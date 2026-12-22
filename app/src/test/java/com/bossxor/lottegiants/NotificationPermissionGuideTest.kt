package com.bossxor.lottegiants

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationPermissionGuideTest {
    @Test fun skipAndDismissNeverRequestPermission() {
        val guide = NotificationPermissionGuide()
        assertFalse(guide.request(NotificationGuideChoice.CONTINUE, true, false))
        assertFalse(guide.request(NotificationGuideChoice.DISMISS, true, false))
        assertTrue(guide.request(NotificationGuideChoice.ALLOW, true, false))
    }

    @Test fun oldAndroidAndAlreadyGrantedDoNotRequest() {
        val guide = NotificationPermissionGuide()
        assertFalse(guide.request(NotificationGuideChoice.ALLOW, false, false))
        assertFalse(guide.request(NotificationGuideChoice.ALLOW, true, true))
    }

    @Test fun pendingRequestIsNotDuplicatedAndExplicitRetryAfterResultCanRequest() {
        val guide = NotificationPermissionGuide()
        assertTrue(guide.request(NotificationGuideChoice.ALLOW, true, false))
        assertFalse(guide.request(NotificationGuideChoice.ALLOW, true, false))
        guide.permissionFinished()
        assertFalse(guide.request(NotificationGuideChoice.DISMISS, true, false))
        assertTrue(guide.request(NotificationGuideChoice.ALLOW, true, false))
    }
}
