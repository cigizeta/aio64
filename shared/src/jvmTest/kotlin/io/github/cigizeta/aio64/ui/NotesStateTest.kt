package io.github.cigizeta.aio64.ui

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.GameRef
import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.LiveGame
import io.github.cigizeta.aio64.chess.Trees
import io.github.cigizeta.aio64.chess.WatchedGame
import io.github.cigizeta.aio64.games.GameRecord
import io.github.cigizeta.aio64.lichess.Correspondence
import io.github.cigizeta.aio64.lichess.FakeLichessApi
import io.github.cigizeta.aio64.lichess.GameState
import io.github.cigizeta.aio64.lichess.GameUpdate
import io.github.cigizeta.aio64.lichess.OngoingGame
import io.github.cigizeta.aio64.lichess.OngoingStore
import io.github.cigizeta.aio64.lichess.Player
import io.github.cigizeta.aio64.notes.NoteStore
import io.github.cigizeta.aio64.notes.Notes
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Site
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NotesStateTest {
    private val store = NoteStore(Files.createTempDirectory("notes").toFile())

    private fun state(tree: GameTree = GameTree(), notes: Notes = store) =
        AnalysisState(Trees(tree)).also {
            it.useOneBoard()
            it.notes = NotesState(notes)
        }

    private fun AnalysisState.playAll(vararg uci: String) {
        for (move in uci) play(tree.current.position.moveFromUci(move)!!)
    }

    /** Writes [text] on the board's position and saves it. */
    private fun AnalysisState.write(text: String) {
        editNote()
        notes!!.type(text)
        notes!!.save()
    }

    /** The note shown for the board's position. */
    private fun AnalysisState.shown() = noteHere?.let { notes!!.view(it) }

    private fun gameState(moves: List<String>) = GameState(
        moves = moves, whiteMillis = 1000, blackMillis = 1000, status = "started", winner = null,
        whiteOffersDraw = false, blackOffersDraw = false,
    )

    @Test
    fun twoMoveOrdersReachTheSameNote() {
        val state = state()
        state.playAll("g1f3", "g8f6", "b1c3")
        state.write("two knights")
        assertEquals("two knights", state.shown()?.text)
        state.back()
        assertFalse(state.hasNote(), "the position before has none")
        state.first()
        state.playAll("b1c3", "g8f6", "g1f3")
        assertEquals("two knights", state.shown()?.text)
        // Both moves are marked in the move list.
        assertEquals(2, state.tree.root.children.count { first -> state.hasNote(first.children[0].children[0]) })
    }

    @Test
    fun aNewNoteIsAnEmptyPageAndADraft() {
        val state = state()
        state.editNote()
        assertEquals("", state.notes!!.editing?.text)
        state.notes!!.save()
        assertFalse(state.hasNote(), "empty, it is not created")
        state.write("text")
        assertEquals(true, state.shown()?.draft)
        state.notes!!.setDraft(state.noteHere!!, false)
        assertEquals(false, state.shown()?.draft)
        state.write("text changed")
        assertEquals(false, state.shown()?.draft, "a save leaves the switch alone")
    }

    @Test
    fun leavingKeepsTheTextUnsaved() {
        val state = state()
        state.write("saved")
        state.editNote()
        state.notes!!.type("saved, and more")
        state.notes!!.leave()
        assertNull(state.notes!!.editing)
        assertEquals("saved, and more", state.shown()?.text)
        assertEquals(false, state.shown()?.isSaved)
        assertEquals(listOf("saved"), store.saved().map { it.text })

        // The switch would leave the text behind.
        state.notes!!.setDraft(state.noteHere!!, false)
        assertEquals(true, state.shown()?.draft)

        // Edit goes on from there; typed back as it was, nothing is left.
        state.editNote()
        assertEquals("saved, and more", state.notes!!.editing?.text)
        state.notes!!.type("saved")
        state.notes!!.leave()
        assertEquals(true, state.shown()?.isSaved)
        assertTrue(store.unsaved().isEmpty())
    }

    @Test
    fun aKilledAppKeepsTheTextUnsaved() {
        val state = state()
        state.editNote()
        state.notes!!.type("unfinished")
        state.notes!!.keep()
        // No leave: the app was killed.
        val again = state()
        assertEquals("unfinished", again.shown()?.text)
        assertEquals(false, again.shown()?.isSaved)
        again.editNote()
        again.notes!!.save()
        assertEquals(true, again.shown()?.isSaved)
    }

    @Test
    fun hidingTheAppOrMovingLeavesTheEditor() {
        val state = state()
        state.editNote()
        state.notes!!.type("kept")
        state.appHidden(true)
        assertNull(state.notes!!.editing)
        assertTrue(state.hasNote())

        state.editNote()
        state.flip()
        assertNotNull(state.notes!!.editing, "the same position")
        state.playAll("e2e4")
        assertNull(state.notes!!.editing)
        assertFalse(state.hasNote())
    }

    @Test
    fun emptiedAndSavedTheNoteIsGone() {
        val state = state()
        state.write("something")
        state.editNote()
        state.notes!!.type("")
        state.notes!!.leave()
        assertEquals("", state.shown()?.text, "not before it is saved")
        state.editNote()
        state.notes!!.save()
        assertFalse(state.hasNote())
    }

    @Test
    fun everyBoardHasNotesButTv() {
        state(GameTree(ref = GameRef("lichess", "abcdefgh"), live = LiveGame("abcdefgh", Color.WHITE))).write("while playing")
        assertTrue(state().hasNote())
        val tv = state(GameTree().also { it.watched = WatchedGame("g1", betweenBots = true) })
        assertFalse(tv.hasNote())
        tv.editNote()
        assertNull(tv.notes!!.editing)
    }

    @Test
    fun theOpponentsMoveDoesNotCloseTheEditor() {
        val state = state(GameTree(ref = GameRef("lichess", "g1"), live = LiveGame("g1", Color.WHITE)))
        state.editNote()
        state.notes!!.type("half a sent")
        state.applyLive("g1", GameUpdate.State(gameState(listOf("e2e4", "e7e5"))))
        assertEquals("e5", state.tree.current.san)
        assertEquals("half a sent", state.notes!!.editing?.text)
        state.notes!!.leave()
        assertFalse(state.hasNote(), "the text is on the position it was written for")
        state.first()
        assertEquals("half a sent", state.shown()?.text)
    }

    @Test
    fun aFailedSaveKeepsTheEditorAndItsText() {
        var broken = true
        val state = state(notes = object : Notes by store {
            override fun save(key: String, text: String, draft: Boolean, base: Long) =
                if (broken) throw IOException("the disk is full") else store.save(key, text, draft, base)
        })
        state.write("text")
        assertNotNull(state.notes!!.problem)
        assertEquals("text", state.notes!!.editing?.text)
        broken = false
        state.notes!!.save()
        assertNull(state.notes!!.editing)
        assertEquals(true, state.shown()?.isSaved)
    }

    @Test
    fun changedMeanwhileOneTextWins() {
        for (mine in listOf(true, false)) {
            val state = state()
            state.write("first $mine")
            state.editNote()
            state.notes!!.type("mine $mine")
            val stored = store.saved().single()
            store.save(stored.key, "theirs $mine", draft = true, base = stored.version)
            state.notes!!.save()
            assertEquals("theirs $mine", state.notes!!.conflict?.stored?.text)
            assertEquals("mine $mine", state.notes!!.conflict?.mine)
            state.notes!!.resolve(keepMine = mine)
            assertNull(state.notes!!.conflict)
            assertNull(state.notes!!.editing)
            assertEquals(if (mine) "mine $mine" else "theirs $mine", state.shown()?.text)
            assertEquals(true, state.shown()?.isSaved)
            assertEquals(state.shown()?.text, store.saved().single().text)
        }
    }

    // --- The Notes page ---

    @Test
    fun aNoteOpensOnTheAnalysisBoardAndBackReturns() {
        val state = state()
        state.playAll("e2e4", "e7e5")
        state.write("the open games")
        val key = state.noteHere!!
        state.first()
        state.showTab(HomeTab.More)
        state.notesOpen = true

        // The analysis on the board has the position: it is not replaced.
        state.openNote(key)
        assertTrue(state.boardShown)
        assertFalse(state.notesOpen)
        assertEquals(PortraitTab.Notes, state.wantedTab)
        assertEquals("e5", state.tree.current.san)
        assertTrue(state.portraitBack())
        assertTrue(state.notesOpen)
        assertFalse(state.boardShown)

        // It has not: the board starts from the position.
        state.clearAnalysis()
        state.openNote(key)
        assertEquals(key, state.noteHere)
        assertNull(state.tree.current.parent)
        assertEquals("the open games", state.shown()?.text)
    }

    @Test
    fun backGoesFromTheBoardToTheListThenTheMenuThenMore() {
        val state = state()
        state.write("a note")
        state.showTab(HomeTab.More)
        state.openNotes()
        assertNull(state.notesList)
        state.openNotesList(AnalysisState.NotesList.Trash)
        state.notesPage = 2
        state.openNote(state.noteHere!!)
        assertFalse(state.notesOpen)

        assertTrue(state.portraitBack())
        assertTrue(state.notesOpen)
        assertEquals(AnalysisState.NotesList.Trash, state.notesList)
        assertEquals(2, state.notesPage)
        state.notesBack()
        assertNull(state.notesList)
        assertTrue(state.notesOpen)
        state.notesBack()
        assertFalse(state.notesOpen)
    }

    @Test
    fun anOngoingGamesPositionNeverOpensOnABoardWithAnEngine() {
        val state = state()
        state.playAll("e2e4", "e7e5")
        state.write("my plan")
        val key = state.noteHere!!
        val game = OngoingGame(
            gameId = "g1", myColor = Color.WHITE, opponent = Player("Bob", 1900), isMyTurn = true,
            secondsLeft = 1000, fen = state.tree.current.position.fen, lastMove = "e7e5", rated = true,
        )
        val service = Correspondence(
            api = FakeLichessApi().also { it.ongoingGames = listOf(game) },
            store = NoGames, owner = { Account(Site.Lichess, "Alice") },
            scope = CoroutineScope(Dispatchers.Unconfined), io = Dispatchers.Unconfined,
        )
        runBlocking { service.readAll() }
        state.correspondence = service
        state.lichessOwner = { "Alice" }
        state.openNote(key)
        assertTrue(state.isLive)
        assertFalse(state.engineAllowed)
        assertEquals("my plan", state.shown()?.text)
    }

    private object NoGames : OngoingStore {
        override suspend fun ongoing(owner: Account) = emptyList<OngoingGame>()
        override suspend fun saveOngoing(owner: Account, games: List<OngoingGame>) {}
        override suspend fun listedBefore(owner: Account) = false
        override suspend fun deleteOngoing(owner: Account, gameId: String) {}
        override suspend fun finish(owner: Account, record: GameRecord) {}
    }
}
