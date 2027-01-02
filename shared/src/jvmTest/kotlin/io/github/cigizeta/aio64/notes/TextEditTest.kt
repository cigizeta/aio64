package io.github.cigizeta.aio64.notes

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** [text] with a piece of it, at random, replaced. Few letters, so that edits
 * often overlap; two emoji with the same first half. */
internal fun Random.edited(text: String): String {
    val letters = listOf("a", "b", " ", "\n", "è", "⩲", "\uD83D\uDE00", "\uD83D\uDE01")
    val places = (0..text.length).filter { it == 0 || it == text.length || !text[it].isLowSurrogate() }
    val (from, to) = List(2) { places.random(this) }.sorted()
    // Short deletions, or the texts would stay empty.
    val end = places.last { it <= minOf(to, from + 4) }
    return text.replaceRange(from, end, (0 until nextInt(5)).joinToString("") { letters.random(this) })
}

/** Fails on half an emoji. */
internal fun assertWhole(text: String) {
    text.encodeToByteArray(throwOnInvalidSequence = true)
}

class TextEditTest {
    /** The text after [a] and [b], both made on [text], [a] coming first; the
     * same whichever is applied first. */
    private fun merged(text: String, a: String, b: String): String {
        val first = editBetween(text, a)
        val second = editBetween(text, b)
        val one = second.shiftedPast(first, first = false).apply(a)
        val other = first.shiftedPast(second, first = true).apply(b)
        assertEquals(one, other, "$text: $first and $second")
        return one
    }

    @Test
    fun anEditSaysWhatChanged() {
        assertEquals(
            listOf(EditStep.Keep(1), EditStep.Insert("c"), EditStep.Delete(1), EditStep.Keep(1)),
            editBetween("Nf3", "Nc3").steps,
        )
        assertEquals(TextEdit.nothing(3), editBetween("Nf3", "Nf3"))
        assertEquals(emptyList(), editBetween("", "").steps)
        assertFailsWith<IllegalArgumentException> { editBetween("Nf3", "Nc3").apply("Nf3+") }
    }

    @Test
    fun editsOfDifferentPlacesAreBothKept() {
        assertEquals("[e4 c5; Nc3]", merged("[e4 e5; Nf3]", "[e4 c5; Nf3]", "[e4 e5; Nc3]"))
    }

    @Test
    fun atTheSamePlaceTheFirstComesBefore() {
        assertEquals("one two", merged("", "one ", "two"))
        assertEquals("aa", merged("", "a", "a"), "twice, as in Google Docs")
        assertEquals("Ncd2", merged("Nf3", "Nc3", "Nd2"), "nonsense, marked as a mistake")
    }

    @Test
    fun whatBothDeleteIsDeletedOnce() {
        assertEquals("ae", merged("abcde", "ade", "abe"))
    }

    @Test
    fun whatIsInsertedInsideADeletionStays() {
        assertEquals("aXe", merged("abcde", "ae", "abcXde"))
        assertEquals("aXe", merged("abcde", "abcXde", "ae"))
    }

    @Test
    fun anEmojiIsNotCutInHalf() {
        val grin = "\uD83D\uDE00"
        val beam = "\uD83D\uDE01"
        assertEquals(listOf(EditStep.Insert(beam), EditStep.Delete(2)), editBetween(grin, beam).steps)
        assertWhole(merged(grin, beam, "$grin!"))
        assertWhole(merged(grin, beam, "\uD83D\uDE02"))
    }

    @Test
    fun atRandom() {
        val random = Random(64)
        repeat(20_000) {
            var text = ""
            repeat(random.nextInt(6)) { text = random.edited(text) }
            val a = random.edited(text)
            val b = random.edited(a)
            assertEquals(a, editBetween(text, a).apply(text))
            val both = editBetween(text, a).then(editBetween(a, b))
            assertEquals(b, both.apply(text))
            // Edits of several pieces too, which editBetween never makes.
            val c = random.edited(text)
            val other = editBetween(text, c).then(editBetween(c, random.edited(c)))
            val one = other.shiftedPast(both, first = false).apply(both.apply(text))
            assertEquals(one, both.shiftedPast(other, first = true).apply(other.apply(text)), "$text: $both and $other")
            assertWhole(one)
        }
    }
}
