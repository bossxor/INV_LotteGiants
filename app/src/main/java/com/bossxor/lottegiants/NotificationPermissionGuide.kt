package com.bossxor.lottegiants

internal enum class NotificationGuideChoice { ALLOW, CONTINUE, DISMISS }

internal class NotificationPermissionGuide {
    private var permissionInFlight = false

    fun request(choice: NotificationGuideChoice, runtimePermissionRequired: Boolean, alreadyGranted: Boolean): Boolean {
        if (choice != NotificationGuideChoice.ALLOW || !runtimePermissionRequired || alreadyGranted || permissionInFlight) return false
        permissionInFlight = true
        return true
    }

    fun permissionFinished() {
        permissionInFlight = false
    }
}
