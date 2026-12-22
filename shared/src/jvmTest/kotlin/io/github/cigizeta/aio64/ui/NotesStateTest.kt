package io.github.cigizeta.aio64.ui

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.GameRef
import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.LiveGame
import io.github.cigizeta.aio64.chess.Trees
import io.github.cigizeta.aio64.notes.NoteStore
import io.github.cigizeta.aio64.notes.noteKey
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NotesStateTest {
    private val dir = Files.createTempDirectory("notes").toFile()
    private val ref = GameRef("lichess", "abcdefgh")

    private fun state(tree: GameTree = GameTree(ref = ref)) =
        AnalysisState(Trees(tree)).also { it.notes = NotesState(NoteStore(dir)) }

    @Test
    fun oneSessionOneVersion() {
        val state = state()
        val notes = state.notes!!
        state.editNote()
        notes.type("The")
        notes.saveDraft()
        notes.type("The start")
        notes.saveDraft()
        notes.endEditing()
        assertTrue(state.hasNote())
        assertEquals("The start", notes.text(ref))
        assertEquals(1, notes.index[noteKey(ref)]?.version)
    }

    @Test
    fun oneNoteForTheWholeGame() {
        val state = state()
        state.editNote()
        state.notes!!.type("plan: queenside")
        state.notes!!.endEditing()
        state.tree.play(state.tree.current.position.moveFromUci("e2e4")!!)
        assertTrue(state.hasNote(), "the note is the game's, not the position's")
    }

    @Test
    fun anAnalysisHasNoNote() {
        val state = state(GameTree())
        state.editNote()
        assertNull(state.notes!!.editing)
        assertFalse(state.hasNote())
    }

    @Test
    fun aKilledSessionIsSavedAtTheNextStart() {
        val state = state()
        state.editNote()
        state.notes!!.type("unfinished")
        state.notes!!.saveDraft()
        // No endEditing: the app was killed.
        val again = state()
        assertEquals("unfinished", again.notes!!.text(ref))
    }

    @Test
    fun hidingTheAppEndsTheSession() {
        val state = state()
        state.editNote()
        state.notes!!.type("kept")
        state.appHidden(true)
        assertNull(state.notes!!.editing)
        assertTrue(state.hasNote())
    }

    @Test
    fun emptiedTheNoteIsGone() {
        val state = state()
        val notes = state.notes!!
        state.editNote()
        notes.type("something")
        notes.endEditing()
        state.editNote()
        notes.type("")
        notes.endEditing()
        assertFalse(state.hasNote())
    }

    @Test
    fun theNoteOutlivesThePlay() {
        // Written while playing...
        val live = state(GameTree(ref = ref, live = LiveGame(ref.id, Color.WHITE)))
        live.editNote()
        live.notes!!.type("written in play")
        live.notes!!.endEditing()
        // ...the same game, finished, shows it.
        assertTrue(state().hasNote())
    }
}
