package com.bossxor.lottegiants.data

internal data class InstallLaunchKey(
    val packageName: String,
    val releaseVersion: Int,
    val legacyPath: String,
) {
    companion object {
        fun checked(packageName: String, expectedVersion: Int, canonicalPath: String): InstallLaunchKey =
            if (expectedVersion > 0) InstallLaunchKey(packageName, expectedVersion, "")
            else InstallLaunchKey(packageName, 0, canonicalPath)
    }
}

/** Process-local ledger for already-validated app releases; never retains an Activity. */
internal class InstallLaunchGate {
    class Ticket internal constructor(internal val key: InstallLaunchKey)

    private data class Entry(
        val ticket: Ticket,
        var handedOff: Boolean = false,
        var previousHandoff: Ticket? = null,
    )
    private val entries = mutableMapOf<InstallLaunchKey, Entry>()

    /**
     * While submission is running, no caller can start the same APK. After submission only
     * an explicit new user action may retry, since the legacy installer has no cancellation callback.
     */
    @Synchronized
    fun claim(key: InstallLaunchKey, allowRepeatAfterHandoff: Boolean): Ticket? {
        val existing = entries[key]
        if (existing != null && (!existing.handedOff || !allowRepeatAfterHandoff)) return null
        return Ticket(key).also { entries[key] = Entry(it, previousHandoff = existing?.ticket) }
    }

    @Synchronized
    fun markHandedOff(ticket: Ticket) {
        entries[ticket.key]?.takeIf { it.ticket === ticket }?.let { current ->
            current.handedOff = true
            current.previousHandoff = null
        }
    }

    @Synchronized
    fun releaseIfNotHandedOff(ticket: Ticket) {
        val current = entries[ticket.key] ?: return
        if (current.ticket !== ticket || current.handedOff) return
        val previous = current.previousHandoff
        if (previous == null) entries.remove(ticket.key)
        else entries[ticket.key] = Entry(previous, handedOff = true)
    }
}
