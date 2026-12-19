package com.bossxor.lottegiants.ui

/** Only the active request in the current screen visit may publish relay history. */
internal class RelayRequestGate<Key : Any> {
    class Ticket<Key : Any>(val key: Key)

    private var active: Ticket<Key>? = null
    private var loaded: Key? = null

    fun reset() {
        active = null
        loaded = null
    }

    fun begin(key: Key): Ticket<Key>? {
        if (active?.key == key || loaded == key) return null
        loaded = null
        return Ticket(key).also { active = it }
    }

    fun isCurrent(ticket: Ticket<Key>): Boolean = active === ticket

    fun <Value : Any> publishIfCurrent(
        ticket: Ticket<Key>,
        current: (Key) -> Value?,
        publish: (Value) -> Unit,
    ): Boolean {
        if (!isCurrent(ticket)) return false
        val newest = current(ticket.key) ?: return false
        publish(newest)
        return true
    }

    fun finish(ticket: Ticket<Key>, applied: Boolean) {
        if (!isCurrent(ticket)) return
        active = null
        if (applied) loaded = ticket.key
    }
}
