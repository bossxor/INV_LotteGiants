package com.bossxor.lottegiants.ui

/** Main-thread ownership for lifecycle-triggered update work. */
internal class UpdateLifecycleGate(private val autoIntervalMillis: Long = 45_000L) {
    class Attempt internal constructor()
    enum class Outcome { NONE, PERMISSION_NEEDED, INSTALLER_LAUNCHED }

    private var active: Attempt? = null
    private var lastAutoCheck: Long? = null
    private var permissionResume = false
    private var skipInstallerReturn = false
    var started = false
        private set

    fun onStart(now: Long): Attempt? {
        started = true
        if (skipInstallerReturn) {
            skipInstallerReturn = false
            return null
        }
        if (active != null || permissionResume) return null
        if (lastAutoCheck?.let { now - it < autoIntervalMillis } == true) return null
        lastAutoCheck = now
        return claim()
    }

    fun beginManual(): Attempt? {
        if (!started || active != null || permissionResume) return null
        return claim()
    }

    fun onResume(): Attempt? {
        if (!started || active != null || !permissionResume) return null
        permissionResume = false
        return claim()
    }

    fun onStop() {
        started = false
    }

    fun mayShowProgress(attempt: Attempt): Boolean = started && active === attempt

    fun finish(attempt: Attempt, outcome: Outcome): Boolean {
        if (active !== attempt) return false
        active = null
        permissionResume = outcome == Outcome.PERMISSION_NEEDED
        if (outcome == Outcome.INSTALLER_LAUNCHED) skipInstallerReturn = true
        return true
    }

    private fun claim(): Attempt = Attempt().also { active = it }
}
