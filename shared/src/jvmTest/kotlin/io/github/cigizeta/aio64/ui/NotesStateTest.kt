package io.github.cigizeta.aio64.ui

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.LiveGame
import io.github.cigizeta.aio64.chess.Trees
import io.github.cigizeta.aio64.notes.NoteStore
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NotesStateTest {
    private val dir = Files.createTempDirectory("notes").toFile()

    private fun state(tree: GameTree = GameTree()) =
        AnalysisState(Trees(tree)).also { it.notes = NotesState(NoteStore(dir)) }

    @Test
    fun oneSessionOneVersion() {
        val state = state()
        val notes = state.notes!!
        notes.startEditing(state.tree.current)
        notes.type("The")
        notes.saveDraft()
        notes.type("The start")
        notes.saveDraft()
        notes.endEditing()
        assertTrue(state.hasNote())
        assertEquals("The start", notes.text(state.tree.current.position))
        assertEquals(1, notes.index[state.tree.current.position.zobrist]?.version)
    }

    @Test
    fun aKilledSessionIsSavedAtTheNextStart() {
        val state = state()
        state.notes!!.startEditing(state.tree.current)
        state.notes!!.type("unfinished")
        state.notes!!.saveDraft()
        // No endEditing: the app was killed.
        val again = state()
        assertEquals("unfinished", again.notes!!.text(again.tree.current.position))
    }

    @Test
    fun hidingTheAppEndsTheSession() {
        val state = state()
        state.notes!!.startEditing(state.tree.current)
        state.notes!!.type("kept")
        state.appHidden(true)
        assertNull(state.notes!!.editing)
        assertTrue(state.hasNote())
    }

    @Test
    fun emptiedTheNoteIsGone() {
        val state = state()
        val notes = state.notes!!
        notes.startEditing(state.tree.current)
        notes.type("something")
        notes.endEditing()
        notes.startEditing(state.tree.current)
        notes.type("")
        notes.endEditing()
        assertFalse(state.hasNote())
    }

    @Test
    fun notesShowInALiveGame() {
        // Written while analyzing...
        val analysis = state()
        analysis.notes!!.startEditing(analysis.tree.current)
        analysis.notes!!.type("prepared")
        analysis.notes!!.endEditing()
        // ...the same position in a live game shows it: your own notes are
        // fair in correspondence (developer, 2026-12-21).
        val live = state(GameTree(live = LiveGame("abcdefgh", Color.WHITE)))
        assertTrue(live.hasNote())
    }

    @Test
    fun titles() {
        val tree = GameTree()
        assertEquals("Starting position", NotesState.title(tree.current))
        val e4 = tree.current.position.moveFromUci("e2e4")!!
        tree.play(e4)
        assertEquals("after 1. e4", NotesState.title(tree.current))
        tree.play(tree.current.position.moveFromUci("e7e5")!!)
        assertEquals("after 1... e5", NotesState.title(tree.current))
    }
}
