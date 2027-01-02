package io.github.cigizeta.aio64.notes

/** A step of a [TextEdit]. Characters are counted as Kotlin's strings do. */
sealed interface EditStep {
    data class Keep(val count: Int) : EditStep
    data class Delete(val count: Int) : EditStep
    data class Insert(val text: String) : EditStep
}

/**
 * A change to a text, as a walk through the whole of it: so many characters
 * kept, so many deleted, these inserted. Two devices send their edits, never
 * their texts, so that both changes stay when a note was edited on both
 * (developer, 2027-01-02, as Google Docs does).
 *
 * Always written in one way (see [Builder]), so that equal edits are equal.
 */
class TextEdit private constructor(val steps: List<EditStep>) {
    /** How long a text this edit is for. */
    val before: Int = steps.sumOf {
        when (it) {
            is EditStep.Keep -> it.count
            is EditStep.Delete -> it.count
            is EditStep.Insert -> 0
        }
    }

    /** How long the text is afterwards. */
    val after: Int = steps.sumOf {
        when (it) {
            is EditStep.Keep -> it.count
            is EditStep.Delete -> 0
            is EditStep.Insert -> it.text.length
        }
    }

    /** [text] after this edit. Refused for a text of another length: it is not
     * the one the edit was made on, and would be spoiled. */
    fun apply(text: String): String {
        require(text.length == before) { "An edit for $before characters, on ${text.length}." }
        var at = 0
        return buildString(after) {
            for (step in steps) {
                when (step) {
                    is EditStep.Keep -> {
                        append(text, at, at + step.count)
                        at += step.count
                    }
                    is EditStep.Delete -> at += step.count
                    is EditStep.Insert -> append(step.text)
                }
            }
        }
    }

    /** This edit and then [next], as one. */
    fun then(next: TextEdit): TextEdit {
        require(after == next.before) { "An edit for ${next.before} characters, after one that leaves $after." }
        val mine = Walk(steps)
        val theirs = Walk(next.steps)
        val both = Builder()
        while (true) {
            val a = mine.step
            val b = theirs.step
            if (a is EditStep.Delete) {
                both.delete(a.count)
                mine.pass()
                continue
            }
            if (b is EditStep.Insert) {
                both.insert(b.text)
                theirs.pass()
                continue
            }
            if (a == null || b == null) break
            // What this edit leaves, next walks through.
            val count = minOf(a.length, b.length)
            when {
                a is EditStep.Insert -> if (b is EditStep.Keep) both.insert(a.text.substring(0, count))
                b is EditStep.Keep -> both.keep(count)
                else -> both.delete(count)
            }
            mine.pass(count)
            theirs.pass(count)
        }
        return both.build()
    }

    /**
     * This edit, for a text that [other], made on the same text at the same
     * time, has already changed. What both delete is deleted once; what one
     * inserts inside what the other deletes stays. When both insert at the same
     * place, this one's text comes before if [first].
     *
     * `a` and then `b.shiftedPast(a, false)` gives the same text as `b` and
     * then `a.shiftedPast(b, true)`: devices that disagreed about this would
     * have different texts for ever.
     */
    fun shiftedPast(other: TextEdit, first: Boolean): TextEdit {
        require(before == other.before) { "Two edits of different texts: $before and ${other.before} characters." }
        val mine = Walk(steps)
        val theirs = Walk(other.steps)
        val shifted = Builder()
        while (true) {
            val a = mine.step
            val b = theirs.step
            if (a is EditStep.Insert && (first || b !is EditStep.Insert)) {
                shifted.insert(a.text)
                mine.pass()
                continue
            }
            if (b is EditStep.Insert) {
                shifted.keep(b.text.length)
                theirs.pass()
                continue
            }
            if (a == null || b == null) break
            val count = minOf(a.length, b.length)
            // What the other deleted is no longer there to keep or delete.
            if (b is EditStep.Keep) {
                if (a is EditStep.Keep) shifted.keep(count) else shifted.delete(count)
            }
            mine.pass(count)
            theirs.pass(count)
        }
        return shifted.build()
    }

    override fun equals(other: Any?): Boolean = other is TextEdit && other.steps == steps
    override fun hashCode(): Int = steps.hashCode()
    override fun toString(): String = steps.toString()

    /** Writes an edit in the one way: no empty step, no two of a kind in a
     * row, and at one place the insertion before the deletion. */
    class Builder {
        private val steps = mutableListOf<EditStep>()

        fun keep(count: Int): Builder = apply {
            if (count == 0) return@apply
            val last = steps.lastOrNull()
            if (last is EditStep.Keep) steps[steps.lastIndex] = EditStep.Keep(last.count + count) else steps += EditStep.Keep(count)
        }

        fun delete(count: Int): Builder = apply {
            if (count == 0) return@apply
            val last = steps.lastOrNull()
            if (last is EditStep.Delete) steps[steps.lastIndex] = EditStep.Delete(last.count + count) else steps += EditStep.Delete(count)
        }

        fun insert(text: String): Builder = apply {
            if (text.isEmpty()) return@apply
            val place = if (steps.lastOrNull() is EditStep.Delete) steps.lastIndex else steps.size
            val before = steps.getOrNull(place - 1)
            if (before is EditStep.Insert) {
                steps[place - 1] = EditStep.Insert(before.text + text)
            } else {
                steps.add(place, EditStep.Insert(text))
            }
        }

        fun build(): TextEdit = TextEdit(steps.toList())
    }

    /** Goes through [steps], also a part of one at a time. */
    private class Walk(private val steps: List<EditStep>) {
        private var next = 1

        /** The step here, or what is left of it; null at the end. */
        var step: EditStep? = steps.firstOrNull()
            private set

        fun pass() {
            step = steps.getOrNull(next++)
        }

        fun pass(count: Int) {
            val here = step ?: return
            if (count == here.length) return pass()
            step = when (here) {
                is EditStep.Keep -> EditStep.Keep(here.count - count)
                is EditStep.Delete -> EditStep.Delete(here.count - count)
                is EditStep.Insert -> EditStep.Insert(here.text.substring(count))
            }
        }
    }

    companion object {
        /** The edit that changes nothing in a text of [length] characters. */
        fun nothing(length: Int): TextEdit = Builder().keep(length).build()
    }
}

private val EditStep.length: Int
    get() = when (this) {
        is EditStep.Keep -> count
        is EditStep.Delete -> count
        is EditStep.Insert -> text.length
    }

/** The edit from [old] to [new]: what is between their common start and their
 * common end is replaced. */
fun editBetween(old: String, new: String): TextEdit {
    var start = old.commonPrefixWith(new).length
    // A symbol of two characters (an emoji) is never cut in half: two of them
    // can have the same first half.
    if (start > 0 && old[start - 1].isHighSurrogate()) start--
    var end = minOf(old.commonSuffixWith(new).length, minOf(old.length, new.length) - start)
    if (end > 0 && old[old.length - end].isLowSurrogate()) end--
    return TextEdit.Builder()
        .keep(start)
        .insert(new.substring(start, new.length - end))
        .delete(old.length - end - start)
        .keep(end)
        .build()
}
