package io.github.cigizeta.aio64.notes

/*
 * How a device and the server agree on a note, without a word about networks
 * or files: states, and functions from one to the next.
 *
 * The server puts the changes in one order. A device sends one change at a
 * time, with the version it starts from, and asks for the changes it has not
 * seen, its own among them: finding it there is how it knows that it arrived,
 * even when the answer to it was lost.
 */

/**
 * A change to a note: to its text ([edit]), and to whether there is a note at
 * all ([exists]; null: says nothing about it). A deletion leaves the text as it
 * is, so that a note deleted on one device and edited on another comes back
 * whole.
 */
data class NoteChange(val edit: TextEdit, val exists: Boolean?) {
    fun then(next: NoteChange) = NoteChange(edit.then(next.edit), next.exists ?: exists)

    /** See [TextEdit.shiftedPast]. Against an edit made at the same time, a
     * deletion has no effect. */
    fun shiftedPast(other: NoteChange, first: Boolean) = NoteChange(
        edit.shiftedPast(other.edit, first),
        exists.takeUnless { it == false && other.exists == true },
    )
}

/** A change on its way to the server, made on the note's version [base]. [id]:
 * its own, the same when it is sent again. */
data class SentChange(val id: String, val base: Int, val change: NoteChange)

/** A change as the server applied it, making the note's version [version].
 * [merged]: others had come in between, which its device had not seen. */
data class AcceptedChange(val id: String, val version: Int, val change: NoteChange, val merged: Boolean)

/** What a device gets: the changes it has not seen, then the version and the
 * [noteChecksum] it must be at once it has applied them. */
data class NoteAnswer(val changes: List<AcceptedChange>, val version: Int, val checksum: Long)

/** A note on the server, with every change since its first. */
data class ServerNote(
    val text: String = "",
    val exists: Boolean = false,
    val changes: List<AcceptedChange> = emptyList(),
) {
    val version: Int get() = changes.size

    /** Takes [sent], shifted past the changes its device had not seen. One
     * that is here already changes nothing. */
    fun receive(sent: SentChange): ServerNote {
        if (changes.any { it.id == sent.id }) return this
        require(sent.base in 0..version) { "A change on version ${sent.base}, of a note at $version." }
        val change = changes.drop(sent.base).fold(sent.change) { mine, theirs -> mine.shiftedPast(theirs.change, first = false) }
        return ServerNote(
            text = change.edit.apply(text),
            exists = change.exists ?: exists,
            changes = changes + AcceptedChange(sent.id, version + 1, change, merged = sent.base < version),
        )
    }

    /** For a device that is at [seen]. */
    fun answer(seen: Int) = NoteAnswer(changes.drop(seen), version, noteChecksum(text, exists))
}

/**
 * A note on a device. [text] and [exists] are what the user sees, with the
 * user's own changes: [sent], on its way, and then [waiting], made meanwhile.
 * [version] is the server's last one seen here, those two not in it.
 */
data class DeviceNote(
    val text: String = "",
    val exists: Boolean = false,
    val version: Int = 0,
    val sent: SentChange? = null,
    val waiting: NoteChange? = null,
) {
    /** Everything here is on the server too. */
    val isSynced: Boolean get() = sent == null && waiting == null

    /** The user wrote [new] in place of the text. On a deleted note, a new one
     * takes its place. */
    fun edited(new: String): DeviceNote =
        if (exists && new == text) this else changed(NoteChange(editBetween(text, new), exists = true))

    fun deleted(): DeviceNote =
        if (!exists) this else changed(NoteChange(TextEdit.nothing(text.length), exists = false))

    private fun changed(change: NoteChange) = copy(
        text = change.edit.apply(text),
        exists = change.exists ?: exists,
        waiting = waiting?.then(change) ?: change,
    )

    /** With what there is to send in [sent]: the change not answered yet, again,
     * or else the one waiting, as [id]. */
    fun sending(id: String): DeviceNote =
        if (sent != null || waiting == null) this else copy(sent = SentChange(id, version, waiting), waiting = null)

    /** With the changes of [answer] not seen yet. An old answer, arriving
     * late, changes nothing. */
    fun received(answer: NoteAnswer): DeviceNote = answer.changes.fold(this) { note, change -> note.received(change) }

    private fun received(accepted: AcceptedChange): DeviceNote {
        if (accepted.version <= version) return this
        require(accepted.version == version + 1) { "Version ${accepted.version}, on a device at $version." }
        // This device's own: its text has it already.
        if (accepted.id == sent?.id) return copy(version = accepted.version, sent = null)
        // The server's order: the change that arrived comes first.
        val pastSent = if (sent == null) accepted.change else accepted.change.shiftedPast(sent.change, first = true)
        val pastBoth = if (waiting == null) pastSent else pastSent.shiftedPast(waiting, first = true)
        return DeviceNote(
            text = pastBoth.edit.apply(text),
            exists = pastBoth.exists ?: exists,
            version = accepted.version,
            sent = sent?.let { SentChange(it.id, accepted.version, it.change.shiftedPast(accepted.change, first = false)) },
            waiting = waiting?.shiftedPast(pastSent, first = false),
        )
    }

    /** False when this note should be the server's and is not: a mistake
     * somewhere, from which the device recovers by taking the whole text. */
    fun agreesWith(answer: NoteAnswer): Boolean =
        !isSynced || version != answer.version || noteChecksum(text, exists) == answer.checksum
}

/** A number that tells two notes apart, the same on every machine (FNV-1a, 64
 * bits). */
fun noteChecksum(text: String, exists: Boolean): Long {
    var hash = -0x340d631b7bdddcdbL
    fun add(value: Int) {
        hash = (hash xor value.toLong()) * 0x100000001b3L
    }
    add(if (exists) 1 else 0)
    for (c in text) {
        add(c.code and 0xff)
        add(c.code shr 8)
    }
    return hash
}
