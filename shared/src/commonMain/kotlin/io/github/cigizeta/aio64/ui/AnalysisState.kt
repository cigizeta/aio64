package io.github.cigizeta.aio64.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.cigizeta.aio64.prompt.Prompt
import io.github.cigizeta.aio64.games.GameRecord
import io.github.cigizeta.aio64.games.GamesService
import io.github.cigizeta.aio64.book.GameBook
import io.github.cigizeta.aio64.games.OpeningBook
import io.github.cigizeta.aio64.games.key
import io.github.cigizeta.aio64.games.title
import io.github.cigizeta.aio64.games.isoDate
import io.github.cigizeta.aio64.games.speedOf
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Site
import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.GameRef
import io.github.cigizeta.aio64.chess.LiveGame
import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.chess.START_FEN
import io.github.cigizeta.aio64.lichess.GameClocks
import io.github.cigizeta.aio64.lichess.GameEnding
import io.github.cigizeta.aio64.lichess.GamePlayers
import io.github.cigizeta.aio64.lichess.Player
import io.github.cigizeta.aio64.lichess.TvGame
import io.github.cigizeta.aio64.lichess.TvGames
import io.github.cigizeta.aio64.lichess.WatchedState
import io.github.cigizeta.aio64.games.Lichess
import io.github.cigizeta.aio64.games.replaySan
import io.github.cigizeta.aio64.chess.WatchedGame
import io.github.cigizeta.aio64.lichess.Correspondence
import io.github.cigizeta.aio64.lichess.SeekChoices
import io.github.cigizeta.aio64.lichess.GameState
import io.github.cigizeta.aio64.lichess.GameUpdate
import io.github.cigizeta.aio64.lichess.OngoingGame
import io.github.cigizeta.aio64.lichess.LiveSync
import io.github.cigizeta.aio64.lichess.Sent
import io.github.cigizeta.aio64.engine.Analyzer
import io.github.cigizeta.aio64.engine.EngineException
import io.github.cigizeta.aio64.engine.EngineResult
import io.github.cigizeta.aio64.engine.InfoLine
import io.github.cigizeta.aio64.notes.noteKey
import io.github.cigizeta.aio64.notes.notePosition
import io.github.cigizeta.aio64.review.CachedEngine
import io.github.cigizeta.aio64.review.DRAWN_BY_RULE
import io.github.cigizeta.aio64.review.MoveClass
import io.github.cigizeta.aio64.review.ReviewEngine
import io.github.cigizeta.aio64.review.ReviewProgress
import io.github.cigizeta.aio64.review.ReviewRules
import kotlinx.coroutines.channels.Channel
import io.github.cigizeta.aio64.review.StoredReview
import io.github.cigizeta.aio64.review.review
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.Move
import io.github.cigizeta.aio64.chess.Node
import io.github.cigizeta.aio64.chess.Trees
import io.github.cigizeta.aio64.chess.Paste
import io.github.cigizeta.aio64.wikibook.WikiReader

/**
 * The analysis screen's state. The trees are plain mutable objects; every
 * change goes through here and bumps [revision], which composables read so
 * that they redraw.
 */
class AnalysisState(val trees: Trees = Trees()) {
    var revision by mutableIntStateOf(0)
        private set

    /** The square whose piece is picked up, or null. */
    var selected by mutableStateOf<Int?>(null)
        private set

    /** Promotion moves waiting for a piece choice, or empty. */
    var promotionChoices by mutableStateOf<List<Move>>(emptyList())
        private set

    /** A message to show once (e.g. the tree cap), or null. */
    var notice by mutableStateOf<String?>(null)

    /** The board's tree: the calculation while there is one. */
    val tree: GameTree get() = calculation ?: trees.current

    /**
     * The calculation: moves tried in your ongoing game, both sides', in one
     * line (developer, 2026-12-29). A tree of its own, a copy of the game up
     * to the position it started from, and never one of [trees]: whatever is
     * played on it, the game is untouched, nothing can be sent, and nothing
     * is saved. Not live, so the game's stream closes meanwhile, as when
     * another board is shown: the opponent's move is seen on return.
     */
    private var calculation by mutableStateOf<GameTree?>(null)

    /** Whether the board shows a calculation. */
    val calculating: Boolean get() = calculation != null

    /** Whether a calculation can start: in your ongoing game, not over, with
     * nothing waiting for an answer or on its way to Lichess. */
    fun canCalculate(): Boolean {
        revision
        return tree.isLive && !liveIsOver() && pendingMove == null && asking == null && outgoing == null && !opponentOffersDraw()
    }

    /** ☰'s Calculate: from the position shown, on either side's turn. */
    fun calculate() {
        if (!canCalculate()) return
        val game = tree
        val moves = game.current.path().map { it.move!!.uci }
        val copy = GameTree.fromUci(game.root.position.fen, moves, game.headers, game.ref) ?: return
        copy.last()
        copy.flipped = game.flipped
        copy.calculatedFrom = moves.size
        playCardOpen = false
        // The position stays the same, so the note's editor (open beside the
        // board in landscape) would too: notes are only read in a calculation.
        notes?.leave()
        calculation = copy
        changed()
    }

    /** Back to the game; the line is gone. */
    fun leaveCalculation() {
        if (calculation == null) return
        calculation = null
        changed()
    }

    /**
     * True while the board shows a Lichess correspondence game still being
     * played. Then no chip may help: no engine, no question to an AI; no
     * copy or paste, no moves but your own on your turn at the game's last
     * position. Books (the Explorer, the Wikibook) and your own notes stay
     * on, as they always were fair in correspondence. What may help is not
     * asked here but of [engineAllowed], [booksAllowed] and
     * [analysisAllowed], which also cover the watched games.
     */
    val isLive: Boolean get() {
        revision
        return tree.isLive
    }

    /** The board's [GameTree.copyAllowed]. */
    val copyAllowed: Boolean get() {
        revision
        return tree.copyAllowed
    }

    /** The board's [GameTree.engineAllowed]. */
    val engineAllowed: Boolean get() {
        revision
        return tree.engineAllowed
    }

    /** The board's [GameTree.booksAllowed]. */
    val booksAllowed: Boolean get() {
        revision
        return tree.booksAllowed
    }

    /** The board's [GameTree.analysisAllowed]. */
    val analysisAllowed: Boolean get() {
        revision
        return tree.analysisAllowed
    }

    /** True while the Settings dialog is open. */
    var settingsOpen: Boolean
        get() = settingsShown
        set(open) {
            settingsShown = open
            // The phone's engine stops while no board is shown.
            analyzeCurrent()
        }
    private var settingsShown by mutableStateOf(false)

    /** Portrait: About is shown in place of the app, as Settings. */
    var aboutOpen: Boolean
        get() = aboutShown
        set(open) {
            aboutShown = open
            analyzeCurrent()
        }
    private var aboutShown by mutableStateOf(false)

    /** The Lichess seeks are shown in place of the app, as About. */
    var seeksOpen: Boolean
        get() = seeksShown
        set(open) {
            seeksShown = open
            analyzeCurrent()
        }
    private var seeksShown by mutableStateOf(false)

    /** The TV page is shown in place of the app, as About. */
    var tvOpen: Boolean
        get() = tvShown
        set(open) {
            tvShown = open
            analyzeCurrent()
        }
    private var tvShown by mutableStateOf(false)

    /** Portrait: the bottom tab shown, or under the board. */
    var homeTab by mutableStateOf(HomeTab.Finished)
        private set

    /** Portrait: the board is shown, over [homeTab]. The app opens on the
     * Finished list. */
    var boardShown by mutableStateOf(false)
        private set

    // Plain fields, not observed: a list scrolling must not redraw the
    // screen at every frame. Read only when a list is shown again.
    var finishedScroll = ListScroll()
        private set
    var ongoingScroll = ListScroll()
        private set

    /** Portrait: where the user is, as the session keeps it: a watched
     * game's board, which is not saved, as the tab under it. */
    val place: PortraitPlace get() = PortraitPlace(homeTab, boardShown && tree.watched == null, finishedScroll, ongoingScroll)

    /** Portrait: the Ongoing games list is shown, in place of the board. */
    val ongoingShown: Boolean get() = !boardShown && homeTab == HomeTab.Ongoing

    /** Portrait: the Finished games list is shown, in place of the board. */
    val finishedShown: Boolean get() = !boardShown && homeTab == HomeTab.Finished

    /** Back where a session left the user. */
    fun restorePlace(saved: PortraitPlace) {
        homeTab = saved.tab
        boardShown = saved.board
        finishedScroll = saved.finishedScroll
        ongoingScroll = saved.ongoingScroll
    }

    /** Remembers where [tab]'s list is scrolled to, for coming back to it. */
    fun scrolled(tab: HomeTab, scroll: ListScroll) {
        when (tab) {
            HomeTab.Finished -> finishedScroll = scroll
            HomeTab.Ongoing -> ongoingScroll = scroll
            HomeTab.More -> {}
        }
    }

    /** Portrait: a bottom tab, its list (or More) in place of the board. */
    fun showTab(tab: HomeTab) {
        calculation = null
        cancelMove()
        playCardOpen = false
        asking = null
        homeTab = tab
        boardShown = false
        changed()
    }

    /** The board is shown, over the current tab: one of [trees], so a
     * calculation ends (a notification tapped opens its game). */
    private fun showBoard() {
        calculation = null
        boardShown = true
        fromNotes = false
    }

    /** Portrait's Analysis board, from More: as left, an empty one from
     * the starting position the first time; Back returns to More. */
    fun showAnalysis() {
        cancelMove()
        playCardOpen = false
        asking = null
        val index = trees.analysisIndex
        if (index >= 0) trees.select(index) else trees.openAlone(GameTree())
        showBoard()
        changed()
    }

    /** The Analysis board's Clear analysis: emptied to the starting position. */
    fun clearAnalysis() {
        if (trees.kind(tree) != Trees.Kind.ANALYSIS) return
        open(GameTree())
    }

    /** Whether the board shown is the Analysis tab's (Clear analysis and Paste
     * are its own); on the desktop, every analysis board. */
    val onAnalysisBoard: Boolean get() = trees.kind(tree) == Trees.Kind.ANALYSIS

    /** The Finished games page shown, from 0: kept while other screens are
     * shown, and in the session. */
    var finishedPage by mutableStateOf(0)

    /** The Analysis board's tab last shown: where it opens, and kept in the
     * session by the desktop. Never Game review, which it lacks. */
    var analysisTab by mutableStateOf(PortraitTab.Moves)

    /** The same for the finished games: a memory of their own, so that a
     * look at the Analysis board does not change it (developer, 2026-12-30). */
    var finishedTab by mutableStateOf(PortraitTab.Moves)

    /** The tab the board just opened must show, whatever tab was open: the
     * screen takes it and sets it back to null. Not by [analysisTab] or
     * [finishedTab], which the screen writes, with the tabs it remembers. */
    var wantedTab by mutableStateOf<PortraitTab?>(null)

    /** Whether the board shown has [tab]; the others are greyed out. */
    fun hasTab(tab: PortraitTab): Boolean = when {
        tab == PortraitTab.Moves -> true
        // A watched game has only its moves, once over too.
        tree.watched != null -> false
        // Your ongoing game, or a calculation in it.
        isLive || calculating -> tab.inPlay
        // Only a stored finished game can be reviewed (developer, 2026-12-30).
        tab == PortraitTab.Review -> reviewKey() != null
        else -> true
    }

    /** The first game of the Finished games page last read ("site/id"),
     * and [gamesRevision] then: after a sync, the page is the one this
     * game is on now (newer games push it down), so the same games stay in
     * view (developer). */
    var finishedAnchor: String? = null

    /** The Finished games page last read, shown at once when the tab is
     * shown again (in memory only: after a restart it is read anew). */
    internal var finishedShownPage: FinishedPage? = null
    var finishedReadAt: Int = -1

    /** The followed account Finished games shows, or null for all of them;
     * kept in the session. */
    var finishedAccount by mutableStateOf<Account?>(null)
        private set

    /** Filters Finished games by [account] (null: all), from page 1. */
    fun filterFinished(account: Account?) {
        if (account == finishedAccount) return
        finishedAccount = account
        finishedPage = 0
        finishedAnchor = null
    }

    fun showFinished() = showTab(HomeTab.Finished)

    /** Portrait's play screen: ☰'s card (Offer draw, Resign, Flip board) is
     * open over the moves. Back closes it first. */
    var playCardOpen by mutableStateOf(false)
        private set

    fun openPlayCard() {
        playCardOpen = true
    }

    /** Closes the card, and drops a question it was asking. */
    fun closePlayCard() {
        playCardOpen = false
        asking = null
        changed()
    }

    fun showOngoing() = showTab(HomeTab.Ongoing)

    /**
     * Portrait's Back, the system's and the title row's alike: a note being
     * written, a calculation (back to its game), a move waiting to be sent, then the play card, then the board
     * back to its list (the playing board to Ongoing, a watched game to TV, a
     * note's position to Notes). False on a bottom tab: the system then does
     * what it does (the app closes).
     */
    fun portraitBack(): Boolean {
        when {
            notes?.editing != null -> notes?.leave()
            calculating -> leaveCalculation()
            isLive && pendingMove != null -> takeBack()
            playCardOpen -> closePlayCard()
            boardShown && tree.watched != null -> {
                showTab(HomeTab.More)
                tvOpen = true
            }
            boardShown && fromNotes -> {
                showTab(HomeTab.More)
                notesOpen = true
            }
            boardShown -> showTab(if (isLive) HomeTab.Ongoing else homeTab)
            else -> return false
        }
        return true
    }


    /** The local game databases; set by the app at startup. */
    var games: GamesService? = null

    /** Lichess correspondence play (the Ongoing tab); set by the app. */
    var correspondence: Correspondence? = null

    /** The watched accounts and their games (the TV page); set by the app. */
    var tv: TvGames? = null

    /** The Lichess token's account, or null without a token; set by the app. */
    var lichessOwner: () -> String? = { null }

    /** The seek form's last choices, for its next opening; set by the app at
     * startup, from the settings. */
    var seekChoices: SeekChoices = SeekChoices()

    /** Saves the choices of a seek just posted; set by the app at startup. */
    var onSeekChoices: (SeekChoices) -> Unit = {}

    fun rememberSeek(choices: SeekChoices) {
        seekChoices = choices
        onSeekChoices(choices)
    }

    /** Whether moves make a sound, on every board; set by the app at startup,
     * from the settings, then by ☰ ([toggleSound]). */
    var soundOn by mutableStateOf(false)

    /** Saves [soundOn]; set by the app at startup. */
    var onSound: (Boolean) -> Unit = {}

    /** Plays the sound of a move, one for all; set by the app at startup. */
    var playSound: () -> Unit = {}

    /** Turned on, it is heard once, so that its volume is known. */
    fun toggleSound() {
        soundOn = !soundOn
        onSound(soundOn)
        if (soundOn) playSound()
    }

    /** Whether a move made now would sound: only from a board in sight. */
    val movesSound: Boolean get() = soundOn && inSight && !boardHidden

    /** A move made just now. */
    private fun sound() {
        if (movesSound) playSound()
    }

    /** Whether the Explorer shows the table of lines, not the list of moves;
     * set by the app at startup, from the settings, then by its icons. */
    var explorerLines by mutableStateOf(false)

    /** How many move numbers of the table fit the screen, measured by its tab:
     * [ExplorerReader] reads lines of that length. */
    internal var explorerColumns by mutableStateOf(MAX_TABLE_COLUMNS)

    /** Saves [explorerLines]; set by the app at startup. */
    var onExplorerLines: (Boolean) -> Unit = {}

    fun showExplorerLines(lines: Boolean) {
        if (lines == explorerLines) return
        explorerLines = lines
        onExplorerLines(lines)
    }

    /** Reads the Explorer's book of games, null when this build has none; set
     * by the app at startup. Slow the first time: not on the UI's thread. */
    var book: () -> GameBook? = { null }

    /** Wikibooks' opening book, for its tab; set by the app at startup, null
     * where there is no such tab. */
    var wikibook: WikiReader? = null

    /** The user's notes, one per position; set by the app at startup, null
     * where there is no Notes tab. */
    var notes: NotesState? = null

    /** The key of the note on the board's position, there or to be written:
     * on every board, your ongoing games too, your own notes being fair in
     * correspondence as an opening book is; but not on a watched game, during
     * it or after (developer, 2026-12-26), where it is null. */
    val noteHere: String? get() = if (tree.watched != null) null else noteKey(tree.current.position)

    /** The finished games marked as studied, as the database holds them; only
     * the user marks them, never a review or a note (developer,
     * 2026-12-25). */
    var studiedGames by mutableStateOf<Set<Pair<Site, String>>>(emptySet())
        private set

    /** Reads [studiedGames]: called once by the app, at its start. */
    suspend fun loadStudied() {
        val games = games ?: return
        try {
            studiedGames = games.studied()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            notice = "The studied games could not be read: ${e.message ?: e::class.simpleName}"
        }
    }

    /** The board's game, if it can be marked as studied: a finished one, not
     * a watched one. */
    private fun studyKey(): Pair<Site, String>? = if (tree.watched != null) null else reviewKey()

    /** Whether the board's game is marked as studied; null when it cannot be. */
    fun isStudied(): Boolean? = studyKey()?.let { it in studiedGames }

    /** ☰'s "Mark as studied" and "Mark as not studied". */
    suspend fun markStudied(studied: Boolean) {
        val key = studyKey() ?: return
        val games = games ?: return
        // Not cut short by leaving the screen: written, it must show too.
        withContext(NonCancellable) {
            try {
                games.setStudied(key.first, key.second, studied)
                studiedGames = if (studied) studiedGames + key else studiedGames - key
            } catch (e: Exception) {
                notice = "The mark could not be saved: ${e.message ?: e::class.simpleName}"
            }
        }
    }

    /** Whether [node]'s position, the board's by default, has a note. */
    fun hasNote(node: Node = tree.current): Boolean {
        val notes = notes ?: return false
        // The keys take some work: not for a whole move list without need.
        if (tree.watched != null || notes.isEmpty) return false
        return notes.has(noteKey(node.position))
    }

    /** Starts editing the note on the board's position. Not in a
     * calculation, which is for trying moves alone (developer, 2026-12-29). */
    fun editNote() {
        if (calculating) return
        val key = noteHere ?: return
        val node = tree.current
        positionShown = key
        val title = when {
            node.parent != null -> "Note after ${moveLabel(node)}"
            key == noteKey(Position.start()) -> "Starting position"
            // A pasted position, or one opened from the Notes page.
            else -> "Note on this position"
        }
        notes?.startEditing(key, title)
    }

    /** [noteHere] at the last change, to know when the position changes. */
    private var positionShown: String? = null

    /** The board shows another position: the note being written on the one
     * before is left, unsaved. Not when a live game's stream [arrived] with
     * the opponent's move: the editor must not close under the user's
     * fingers. */
    private fun leaveNote(arrived: Boolean) {
        val here = noteHere
        if (here == positionShown) return
        positionShown = here
        if (!arrived) notes?.leave()
    }

    /** The Notes page is shown in place of the app, as TV. */
    var notesOpen: Boolean
        get() = notesShown
        set(open) {
            notesShown = open
            analyzeCurrent()
        }
    private var notesShown by mutableStateOf(false)

    /** The lists of the Notes page, each a screen of its own. */
    enum class NotesList { NotSaved, Conflicts, Trash }

    /** The list shown on the Notes page; null: the menu of the three. Kept
     * while a note of it is on the board: Back returns to it. */
    var notesList by mutableStateOf<NotesList?>(null)
        private set

    /** The page of [notesList], from 0. */
    var notesPage by mutableIntStateOf(0)

    /** More's Notes: the menu. */
    fun openNotes() {
        notesList = null
        notesOpen = true
    }

    fun openNotesList(list: NotesList) {
        notesList = list
        notesPage = 0
    }

    /** Back on the Notes page: from a list to the menu, then to More. */
    fun notesBack() {
        if (notesList != null) notesList = null else notesOpen = false
    }

    /** The board was opened from the Notes page: Back returns there. */
    private var fromNotes = false

    /**
     * Opens the position of note [key] at its Notes tab: on an analysis board
     * that has it already, or else in place of the Analysis board's content.
     * The position of an ongoing game opens that game instead: a tap must not
     * put it on a board with an engine.
     */
    fun openNote(key: String) {
        val position = notePosition(key) ?: return
        val me = lichessOwner()
        // Without the en passant square, which Lichess's list may write
        // differently.
        fun placement(key: String) = key.substringBeforeLast('_')
        val playing = correspondence?.games?.firstOrNull { game ->
            Position.fromFen(game.fen)?.let { placement(noteKey(it)) == placement(key) } == true
        }
        val known = trees.list.firstNotNullOfOrNull { tree ->
            if (trees.kind(tree) == Trees.Kind.ANALYSIS) nodeAt(tree.root, key)?.let { tree to it } else null
        }
        // The tree is moved directly, not by last() or goTo(): a board opens
        // in silence.
        when {
            me != null && playing != null -> {
                openLive(playing, me)
                cancelMove()
                tree.last()
                changed()
            }
            known != null -> {
                selectTree(trees.list.indexOf(known.first))
                tree.goTo(known.second)
                changed()
            }
            else -> open(
                GameTree(position.fen).also { if (position.fen != START_FEN) it.origin = GameTree.Origin.FEN },
            )
        }
        wantedTab = PortraitTab.Notes
        fromNotes = true
        notesOpen = false
    }

    /** The first node with note [key]'s position from [root], main line
     * first, or null. */
    private fun nodeAt(root: Node, key: String): Node? {
        val waiting = ArrayDeque(listOf(root))
        while (waiting.isNotEmpty()) {
            val node = waiting.removeLast()
            if (noteKey(node.position) == key) return node
            waiting.addAll(node.children.asReversed())
        }
        return null
    }

    /** Opening names by position; set by the app at startup. */
    var openings: OpeningBook? = null

    /** What the Explorer shows, kept up to date by [ExplorerReader] whether
     * its tab is open or not; null only just after the app's start. */
    internal var explorer by mutableStateOf<ExplorerView?>(null)

    /** Whether [openings] has been used once: its first use is slow. */
    internal var openingsRead = false

    /** The opening of the position at [at], the board's by default: its own
     * name, or else the nearest named position before it in the tree. */
    fun openingName(at: Node = tree.current): Pair<String, String>? {
        val book = openings ?: return null
        var node: Node? = at
        while (node != null) {
            book.name(node.position.zobrist)?.let { return it }
            node = node.parent
        }
        return null
    }

    /** Bumped when accounts or their games change (after a sync, or in
     * Settings), so views that list them reload. */
    var gamesRevision by mutableIntStateOf(0)

    fun gamesChanged() { gamesRevision++ }

    /** Bumped when a review is saved, so the Finished list reads its page
     * again and the game shows its accuracies. Apart from [gamesRevision]:
     * no game was added, so the page need not follow its first game. */
    var reviewsRevision by mutableIntStateOf(0)
        private set

    // --- Engine ---

    private var engine: Analyzer? = null

    /** Why there are no engine lines (starting, or it failed), or null. */
    var engineStatus by mutableStateOf<String?>(STARTING_ENGINE)
        private set

    /** How many lines the engine panel shows (the engine's MultiPV). */
    var engineLines by mutableStateOf(3)

    /** The latest search's result per FEN; written from the engine's thread. */
    private val results = mutableStateMapOf<String, EngineResult>()

    /** The engine's lines for [fen]; none where the engine is not allowed,
     * even ones known from an analysis of the same position. */
    fun resultFor(fen: String): EngineResult? = if (!engineAllowed || reviewOwnsEngine) null else results[fen]

    /** The one Stockfish belongs to a watched game between bots, running
     * and in sight, before any review (developer, 2026-12-24): also while
     * the user has paused it, being told to stop. */
    private val watchedOwnsEngine: Boolean get() = tree.isWatching && tree.engineAllowed && inSight && !boardHidden

    /** A question to the AI waits for the engine's depth on the board's
     * position. */
    private var questionWaits by mutableStateOf(false)

    /** The waiting question borrows the one Stockfish from the reviews, and
     * has a paused one search (developer, 2026-12-25); not while the app or
     * the board is out of sight. */
    private val questionOwnsEngine: Boolean get() = questionWaits && tree.analysisAllowed && !inBackground && !boardHidden

    /** A question starts ([waits]) or ends its wait for the depth: the engine
     * works on the board's position meanwhile, then goes back to its pause or
     * to the reviews. */
    fun waitForDepth(waits: Boolean) {
        if (waits == questionWaits) return
        questionWaits = waits
        analyzeCurrent()
    }

    /** Games wait for a review, which owns the one Stockfish then
     * (developer, 2026-12-23): the board asks nothing of it. */
    private val reviewOwnsEngine: Boolean get() = reviewsWaiting.isNotEmpty() && !watchedOwnsEngine && !questionOwnsEngine

    /** [watchedOwnsEngine] or [questionOwnsEngine], as last told to the
     * review queue, which runs on other threads. */
    @kotlin.concurrent.Volatile private var reviewHeld = false

    /** Stops the review under way, or lets the queue go on: from where it
     * was, each finished search being in the store. */
    private fun holdReviews() {
        val hold = watchedOwnsEngine || questionOwnsEngine
        if (hold == reviewHeld) return
        reviewHeld = hold
        if (hold) reviewEngine?.cancel() else queueWake.trySend(Unit)
    }

    /** Why the board's engine is off while games wait for a review, with
     * just their count (developer), or null. */
    fun reviewBusy(): String? {
        revision
        val n = reviewsWaiting.size
        if (!reviewOwnsEngine) return null
        return "The engine is reviewing games: $n waiting."
    }

    /** Replaces the engine (closing the old one); null removes it, with
     * [status] saying why. Known results are dropped: they were computed
     * with the old options (e.g. fewer lines). */
    fun attachEngine(newEngine: Analyzer?, status: String? = null) {
        engine?.close()
        engine = newEngine
        engineGivenUp = false
        results.clear()
        engineStatus = if (newEngine == null) status ?: NO_ENGINE else null
        analyzeCurrent()
        // The review queue may have been waiting for an engine.
        queueWake.trySend(Unit)
        // Dead before it got here: its end was told too early.
        if (newEngine != null && !newEngine.alive) engineDied(newEngine)
    }

    /** Starts the engine again with the current options; set by the app. */
    var restartEngine: (() -> Unit)? = null

    /** How many times the engine died, did not start, or gave no result,
     * since a review's last completed search. */
    @kotlin.concurrent.Volatile private var interruptions = 0

    /** Too many interruptions: no engine until the app is opened again or an
     * engine option changes. */
    private var engineGivenUp = false

    /** A search of a review: [game]'s, of [fen] to [depth], among [moves]
     * only when given. */
    private data class ReviewSearch(val game: Pair<Site, String>, val fen: String, val depth: Int, val moves: List<String>?)

    /** The search under way, kept when an interruption ends it. */
    @kotlin.concurrent.Volatile private var searching: ReviewSearch? = null

    /** The search interrupted last, and how many times, until completed. */
    @kotlin.concurrent.Volatile private var stuckSearch: ReviewSearch? = null
    @kotlin.concurrent.Volatile private var stuckTimes = 0

    /** A game was set aside and no search completed since: a second one
     * would mean that the engine is at fault, not the games. */
    @kotlin.concurrent.Volatile private var engineSuspect = false

    /** The engine is being started again after an interruption, not with new
     * options. */
    private var recovering = false

    /** The games whose review one position interrupts every time: still
     * queued, but skipped, so that the others go on, until the app is opened
     * again. In memory only: a new start of the app tries them again. */
    private var setAside by mutableStateOf<Set<Pair<Site, String>>>(emptySet())

    /** Writes down why a game was set aside, for us to reproduce it; set by
     * the app. */
    var onReviewProblem: (String) -> Unit = {}

    /** [dead] ended by itself (Android may kill it). Nothing if it was
     * already replaced. Call on the UI thread. */
    fun engineDied(dead: Analyzer) = engineInterrupted(dead, "Stockfish stopped.")

    /** The engine did not start, [message] saying why. Call on the UI
     * thread. */
    fun engineNotStarted(message: String) {
        // Another one started meanwhile.
        if (engine != null) return
        interrupted("Engine failed to start: $message", message, emptyList())
    }

    /** [failed] died, gave no result or went silent ([reason]). */
    private fun engineInterrupted(failed: Analyzer, reason: String) {
        if (engine !== failed) return
        interrupted("Stockfish keeps stopping.", reason, failed.lastLines)
    }

    /**
     * An engine is started again, and the board's analysis and the review
     * queue go on with it: a review is interrupted, it never fails
     * (developer, 2026-12-25). The third time in a row on the same search,
     * its game is set aside. After [MAX_ENGINE_DEATHS] otherwise, with no
     * review search completed in between, no more starts, [status] saying
     * why: whatever stops the engine would go on.
     */
    private fun interrupted(status: String, reason: String, lines: List<String>) {
        interruptions++
        searching?.let {
            stuckTimes = if (it == stuckSearch) stuckTimes + 1 else 1
            stuckSearch = it
        }
        searching = null
        val stuck = stuckSearch?.takeIf { stuckTimes >= MAX_ENGINE_DEATHS }
        val restart = restartEngine
        if (restart == null || (stuck != null && engineSuspect) || (stuck == null && interruptions >= MAX_ENGINE_DEATHS)) {
            forgetInterruptions()
            setAside = emptySet()
            attachEngine(null, status)
            engineGivenUp = true
            return
        }
        if (stuck != null) {
            forgetInterruptions()
            engineSuspect = true
            setAside = setAside + stuck.game
            onReviewProblem(
                buildString {
                    appendLine("Game: ${stuck.game.first.key} ${stuck.game.second}")
                    appendLine("Position: ${stuck.fen}")
                    appendLine("Depth: ${stuck.depth}")
                    stuck.moves?.let { appendLine("Only among: ${it.joinToString(" ")}") }
                    appendLine("Reason: $reason")
                    appendLine("Stockfish's last lines:")
                    lines.forEach { appendLine(it) }
                },
            )
        }
        recovering = true
        try {
            engineRestarting()
            restart()
        } finally {
            recovering = false
        }
    }

    /** The counts start again; the games set aside stay so. */
    private fun forgetInterruptions() {
        interruptions = 0
        stuckSearch = null
        stuckTimes = 0
        engineSuspect = false
    }

    /** A review's search was completed: the engine works. */
    private fun searchCompleted(search: ReviewSearch) {
        interruptions = 0
        engineSuspect = false
        if (search == stuckSearch) {
            stuckSearch = null
            stuckTimes = 0
        }
    }

    /** Shown while the engine restarts, with new options or after an
     * interruption. */
    fun engineRestarting() {
        if (!recovering) {
            forgetInterruptions()
            setAside = emptySet()
        }
        engine?.close()
        engine = null
        results.clear()
        engineStatus = STARTING_ENGINE
    }

    fun closeEngine() {
        // A review under way stops; it resumes at the next start, its
        // searched positions coming from the store.
        reviewEngine?.cancel()
        engine?.close()
        engine = null
    }

    /** The engine's callback. The running search replaces an earlier one's
     * result even while less deep: returning to a position starts its search
     * again, and the depth shown is the one the engine is really at. */
    fun onEngineLines(fen: String, lines: List<InfoLine>) {
        val depth = lines.firstOrNull { it.multipv == 1 }?.depth ?: return
        results[fen] = EngineResult(depth, lines)
    }

    // --- Ask AI ---

    /** What is typed in the tab, until it is sent. */
    var question by mutableStateOf("")

    /** The AI app chosen last, by the system's name for it; set by the app
     * at startup, from the settings. */
    var aiApp by mutableStateOf<String?>(null)

    /** Saves the app just chosen; set by the app at startup. */
    var onAiAppChosen: (id: String) -> Unit = {}

    /** True while a question is being typed: the keys are the field's. */
    var typing by mutableStateOf(false)

    fun chooseAiApp(id: String) {
        aiApp = id
        onAiAppChosen(id)
    }

    /** Why the question cannot be sent now, for the user; null when it can.
     * The engine is not waited for when the game is over. */
    fun askRefusal(): String? {
        if (!analysisAllowed) return "Not during a live game."
        val position = tree.current.position
        val depth = results[position.fen]?.depth ?: 0
        return when {
            position.legalMoves.isEmpty() || depth >= Prompt.MIN_DEPTH -> null
            engine == null -> engineStatus ?: NO_ENGINE
            else -> "Wait for the engine to reach depth ${Prompt.MIN_DEPTH}."
        }
    }

    /** Ask is refused only until the engine reaches the depth: the question
     * can wait and go by itself. Also while the engine is paused or reviews
     * games: see [waitForDepth]. */
    fun askWaitsForDepth(): Boolean =
        analysisAllowed && engine != null && askRefusal() != null &&
            tree.current.position.legalMoves.isNotEmpty()

    /** The question about the board's position, with the facts; null when it
     * cannot be sent. */
    fun questionHere(): String? {
        if (askRefusal() != null) return null
        val node = tree.current
        return Prompt.about(question, node, engine?.name ?: "Stockfish", results[node.position.fen])
    }

    /** How many times the app came to the screen. */
    var timesShown by mutableIntStateOf(0)
        private set

    /** The engine is paused by the user (the depth square): it searches
     * nothing until resumed, but for a waiting question. Not kept across restarts. Known results stay. */
    var enginePaused by mutableStateOf(false)
        private set

    fun toggleEnginePause() {
        if (!tree.engineAllowed) return
        enginePaused = !enginePaused
        analyzeCurrent()
    }

    /** No engine for the board, whatever the reason: not allowed on it,
     * missing, starting, given up, or reviewing games. Apart from
     * [enginePaused], which is remembered meanwhile. */
    val engineOff: Boolean get() = !engineAllowed || engineStatus != null || reviewOwnsEngine

    /** Whether the evaluation bar is shown: only while the engine works for
     * the board. Off, paused or reviewing games, the bar would keep another
     * position's value (developer, 2026-12-25). Always at checkmate and
     * stalemate, whose value needs no engine. */
    val evalBarShown: Boolean
        get() = engineAllowed &&
            (gameOver(tree.current.position) != null || (!enginePaused && !engineOff))

    /** True while the app is out of sight (Android: in the background): no
     * search, for the battery. Apart from [enginePaused], the user's own
     * pause, which outlasts it. */
    private var inBackground by mutableStateOf(false)

    /** The desktop's window is minimized; set by the app. The board's search
     * goes on then, but reviews come before a watched game's. */
    var minimized: Boolean
        get() = windowMinimized
        set(value) {
            windowMinimized = value
            analyzeCurrent()
        }
    private var windowMinimized by mutableStateOf(false)

    /** Whether the user can see the app: what is read only to be seen (the
     * bots' games) stops otherwise. */
    val inSight: Boolean get() = !inBackground && !minimized

    /** The app left the screen ([hidden]) or came back: stops or resumes
     * the search on the board's position. */
    fun appHidden(hidden: Boolean) {
        inBackground = hidden
        // Android may kill a hidden app: the note being written is kept.
        if (hidden) notes?.leave()
        // Frozen, the search continues from where it was on return: UCI's
        // `stop` would make it start again from depth 1. Not while reviews
        // wait: the queue goes on in the background, as long as Android lets
        // it (developer); it freezes the engine when it empties.
        if (hidden && reviewsWaiting.isEmpty() && engine?.freeze() == true) return
        if (!hidden) {
            timesShown++
            if (setAside.isNotEmpty()) {
                setAside = emptySet()
                queueWake.trySend(Unit)
            }
            engine?.thaw()
            if (engineGivenUp) {
                engineGivenUp = false
                restartEngine?.invoke()
            }
        }
        analyzeCurrent()
    }

    /**
     * The phone shows no board: a list, More or one of its pages is in front.
     * Stockfish is stopped then, not frozen: it uses the battery for nothing,
     * and back on the board it starts again on the board's position
     * (developer, 2026-12-22). The desktop always shows its board.
     */
    private val boardHidden: Boolean get() = oneBoard && (!boardShown || settingsOpen || aboutOpen || seeksOpen || tvOpen || notesOpen)

    private fun analyzeCurrent() {
        holdReviews()
        val engine = engine ?: return
        val position = tree.current.position
        val arriving = watchedArriving && tree.isWatching
        if (!tree.engineAllowed || (enginePaused && !questionOwnsEngine) || inBackground || boardHidden || reviewOwnsEngine || arriving || position.legalMoves.isEmpty()) {
            engine.stop()
        } else if (tree.watched != null) {
            // Left on for a whole game: it stops somewhere, for the battery.
            engine.analyze(position.fen, WATCHED_DEPTH)
        } else {
            engine.analyze(position.fen)
        }
    }

    // --- Game review ---

    /** A board's review: one class code per main-line ply, the version of
     * the rules it was made with, and every ply's loss, for the accuracy
     * (null in a review made before they were kept). */
    class BoardReview(val classes: String, private val rules: Int, val losses: String?) {
        /** Made with older rules than today's: it can be made again. */
        val outdated: Boolean get() = rules < ReviewRules.VERSION
    }

    /** The reviews of the open boards, loaded from the database or just
     * made by the queue. */
    private val boardReviews = mutableStateMapOf<GameTree, BoardReview>()

    /** The games waiting for a review, oldest request first, as the
     * database holds them (developer, 2026-12-23: reviews run in the
     * background, a game queued only by its light bulb). */
    var reviewQueue by mutableStateOf<List<Pair<Site, String>>>(emptyList())
        private set

    /** The queue without the games set aside: while it is not empty, the
     * review owns the engine. */
    val reviewsWaiting: List<Pair<Site, String>> get() = reviewQueue.filter { it !in setAside }

    /** The game under review, its players ("Alice - Bob"), and how far: its
     * pass and position. */
    data class ReviewRun(val game: Pair<Site, String>, val players: String, val progress: ReviewProgress? = null)

    var reviewRun by mutableStateOf<ReviewRun?>(null)
        private set

    /** Wakes the queue's loop: a game queued, an engine attached. */
    private val queueWake = Channel<Unit>(Channel.CONFLATED)

    @kotlin.concurrent.Volatile private var reviewEngine: ReviewEngine? = null

    /** The game being cancelled, so its interrupted review is not kept. */
    @kotlin.concurrent.Volatile private var cancelledGame: Pair<Site, String>? = null

    /** Whether games wait for a review and an engine can review them, now or
     * as soon as it has started: Android then keeps the app running. */
    val reviewsPending: Boolean
        get() = reviewsWaiting.isNotEmpty() &&
            (engineStatus == STARTING_ENGINE || (engineStatus == null && engine?.reviewEngine() != null))

    /** Opens a stored game on its Review tab: a tap on Android's
     * notification of the reviews under way. */
    suspend fun openReview(site: Site, siteId: String) {
        val record = games?.game(site, siteId)
        if (record == null) {
            notice = "This game is no longer stored."
            return
        }
        openPlayed(record)
        wantedTab = PortraitTab.Review
        loadReview()
    }

    /** The current board's review, or null. */
    fun boardReview(): BoardReview? = boardReviews[tree]

    /** The current board's game as the queue knows it: a stored, finished
     * game (no live boards, no anonymous ones, developer 2026-12-23). */
    fun reviewKey(): Pair<Site, String>? {
        val t = tree
        // A calculation keeps its game's reference: that game is not finished.
        if (t.live != null || t.isCalculation) return null
        val ref = t.ref ?: return null
        val site = Site.entries.firstOrNull { it.key == ref.site } ?: return null
        return site to ref.id
    }

    /** What the Review tab shows for the current board. A game queued or
     * under review may have an older review, kept until the new one. */
    enum class ReviewState { Live, Anonymous, TooShort, NoEngine, NotReviewed, Queued, Reviewing, Done }

    fun reviewState(): ReviewState {
        val t = tree
        if (t.live != null) return ReviewState.Live
        val key = reviewKey() ?: return ReviewState.Anonymous
        if (t.end.ply < ReviewRules.MIN_PLIES) return ReviewState.TooShort
        if (reviewRun?.game == key) return ReviewState.Reviewing
        if (key in reviewQueue) return ReviewState.Queued
        if (boardReviews[t] != null) return ReviewState.Done
        if (!canReview()) return ReviewState.NoEngine
        return ReviewState.NotReviewed
    }

    /** Whether this device can review: an engine that can lend itself (one
     * not started yet counts, it comes soon). */
    fun canReview(): Boolean = engineStatus != NO_ENGINE && (engine == null || engine?.reviewEngine() != null)

    /** The Review and Review again buttons: queues the current board's
     * game. */
    suspend fun queueReview() {
        val key = reviewKey() ?: return
        queueReview(key.first, key.second)
    }

    /** Queues a stored game by its site and ID: the Finished list's bulb,
     * without opening the game. */
    suspend fun queueReview(site: Site, siteId: String) {
        val games = games ?: return
        if (!canReview()) return
        if (games.enqueue(site, siteId)) {
            reviewQueue = games.queue()
            analyzeCurrent()
            queueWake.trySend(Unit)
        }
    }

    /** Cancel: the current board's game leaves the queue; its review stops
     * if under way (the positions searched stay in the store). */
    suspend fun cancelReview() {
        val key = reviewKey() ?: return
        val games = games ?: return
        if (reviewRun?.game == key) {
            cancelledGame = key
            reviewEngine?.cancel()
        }
        games.dequeue(key.first, key.second)
        reviewQueue = games.queue()
        // Queued again, it is tried again.
        setAside = setAside - key
        analyzeCurrent()
    }

    /** [node]'s class in the current board's review, or null: not
     * reviewed, off the main line, or forced. */
    fun classOf(node: Node): MoveClass? {
        val review = boardReviews[tree] ?: return null
        if (node.ply == 0 || !node.isMainLine) return null
        return review.classes.getOrNull(node.ply - 1)?.let(MoveClass::of)
    }

    /**
     * The review queue's loop, for the app's whole life: started once by the
     * app, outside any screen, so that it goes on when Android closes the
     * screen. Reviews the first queued game whenever an engine that can
     * review is attached, saves it, and goes on to the next. A review
     * stopped by an engine restart or the app's end resumes later, its
     * searched positions answered by the store. A game leaves the queue only
     * reviewed, cancelled, or not to be reviewed at all (no longer stored,
     * too short), never because of the engine (developer, 2026-12-25).
     */
    suspend fun runReviewQueue() {
        val games = games ?: return
        reviewQueue = games.queue()
        analyzeCurrent()
        while (true) {
            val next = reviewsWaiting.firstOrNull()
            // Not a dead one, which would be asked again and again: its
            // successor wakes the loop.
            val analyzer = engine?.takeIf { it.alive }
            val reviewer = analyzer?.reviewEngine()
            if (next == null || analyzer == null || reviewer == null || reviewHeld) {
                // Empty while the app is away: frozen again, for the battery.
                if (next == null && inBackground) engine?.freeze()
                queueWake.receive()
                reviewQueue = games.queue()
                continue
            }
            reviewGame(games, next, analyzer, reviewer)
            reviewQueue = games.queue()
            analyzeCurrent()
        }
    }

    /** Reviews [game] on [reviewer], lent by [analyzer]. */
    private suspend fun reviewGame(games: GamesService, game: Pair<Site, String>, analyzer: Analyzer, reviewer: ReviewEngine) {
        val record = games.game(game.first, game.second)
        if (record == null || record.moves.size < ReviewRules.MIN_PLIES) {
            // No longer stored (its account deleted), or queued before games
            // this short were refused: it leaves the queue.
            games.dequeue(game.first, game.second)
            return
        }
        val t = GameTree.fromUci(record.initialFen, record.moves)
        if (t == null) {
            games.dequeue(game.first, game.second)
            return
        }
        val start = t.root.position
        val moves = t.root.mainContinuation().drop(1).mapNotNull { it.move?.uci }
        cancelledGame = null
        reviewRun = ReviewRun(game, "${record.white} - ${record.black}")
        // Only a search really made shows that the engine works, not one
        // answered by the store.
        val working = object : ReviewEngine by reviewer {
            override fun search(fen: String, depth: Int, searchmoves: List<String>?): InfoLine? {
                val search = ReviewSearch(game, fen, depth, searchmoves)
                searching = search
                val line = reviewer.search(fen, depth, searchmoves)
                if (line != null) searchCompleted(search)
                // Without a line, cancelled if the engine is still alive;
                // otherwise interrupted, which [interrupted] will count.
                if (line != null || analyzer.alive) searching = null
                return line
            }
        }
        val engine = games.evals?.let { CachedEngine(working, it) } ?: working
        try {
            val drawn = record.termination in DRAWN_BY_RULE
            val result = coroutineScope {
                val work = async(Dispatchers.Default) {
                    reviewEngine = engine
                    // Held just before there was an engine to cancel.
                    if (reviewHeld) engine.cancel()
                    try {
                        review(start, moves, engine, drawn) { p -> reviewRun = reviewRun?.copy(progress = p) }
                    } finally {
                        reviewEngine = null
                    }
                }
                try {
                    work.await()
                } catch (e: CancellationException) {
                    // The blocking search does not see coroutines: tell it.
                    engine.cancel()
                    throw e
                }
            }
            if (result != null && cancelledGame != game) {
                val now = kotlin.time.Clock.System.now().toEpochMilliseconds()
                val review = StoredReview(now, result.classes, losses = result.losses)
                games.saveReview(game.first, game.second, review)
                games.dequeue(game.first, game.second)
                reviewsRevision++
                // Shown at once on its board, if open.
                for (open in trees.list) {
                    val ref = open.ref ?: continue
                    if (open.live == null && ref.site == game.first.key && ref.id == game.second) boardReviews[open] = BoardReview(review.classes, review.rules, review.losses)
                }
            }
        } catch (e: EngineException) {
            // The game stays queued: it resumes on a fresh engine.
            engineInterrupted(analyzer, e.message ?: "No result.")
        } finally {
            reviewRun = null
        }
    }

    /** Reads the current board's saved review, if it is a stored game not
     * read yet. Called when the board changes. */
    suspend fun loadReview() {
        boardReviews.keys.retainAll(trees.list.toSet())
        val t = tree
        if (t in boardReviews) return
        val key = reviewKey() ?: return
        val stored = games?.review(key.first, key.second) ?: return
        if (t !in boardReviews) boardReviews[t] = BoardReview(stored.classes, stored.rules, stored.losses)
    }

    /** Whether a piece may be moved on the board. Always in an analysis and
     * in a calculation; in a live game only your own pieces, on your turn, at
     * the game's last position (lines are tried in a calculation); in a
     * watched game none, whoever plays, nor once it is over (developer,
     * 2026-12-24). */
    fun canMoveHere(): Boolean {
        revision
        val live = tree.live ?: return calculating || tree.analysisAllowed
        if (pendingMove != null || asking != null || !canPlay()) return false
        val position = tree.current.position
        return tree.current === tree.end && position.sideToMove == live.myColor && position.legalMoves.isNotEmpty()
    }

    /** Each live game's connection to Lichess, by game ID; set by the app
     * from the game stream. A game never watched is [LiveSync.Connecting]. */
    private val syncs = mutableStateMapOf<String, LiveSync>()

    /** The board's live game's connection, or null when not live. */
    fun liveSync(): LiveSync? {
        revision
        val live = tree.live ?: return null
        return syncs[live.gameId] ?: LiveSync.Connecting
    }

    /** Game [gameId]'s connection changed. Nothing shows it (a line above
     * the moves made them jump at every reconnection, developer,
     * 2026-12-23): a move waiting for confirmation stays on the board, and
     * Confirm while not [connected] says so in the sending dialog. Only a
     * game that changed on Lichess meanwhile takes it back (see [applyLive]). */
    fun syncChanged(gameId: String, sync: LiveSync) {
        syncs[gameId] = sync
        changed()
    }

    /** Whether the board's live game's stream is [LiveSync.Live] (heard
     * from lately): nothing is sent otherwise. */
    fun connected(): Boolean {
        revision
        val live = tree.live ?: return false
        return syncs[live.gameId] == LiveSync.Live
    }

    /**
     * Whether the board's live game may be played now (a move, Confirm,
     * draws, Resign): the board holds exactly the stream's latest moves.
     * Lichess's move names no ply, so this, with [connected] at the send,
     * is what guarantees that a move is played from the position the user
     * sees, or refused. Not while the game is over. The connection is not
     * asked here: the buttons stay, and a send while not connected fails
     * at once in the sending dialog.
     */
    fun canPlay(): Boolean {
        revision
        val live = tree.live ?: return false
        if (live.gameId in endedLive) return false
        val state = liveStates[live.gameId] ?: return false
        if (state.isOver) return false
        // A confirmed move not yet echoed by the stream: real ply ahead of
        // it; nothing more may be sent until it is.
        // One action at a time: nothing while another is on its way, or
        // while its failure is still shown.
        if (outgoing != null) return false
        return realPly[live.gameId] == state.moves.size
    }

    /** Whose turn it is in the board's live game, for Lichess: still yours
     * while your move waits for Play, or is on its way. Null without one. */
    fun liveTurn(): Color? {
        revision
        val live = tree.live ?: return null
        return if (pendingMove != null || sendingMove() != null) live.myColor else tree.end.position.sideToMove
    }

    /** Sends a move made in a live game to Lichess; set by the app. */
    var onLiveMove: ((LiveGame, Move) -> Unit)? = null

    /** Resigns a live game (by Lichess ID); set by the app. */
    var onResign: ((String) -> Unit)? = null

    /** Offers or accepts a draw (true), or declines one (false); set by the app. */
    var onDraw: ((String, Boolean) -> Unit)? = null

    // --- Draws and resigning: the same path as a move ---

    /** A play action other than a move. */
    enum class PlayAction(val asking: String, val sending: String, val takenBack: String) {
        OFFER_DRAW("Offer a draw?", "Offering a draw…", "Your draw offer was taken back"),
        RESIGN("Resign?", "Resigning…", "Your resignation was taken back"),
        ACCEPT_DRAW("", "Accepting the draw…", "Your acceptance was taken back"),
        DECLINE_DRAW("", "Declining the draw…", "Your decline was taken back"),
    }

    /** An action in game [gameId]. */
    data class GameAction(val gameId: String, val action: PlayAction)

    /** Offer draw or Resign, waiting for Confirm (as a move does); Accept and
     * Decline need none. Null when none waits. */
    var asking by mutableStateOf<GameAction?>(null)
        private set

    // --- Sending: every move and action on its way to Lichess ---

    /**
     * A move ([node]) or an action ([action]) sent in game [gameId]. Until
     * acknowledged, its buttons stay where they were, the pressed one
     * reading [label] (a dialog while waiting only blinked, Lichess answers
     * so fast; developer, 2026-12-23). [failure] is set when it timed out,
     * found no connection or was refused: a dialog then says so and waits
     * for Close. [serial] tells a late reply to an old send from the
     * current one.
     */
    data class Outgoing(
        val gameId: String,
        val serial: Int,
        val label: String,
        val node: Node? = null,
        val action: PlayAction? = null,
        val failure: String? = null,
    )

    /** The move or action on its way, or failed and not yet closed; null when none. */
    var outgoing by mutableStateOf<Outgoing?>(null)
        private set

    /** The latest send's serial: the app reads it when its callback is
     * called, to hand it back with the reply. */
    var sendSerial = 0
        private set

    private fun startSending(gameId: String, label: String, node: Node? = null, action: PlayAction? = null) {
        outgoing = Outgoing(gameId, ++sendSerial, label, node, action)
    }

    /** The board's live game's move or action on its way and not failed:
     * its button reads "Sending…" (or "Resigning…"…) meanwhile. */
    fun waiting(): Outgoing? {
        revision
        val id = tree.live?.gameId ?: return null
        return outgoing?.takeIf { it.failure == null && it.gameId == id }
    }

    /** The board's live game's move sent and not yet acknowledged, failed
     * or not (until Close): Take back and Play stay for it. */
    fun sendingMove(): Node? {
        revision
        val id = tree.live?.gameId ?: return null
        return outgoing?.takeIf { it.gameId == id }?.node
    }

    /** Offer draw and Resign keep ☰'s card open while on their way; it
     * closes when they are done or failed (the failure in a dialog). */
    private fun closeCardFor(o: Outgoing) {
        if (o.action == PlayAction.OFFER_DRAW || o.action == PlayAction.RESIGN) playCardOpen = false
    }

    private fun failSending(serial: Int, failure: String) {
        val o = outgoing?.takeIf { it.serial == serial && it.failure == null } ?: return
        outgoing = o.copy(failure = failure)
        closeCardFor(o)
        changed()
    }

    /** Lichess took send [serial]: the buttons give the space back. A
     * reply to an older send (timed out already) changes nothing. A move
     * taken is heard again, after it was put on the board: it says that it is
     * sent (developer, 2026-12-26). */
    fun sendDone(serial: Int) {
        val o = outgoing?.takeIf { it.serial == serial && it.failure == null }
        if (o != null) {
            outgoing = null
            closeCardFor(o)
            if (o.node != null) sound()
        }
        changed()
    }

    /** Send [serial] found no connection. */
    fun sendOffline(serial: Int) = failSending(serial, NO_CONNECTION)

    /** Lichess refused send [serial], saying [message]. */
    fun sendRefused(serial: Int, message: String) = failSending(serial, "Lichess refused: $message")

    /** The app's reply to send [serial], whichever it was. */
    fun sendResult(serial: Int, sent: Sent) = when (sent) {
        Sent.Done -> sendDone(serial)
        Sent.Offline -> sendOffline(serial)
        is Sent.Refused -> sendRefused(serial, sent.message)
    }

    /** Send [serial] got no answer within [SEND_TIMEOUT_MS]. */
    fun sendTimedOut(serial: Int) = failSending(serial, "Lichess did not answer.")

    /** Close on a failed send: a move leaves the board (if the stream has
     * not brought it meanwhile); an action is not asked again. */
    fun closeSending() {
        val o = outgoing ?: return
        outgoing = null
        val node = o.node
        val index = trees.liveIndex(o.gameId)
        if (node != null && index >= 0 && node.parent?.children?.contains(node) == true) {
            val streamed = liveStates[o.gameId]?.moves?.size ?: 0
            if (node.ply > streamed) {
                trees.list[index].delete(node)
                realPly[o.gameId] = node.ply - 1
            }
        }
        changed()
    }

    /** Game [gameId]'s new [state] against what is on its way: the stream
     * showing it done ends the dialog, failed or not (a late arrival is
     * simply taken, developer). True when it was a move, and Lichess has it:
     * not when the game ended, or went on, without it. */
    private fun checkOutgoing(gameId: String, state: GameState): Boolean {
        val o = outgoing?.takeIf { it.gameId == gameId } ?: return false
        val live = trees.list.getOrNull(trees.liveIndex(gameId))?.live ?: return false
        val mine = live.myColor == Color.WHITE
        val done = state.isOver || when (o.action) {
            null -> o.node != null && state.moves.size >= o.node.ply
            PlayAction.OFFER_DRAW -> if (mine) state.whiteOffersDraw else state.blackOffersDraw
            PlayAction.DECLINE_DRAW -> !(if (mine) state.blackOffersDraw else state.whiteOffersDraw)
            PlayAction.RESIGN, PlayAction.ACCEPT_DRAW -> false
        }
        if (done) {
            outgoing = null
            closeCardFor(o)
        }
        return o.node != null && state.moves.getOrNull(o.node.ply - 1) == o.node.move?.uci
    }

    /** Offer draw or Resign pressed: waits for Confirm. */
    fun ask(action: PlayAction) {
        val live = tree.live ?: return
        if (!canPlay() || pendingMove != null) return
        asking = GameAction(live.gameId, action)
        changed()
    }

    fun cancelAction() {
        asking = null
        changed()
    }

    /** Sends the action waiting for Confirm. */
    fun confirmAction() {
        val a = asking ?: return
        asking = null
        if (!canPlay() || tree.live?.gameId != a.gameId) {
            notice = "Not sent: the game is not in step with Lichess. Try again."
            return changed()
        }
        send(a)
    }

    /** Accept or Decline the opponent's draw offer: sent at once. */
    fun answerDraw(accept: Boolean) {
        val live = tree.live ?: return
        if (!canPlay() || !opponentOffersDraw()) return
        send(GameAction(live.gameId, if (accept) PlayAction.ACCEPT_DRAW else PlayAction.DECLINE_DRAW))
    }

    private fun send(a: GameAction) {
        startSending(a.gameId, a.action.sending, action = a.action)
        if (!connected()) return failSending(sendSerial, NO_CONNECTION)
        when (a.action) {
            PlayAction.RESIGN -> onResign?.invoke(a.gameId)
            PlayAction.OFFER_DRAW, PlayAction.ACCEPT_DRAW -> onDraw?.invoke(a.gameId, true)
            PlayAction.DECLINE_DRAW -> onDraw?.invoke(a.gameId, false)
        }
        changed()
    }

    /** Game [gameId]'s new [state] against the action waiting for Confirm:
     * already done (a send that timed out reached Lichess), nothing to say;
     * the game changed otherwise (a move, the end), taken back, said so. */
    private fun checkAsking(gameId: String, state: GameState) {
        val a = asking?.takeIf { it.gameId == gameId } ?: return
        val live = trees.list.getOrNull(trees.liveIndex(gameId))?.live ?: return
        val done = when (a.action) {
            PlayAction.OFFER_DRAW -> if (live.myColor == Color.WHITE) state.whiteOffersDraw else state.blackOffersDraw
            PlayAction.RESIGN -> state.isOver && state.status == "resign" && state.winner != live.myColor
            else -> false
        }
        val changed = state.isOver || state.moves.size != (realPly[gameId] ?: state.moves.size)
        if (done) {
            asking = null
        } else if (changed) {
            asking = null
            notice = "${a.action.takenBack}: the game changed on Lichess."
        }
    }

    /** Whether the opponent in the board's live game offers a draw. */
    fun opponentOffersDraw(): Boolean {
        val live = tree.live ?: return false
        val s = liveState() ?: return false
        return if (live.myColor == Color.WHITE) s.blackOffersDraw else s.whiteOffersDraw
    }

    /** Whether you offer a draw in the board's live game. */
    fun iOfferDraw(): Boolean {
        val live = tree.live ?: return false
        val s = liveState() ?: return false
        return if (live.myColor == Color.WHITE) s.whiteOffersDraw else s.blackOffersDraw
    }

    /**
     * A move made on the board in a live game, shown there but not sent:
     * every move in a live game must be confirmed (the developer's rule).
     * Null when none waits.
     */
    var pendingMove by mutableStateOf<Node?>(null)
        private set

    // A live game's own board is only played on: its tree holds the real
    // moves, plus at most the move waiting for confirmation or on its way.
    // The board is blue. Moves are tried on a copy, the [calculation].

    /** How many moves of each live game's main line are real (played on
     * Lichess); anything after them is a move not yet played there. */
    private val realPly = mutableMapOf<String, Int>()

    /** True on a live game: the board is blue, and moves are real. */
    val inPlayMode: Boolean get() = isLive

    /** Removes anything but the real moves from a live tree. */
    private fun clearTries(tree: GameTree, gameId: String) {
        val real = realPly[gameId] ?: tree.end.ply
        var node = tree.root
        while (true) {
            val next = if (node.ply < real) node.children.firstOrNull() else null
            node.children.filter { it !== next }.forEach { tree.delete(it) }
            node = next ?: break
        }
    }

    /** How many of live [tree]'s main-line moves are real, for saving it;
     * null when not known (all of them, then) or not live. */
    fun realMoves(tree: GameTree): Int? = tree.live?.let { realPly[it.gameId] }

    /** The latest state of each live game from its stream (clocks, draw
     * offers, status), by Lichess game ID. */
    private val liveStates = mutableStateMapOf<String, GameState>()

    /** The board's live game's latest state, or null (not live, or not
     * heard from yet). */
    fun liveState(): GameState? {
        revision
        return tree.live?.let { liveStates[it.gameId] }
    }

    /**
     * An update from game [gameId]'s stream. Its moves are the truth: the
     * live tree is brought up to them, or rebuilt from the game's start
     * when it cannot be (opened from a listed position, or out of step).
     */
    fun applyLive(gameId: String, update: GameUpdate) {
        val index = trees.liveIndex(gameId)
        if (index < 0) return
        val tree = trees.list[index]
        val (initialFen, state) = when (update) {
            is GameUpdate.Full -> update.game.initialFen to update.game.state
            is GameUpdate.State -> null to update.state
        }
        liveStates[gameId] = state
        if (update is GameUpdate.Full) {
            // Names and ratings as Lichess has them now.
            val g = update.game
            tree.headers = tree.headers + buildMap {
                put("White", g.white.name)
                put("Black", g.black.name)
                g.white.rating?.let { put("WhiteElo", it.toString()) }
                g.black.rating?.let { put("BlackElo", it.toString()) }
            }
        }
        // A move waiting for confirmation is not part of the game: taken
        // back before the game's moves are applied.
        // Nothing else can change the game on your turn, so this means it
        // changed elsewhere (a move from another device, the game ended):
        // said so, since the move goes without the user doing anything.
        val pending = pendingMove
        if (pending != null && this.tree === tree && (state.moves.size >= tree.end.ply || state.isOver)) {
            cancelMove()
            // Unless Lichess has this very move: a send that timed out had
            // reached it after all. It comes back as a real move; no message.
            val played = state.moves.getOrNull(pending.ply - 1) == pending.move?.uci
            if (!played) notice = "Your move ${pending.san} was taken back: the game changed on Lichess."
        }
        val taken = checkOutgoing(gameId, state)
        checkAsking(gameId, state)
        val start = if (update is GameUpdate.Full) Position.fromFen(initialFen ?: START_FEN)?.fen else tree.root.position.fen
        val before = realPly[gameId]
        applyMoves(index, gameId, start, state.moves)
        changed(arrived = true)
        // The opponent's move, made now. Never from a Full, told on every
        // connection: its moves were made before, or while it was down. Your
        // own coming back is heard only as the first news that Lichess has
        // it, before the reply to its send ([sendDone]); with the opponent's
        // answer already there, one sound for both.
        val now = this.tree
        val answered = update is GameUpdate.State && before != null && state.moves.size > before &&
            now.live?.gameId == gameId && now.current === now.end && now.end.position.sideToMove == now.live?.myColor
        if (answered || taken) sound()
    }

    /** Brings live tree [index] up to the game's [moves] from [start]:
     * extended, or rebuilt from the start when it cannot be. Tries go. */
    private fun applyMoves(index: Int, gameId: String, start: String?, moves: List<String>) {
        val tree = trees.list[index]
        // No new move (a draw offer, a reconnection): nothing to change.
        val sameGame = start == tree.root.position.fen && realPly[gameId] == moves.size
        if (!sameGame) {
            clearTries(tree, gameId)
            if (start != tree.root.position.fen || !tree.extendMainLine(moves)) {
                val rebuilt = GameTree.fromUci(start, moves, tree.headers, tree.ref, tree.live) ?: return
                rebuilt.flipped = tree.flipped
                rebuilt.last()
                trees.replace(index, rebuilt)
            }
        }
        realPly[gameId] = moves.size
    }

    /** Sends the waiting move to Lichess. */
    fun confirmMove() {
        val node = pendingMove ?: return
        val live = tree.live ?: return cancelMove()
        // The waiting move sits on the board, one past the stream's moves.
        if (!canPlay() || !node.isMainLine || node.ply != realPly[live.gameId]?.plus(1)) {
            cancelMove()
            notice = "Move not sent: the game is not in step with Lichess. Try again."
            return
        }
        pendingMove = null
        startSending(live.gameId, "Sending…", node = node)
        // Not connected: nothing sent; the dialog says so, Close takes it back.
        if (!connected()) return failSending(sendSerial, NO_CONNECTION)
        realPly[live.gameId] = node.ply
        onLiveMove?.invoke(live, node.move!!)
        changed()
    }

    /** Take back pressed, or Back: the piece is heard going back, as with <
     * (developer, 2026-12-29). Not when Aio64 takes the move back by itself. */
    fun takeBack() {
        if (pendingMove == null) return
        cancelMove()
        sound()
    }

    /** Takes the waiting move back from the board; another may be played. */
    fun cancelMove() {
        val node = pendingMove ?: return
        pendingMove = null
        generateSequence(node) { it.parent }.last().let { root ->
            trees.list.firstOrNull { it.root === root }?.delete(node)
        }
        changed()
    }

    private fun changed(arrived: Boolean = false) {
        selected = null
        promotionChoices = emptyList()
        revision++
        leaveNote(arrived)
        analyzeCurrent()
    }

    fun targets(): Set<Int> {
        val from = selected ?: return emptySet()
        return tree.current.position.legalMoves.filter { it.from == from }.map { it.to }.toSet()
    }

    // The gesture in progress (see press and release).
    private var pressedPiece: Int? = null
    private var pressedWasSelected = false

    /**
     * The pointer went down on [square], as on Lichess and Chess.com: with
     * a piece selected and [square] one of its targets, the move is played;
     * on a piece of the side to move, that piece is selected at once, so
     * its targets show before any dragging; elsewhere the selection clears.
     */
    fun press(square: Int) {
        pressedPiece = null
        if (!canMoveHere()) {
            selected = null
            return
        }
        val from = selected
        if (from != null && square in targets()) {
            moveTo(from, square)
            return
        }
        val position = tree.current.position
        val piece = position[square]
        if (piece != null && piece.color == position.sideToMove) {
            pressedWasSelected = from == square
            pressedPiece = square
            selected = square
        } else {
            selected = null
        }
    }

    /**
     * The pointer went up over [square] (null: off the board) after a
     * [press]. After a drag: a legal target plays the move, anywhere else
     * keeps the piece selected. After a click: the piece stays selected
     * for click-click, unless it was already selected (a second click
     * deselects).
     */
    fun release(square: Int?, dragged: Boolean) {
        val from = pressedPiece ?: return
        pressedPiece = null
        if (selected != from) return
        if (dragged) {
            if (square != null && square != from && square in targets()) moveTo(from, square)
        } else if (pressedWasSelected) {
            selected = null
        }
    }

    private fun moveTo(from: Int, to: Int) {
        val moves = tree.current.position.legalMoves.filter { it.from == from && it.to == to }
        if (moves.size > 1) {
            promotionChoices = moves
            return
        }
        moves.singleOrNull()?.let { play(it) }
    }

    fun play(move: Move) {
        if (!canMoveHere()) return
        calculation?.let { makeWay(it, move) }
        val node = tree.play(move)
        // A live game in play mode: shown, but sent only once confirmed.
        if (inPlayMode) pendingMove = node
        changed()
        sound()
    }

    /** A calculation is one line: [move], when it is not the next one there,
     * replaces all that followed, the game's own moves too in this copy. */
    private fun makeWay(line: GameTree, move: Move) {
        val others = line.current.children.filter { it.move != move }
        if (others.isEmpty()) return
        others.forEach { line.delete(it) }
        line.calculatedFrom = minOf(line.calculatedFrom ?: 0, line.current.ply)
    }

    fun cancelPromotion() {
        promotionChoices = emptyList()
        selected = null
    }

    // Stepping through the moves takes back a move waiting for confirmation:
    // what is confirmed is always the move on the board.
    fun goTo(node: Node) = navigate { tree.goTo(node) }
    fun first() = navigate { tree.first() }
    fun back() = navigate { tree.back() }
    fun forward() = navigate { tree.forward() }
    fun last() = navigate { tree.last() }

    /** One sound whenever the board moves, by one step or by many: it is
     * feedback, not a piece knocking (developer, 2026-12-31). */
    private fun navigate(step: () -> Unit) {
        cancelMove()
        val before = tree.current
        step()
        changed()
        if (tree.current !== before) sound()
    }

    fun flip() { tree.flipped = !tree.flipped; changed() }

    /** Another tree: a move waiting for confirmation is taken back, so none
     * is ever sent from a game no longer on the board. */
    fun selectTree(index: Int) {
        cancelMove()
        asking = null
        playCardOpen = false
        showBoard()
        trees.select(index)
        changed()
    }
    /** Closes the current tree. */
    fun closeTree() {
        if (!trees.canClose) return
        calculation = null
        cancelMove()
        asking = null
        trees.close(trees.currentIndex)
        changed()
    }

    fun open(newTree: GameTree) {
        cancelMove()
        asking = null
        if (oneBoard) {
            trees.openAlone(newTree)
            showBoard()
        } else if (trees.open(newTree) == Trees.OpenResult.Full) {
            notice = Trees.FULL_MESSAGE
        } else {
            showBoard()
        }
        changed()
    }

    /**
     * The phone: one board of each kind (`Trees.Kind`), never a set of open
     * boards. Opening a finished game replaces the finished game's board,
     * pasting the Analysis board's; the live game is the third. The desktop
     * keeps its several boards.
     */
    var oneBoard = false
        private set

    /** Turns [oneBoard] on, dropping the boards an older session kept. */
    fun useOneBoard() {
        oneBoard = true
        trees.keepAlone()
        changed()
    }

    /** True when the paste box may open; with the trees full it says so
     * instead, before anything is typed. */
    fun canPaste(): Boolean {
        if (!tree.analysisAllowed) return false
        // The phone: the Analysis board's alone, which it replaces; never
        // a finished game's (its ☰ acts on that game only, developer
        // 2026-12-22).
        if (oneBoard) return onAnalysisBoard
        if (trees.list.size < Trees.MAX) return true
        notice = Trees.FULL_MESSAGE
        return false
    }

    /** Opens [text], a FEN or a PGN, as a new tree: null when opened, else
     * why not (shown in the paste box, which stays open). */
    fun paste(text: String): String? = if (!tree.analysisAllowed) "Not during a live game." else when (val result = Paste.read(text)) {
        is Paste.Result.Refused -> result.message
        is Paste.Result.Ok -> {
            open(result.tree)
            result.notice?.let { notice = it }
            null
        }
    }

    /** "2026.11.24" for epoch milliseconds, UTC. */
    private fun pgnDate(millis: Long): String = isoDate(millis).replace('-', '.')

    /** "18:03:12" for epoch milliseconds, UTC. */
    private fun pgnTime(millis: Long): String {
        val seconds = millis.floorDiv(1000L).mod(86_400L)
        fun two(n: Long) = n.toString().padStart(2, '0')
        return "${two(seconds / 3600)}:${two(seconds / 60 % 60)}:${two(seconds % 60)}"
    }

    /** The game's page on its site (Chess.com's IDs are "live/123" or
     * "daily/123"). */
    private fun gameUrl(site: Site, siteId: String): String = when (site) {
        Site.Lichess -> "https://lichess.org/$siteId"
        Site.ChessCom -> "https://www.chess.com/game/$siteId"
    }

    /** ☰'s "Open on Lichess" or "Open on Chess.com": the site and the
     * address of the board's game there, a finished or a watched one. Null
     * on an analysis, on your own ongoing game, and for a Chess.com game
     * that came without its address (its ID then has no "/"). */
    fun gamePage(): Pair<Site, String>? {
        val (site, id) = tree.watched?.let { Site.Lichess to it.gameId } ?: reviewKey() ?: return null
        if (site == Site.ChessCom && '/' !in id) return null
        return site to gameUrl(site, id)
    }

    /**
     * Opens a played game in a new tree, at [ply] (null: its final
     * position); if the game is already open, its tree becomes current
     * (and moves to [ply] when given). Your account is at the bottom, White
     * when both players are yours (developer, 2026-12-24).
     */
    fun openPlayed(record: GameRecord, ply: Int? = null) {
        val opened = GameTree.fromUci(record.initialFen, record.moves, playedHeaders(record), GameRef(record.site.key, record.siteId))
        val accounts = games?.ownAccounts.orEmpty()
        fun isYours(name: String) = accounts.any { it.site == record.site && it.username.equals(name, ignoreCase = true) }
        opened?.flipped = isYours(record.black) && !isYours(record.white)
        openGame(opened, ply)
    }

    /**
     * Opens a Lichess correspondence game still being played, played by
     * [me], as a live tree, or selects it if already open. Its moves come
     * from the game's stream; until then the tree starts at the position
     * Lichess listed.
     */
    fun openLive(game: OngoingGame, me: String) {
        val index = trees.liveIndex(game.gameId)
        if (index >= 0) {
            selectTree(index)
            return
        }
        val white = if (game.myColor == Color.WHITE) me else game.opponent.name
        val black = if (game.myColor == Color.WHITE) game.opponent.name else me
        val headers = buildMap {
            put("Event", "${if (game.rated) "Rated" else "Casual"} correspondence game")
            put("Site", "https://lichess.org/${game.gameId}")
            put("Date", "????.??.??")
            put("Round", "-")
            put("White", white)
            put("Black", black)
            put("Result", "*")
            game.opponent.rating?.let { put(if (game.myColor == Color.WHITE) "BlackElo" else "WhiteElo", it.toString()) }
        }
        val tree = GameTree(game.fen, headers, GameRef(Site.Lichess.key, game.gameId), LiveGame(game.gameId, game.myColor))
        tree.flipped = game.myColor == Color.BLACK
        // Opens at the listed position (no move known yet).
        realPly[game.gameId] = 0
        open(tree)
    }

    // --- A watched account's game ---

    /** What the stream of the watched game last opened has told so far. */
    private var watchedState by mutableStateOf<WatchedState?>(null)

    /** Both clocks of the board's watched game, at the move shown; null when
     * not known (yet). */
    fun watchedClocks(): GameClocks? {
        revision
        val watched = tree.watched ?: return null
        return watchedState?.takeIf { it.gameId == watched.gameId }?.clocks?.getOrNull(tree.current.ply)
    }

    /** When the watched game's latest move arrived; null once its stream has
     * dropped, until another move comes. */
    private var watchedMoveAt by mutableStateOf<TimeMark?>(null)

    /** The watched game's stream dropped: its clocks stand still. */
    fun watchedDropped() { watchedMoveAt = null }

    /** The side whose clock runs on the watched game's board; null when
     * neither does: an earlier move shown, the game over, no connection, or
     * not both have moved yet (Lichess starts the clocks then). */
    fun watchedRunning(): Color? {
        revision
        if (!tree.isWatching || watchedMoveAt == null || tree.current !== tree.end || tree.current.ply < 2) return null
        return tree.current.position.sideToMove
    }

    /**
     * [watchedClocks] with the running one counted down since its move
     * arrived, as on Lichess's own page (developer, 2026-12-24). An
     * estimate: 3 moves late, the time to the next move is not that side's
     * thinking time; the next move brings the true value.
     */
    fun watchedClocksNow(): GameClocks? {
        val clocks = watchedClocks() ?: return null
        val side = watchedRunning() ?: return clocks
        return clocks.runDown(side, watchedMoveAt?.elapsedNow()?.inWholeSeconds?.toInt() ?: 0)
    }

    /**
     * Opens [game], of one of the watched [accounts], on the watched games'
     * own board, at its latest position; its moves come from its stream. The
     * watched account is at the bottom, White when both are watched. Not a
     * variant's game.
     */
    fun openWatched(game: TvGame, accounts: List<String>) {
        if (game.variant != null) return
        cancelMove()
        playCardOpen = false
        asking = null
        val index = trees.list.indexOfFirst { it.watched?.gameId == game.gameId }
        if (index >= 0) {
            trees.select(index)
            tree.last()
        } else {
            val opened = GameTree(headers = watchedHeaders(game.gameId, game.players))
            opened.watched = WatchedGame(game.gameId, game.betweenBots)
            fun watches(player: Player?) = player != null && accounts.any { it.equals(player.name, ignoreCase = true) }
            opened.flipped = watches(game.players?.black) && !watches(game.players?.white)
            watchedState = null
            trees.openAlone(opened)
        }
        tvShown = false
        showBoard()
        changed()
    }

    /** A watched game's moves are arriving, a whole game of them when it is
     * joined: nothing is searched until [watchedSettled]. */
    private var watchedArriving = false

    /** [applyWatched] while more may follow at once; [watchedSettled] is to
     * be called when nothing has for a moment. A move sounds only after such a
     * pause: a stream joined, or opened again, tells at once all the moves
     * made before. */
    fun watchedArrived(update: WatchedState) {
        val madeNow = !watchedArriving && watchedState?.gameId == update.gameId
        val before = tree.end.ply
        watchedArriving = true
        applyWatched(update)
        val now = tree
        if (madeNow && now.watched?.gameId == update.gameId && now.end.ply > before && now.current === now.end) sound()
    }

    /** The moves stopped coming: the position shown is searched. */
    fun watchedSettled() {
        watchedArriving = false
        analyzeCurrent()
    }

    private fun watchedHeaders(gameId: String, players: GamePlayers?): Map<String, String> = buildMap {
        put("Site", "https://lichess.org/$gameId")
        put("Result", "*")
        if (players == null) return@buildMap
        for ((side, player) in listOf("White" to players.white, "Black" to players.black)) {
            put(side, player.name)
            player.rating?.let { put("${side}Elo", it.toString()) }
            player.title?.let { put("${side}Title", it) }
        }
    }

    /**
     * News from a watched game's stream. New moves are added; the board goes
     * along only when it shows the latest one. A stream opened again tells
     * the game from its start: nothing changes until it is past what is
     * known. The end only adds the result: no analysis, for simplicity
     * (developer, 2026-12-24).
     */
    fun applyWatched(update: WatchedState) {
        val index = trees.list.indexOfFirst { it.watched?.gameId == update.gameId }
        if (index < 0) return
        val old = trees.list[index]
        val watched = old.watched?.takeIf { !it.over } ?: return
        val known = watchedState?.takeIf { it.gameId == update.gameId }
        // Not on a stream opened again, telling moves already known.
        if (known == null || update.clocks.size > known.clocks.size) watchedMoveAt = TimeSource.Monotonic.markNow()
        if (known == null || update.clocks.size >= known.clocks.size) watchedState = update

        val ending = update.ending
        val grew = update.moves.size > old.end.ply
        val tree = if (grew || ending != null) withMoves(index, update.moves) else old
        val headers = tree.headers + watchedHeaders(update.gameId, update.players) +
            (update.event?.let { mapOf("Event" to it) } ?: emptyMap()) +
            (ending?.let { endingHeaders(it, tree) } ?: emptyMap())
        // Nothing said yet of the players is no news: it stays as listed.
        val betweenBots = if (update.players != null) update.betweenBots else watched.betweenBots
        val now = watched.copy(betweenBots = betweenBots, over = ending != null)
        if (!grew && headers == tree.headers && now == watched) return
        tree.headers = headers
        tree.watched = now
        changed()
    }

    /** Watched tree [index] brought up to [moves]: extended, or rebuilt when
     * they are not what it has (a move taken back). */
    private fun withMoves(index: Int, moves: List<String>): GameTree {
        val old = trees.list[index]
        if (old.extendMainLine(moves)) return old
        val rebuilt = GameTree.fromUci(null, moves, old.headers) ?: return old
        rebuilt.watched = old.watched
        rebuilt.flipped = old.flipped
        moveTo(rebuilt, old.current.ply.takeIf { old.current !== old.end })
        trees.replace(index, rebuilt)
        return rebuilt
    }

    private fun endingHeaders(ending: GameEnding, tree: GameTree): Map<String, String> {
        val result = when (ending.winner) {
            Color.WHITE -> "1-0"
            Color.BLACK -> "0-1"
            null -> if (ending.status in NO_RESULT) "*" else "1/2-1/2"
        }
        val replayed = replaySan(null, tree.end.path().mapNotNull { it.san })
        return mapOf("Result" to result, "Termination" to Lichess.termination(ending.status, ending.winner != null, replayed))
    }

    /**
     * An ended game stays on the playing board, ended ([liveEnded]), until
     * its dialog ([endedOnBoard]) is closed ([closeEnded]): the user sees
     * the end before the board changes. Without it (tests), the tree becomes
     * a played game in place at once. Set by the apps.
     */
    var keepEndedOnPlayingBoard = false

    /** Games that ended on the playing board (Lichess ID to the finished
     * game), with [keepEndedOnPlayingBoard]. */
    private val endedLive = mutableStateMapOf<String, GameRecord>()

    /** True when the board's live game is over (ended on the playing board,
     * or reported over by its stream). */
    fun liveIsOver(): Boolean {
        revision
        val live = tree.live ?: return false
        return live.gameId in endedLive || liveStates[live.gameId]?.isOver == true
    }

    /**
     * The game that ended on the playing board in sight, for the game over
     * dialog; null otherwise. Read from the state alone, so a game that
     * ended while the app was out of sight shows its dialog on return.
     */
    fun endedOnBoard(): GameRecord? {
        revision
        if (!boardShown) return null
        return tree.live?.let { endedLive[it.gameId] }
    }

    /**
     * True when the live game on the board in sight was aborted, for its
     * dialog. An aborted game is not stored, so no record of it ever comes
     * ([endedOnBoard]): its stream's word is enough.
     */
    fun abortedOnBoard(): Boolean {
        revision
        val live = tree.live ?: return false
        return boardShown && liveStates[live.gameId]?.status in ABORTED
    }

    /**
     * The aborted game's dialog closed: its board goes, with nothing to
     * analyze, and the Analysis board takes its place, as it was left (empty
     * if there was none).
     */
    fun closeAborted() {
        val live = tree.live ?: return
        if (liveStates[live.gameId]?.status !in ABORTED) return
        showAnalysis()
        trees.close(trees.liveIndex(live.gameId))
        liveStates.remove(live.gameId)
        realPly.remove(live.gameId)
        changed()
    }

    /**
     * A restored playing board whose stream says the game is over, though it
     * ended in an earlier run (no record here): the game is read from the
     * games database, and the board ends as usual, so its dialog shows.
     * Nothing when it is not stored yet; asked again on the next change.
     */
    suspend fun loadEnded() {
        val live = tree.live ?: return
        if (live.gameId in endedLive || liveStates[live.gameId]?.isOver != true) return
        val record = lichessOwner()?.let { owner -> games?.game(Account(Site.Lichess, owner), live.gameId) } ?: return
        liveEnded(record)
    }

    /**
     * The game over dialog closed: the game goes to analysis. The playing
     * board goes; the game opens on the finished game's board (the phone's
     * one board of that kind, replacing what it held), at the move shown,
     * same side down. Back then goes to Finished games, where the game now
     * is (developer, 2026-12-23).
     */
    fun closeEnded() {
        val live = tree.live ?: return
        val record = endedLive.remove(live.gameId) ?: return
        val old = tree
        realPly.remove(live.gameId)
        val finished = GameTree.fromUci(record.initialFen, record.moves, playedHeaders(record), GameRef(record.site.key, record.siteId))
        if (finished == null) {
            notice = "This game's moves could not be read."
            return changed()
        }
        finished.flipped = old.flipped
        val ply = old.current.ply
        if (oneBoard) {
            trees.openAlone(finished)
            trees.close(trees.liveIndex(live.gameId))
        } else {
            trees.replace(trees.liveIndex(live.gameId), finished)
        }
        moveTo(finished, ply)
        homeTab = HomeTab.Finished
        // The play card (Offer draw, Resign) belongs to the playing board.
        playCardOpen = false
        changed()
    }

    /**
     * A live game has ended: its open tree, if any, becomes an ordinary
     * played game, with the final moves and headers, and analysis enabled;
     * with [keepEndedOnPlayingBoard], it stays on the playing board, ended.
     */
    fun liveEnded(record: GameRecord) {
        val index = trees.liveIndex(record.siteId)
        if (index < 0) return
        // A move still waiting for confirmation can no longer be sent.
        if (pendingMove != null && trees.list[index] === tree) cancelMove()
        if (asking?.gameId == record.siteId) asking = null
        if (outgoing?.gameId == record.siteId) outgoing = null
        // Only the real moves go on: it becomes an ordinary tree.
        clearTries(trees.list[index], record.siteId)
        if (keepEndedOnPlayingBoard) {
            endPlayingBoard(index, record)
            return
        }
        realPly.remove(record.siteId)
        val tree = trees.list[index]
        val sameStart = tree.root.position.fen == (Position.fromFen(record.initialFen ?: START_FEN)?.fen)
        if (!sameStart || !tree.extendMainLine(record.moves)) {
            // The tree does not start where the game did (opened from a
            // listed position): rebuilt from the full game.
            val rebuilt = GameTree.fromUci(record.initialFen, record.moves, playedHeaders(record), GameRef(record.site.key, record.siteId))
                ?: return
            rebuilt.flipped = tree.flipped
            rebuilt.last()
            trees.replace(index, rebuilt)
        } else {
            tree.headers = playedHeaders(record)
            tree.live = null
            // Now a finished game: it moves among the finished games.
            trees.regroup()
        }
        changed()
    }

    /**
     * [liveEnded] on the phone: the tree keeps its place as the playing
     * board (still live, so still blue and uncounted), with the final moves
     * and headers, the result included; nothing can be played on it.
     */
    private fun endPlayingBoard(index: Int, record: GameRecord) {
        endedLive[record.siteId] = record
        val tree = trees.list[index]
        val sameStart = tree.root.position.fen == (Position.fromFen(record.initialFen ?: START_FEN)?.fen)
        if (sameStart && tree.extendMainLine(record.moves)) {
            tree.headers = playedHeaders(record)
        } else {
            val rebuilt = GameTree.fromUci(record.initialFen, record.moves, playedHeaders(record), GameRef(record.site.key, record.siteId))
                ?: return changed()
            rebuilt.live = tree.live
            rebuilt.flipped = tree.flipped
            rebuilt.last()
            trees.replace(index, rebuilt)
        }
        realPly[record.siteId] = record.moves.size
        changed()
    }

    /** As the sites' own PGN exports write them, so a copied PGN carries the
     * game's details. */
    private fun playedHeaders(record: GameRecord): Map<String, String> = buildMap {
            val speed = speedOf(record.timeControl).title(record.site)
            put("Event", "${if (record.rated) "Rated" else "Casual"} $speed game")
            put("Site", gameUrl(record.site, record.siteId))
            // The start in the standard Date (unknown: "????.??.??", never the
            // end passed off as the start) and Lichess's UTCTime; the end in
            // Chess.com's EndDate and EndTime, by which games are listed (All
            // Games, and the tree menu). All in UTC.
            val start = record.startedAt
            put("Date", start?.let(::pgnDate) ?: "????.??.??")
            start?.let { put("UTCTime", pgnTime(it)) }
            put("EndDate", pgnDate(record.endedAt))
            put("EndTime", pgnTime(record.endedAt))
            put("Round", "-")
            put("White", record.white)
            put("Black", record.black)
            put("Result", record.result)
            record.whiteRating?.let { put("WhiteElo", it.toString()) }
            record.blackRating?.let { put("BlackElo", it.toString()) }
            put("TimeControl", record.timeControl)
            put("Termination", record.termination)
    }

    private fun openGame(newTree: GameTree?, ply: Int?) {
        if (newTree == null) {
            notice = "This game's moves could not be read."
            return
        }
        // The phone: fresh from the database, in place of the one board,
        // even when it held this game (its work was discarded on back).
        if (oneBoard) {
            cancelMove()
            asking = null
            trees.openAlone(newTree)
            moveTo(newTree, ply)
            showBoard()
            changed()
            return
        }
        when (val result = trees.open(newTree)) {
            is Trees.OpenResult.Opened -> moveTo(newTree, ply)
            is Trees.OpenResult.AlreadyOpen -> if (ply != null) moveTo(trees.list[result.index], ply)
            Trees.OpenResult.Full -> notice = Trees.FULL_MESSAGE
        }
        // Opened from a list (Finished games): the board is shown.
        if (trees.current === newTree || trees.current.ref == newTree.ref) showBoard()
        changed()
    }

    /** Puts [t] at main-line [ply], or at the end when null. */
    private fun moveTo(t: GameTree, ply: Int?) {
        val line = t.root.mainContinuation()
        t.goTo(if (ply == null) line.last() else line[ply.coerceIn(0, line.lastIndex)])
    }

    companion object {
        const val NO_ENGINE = "No engine."
        /** A send that found no connection, or was tried without one. */
        const val NO_CONNECTION = "No connection to Lichess."
        const val STARTING_ENGINE = "Starting the engine..."

        /** Where "infinite" analysis stops on a watched game: the desktop's
         * default depth. */
        const val WATCHED_DEPTH = 30

        /** After this many interruptions in a row a game is set aside, or
         * the engine is not started again. */
        const val MAX_ENGINE_DEATHS = 3

        /** Lichess's statuses of games that were never really played. */
        private val ABORTED = setOf("aborted", "noStart")

        /** Lichess's statuses of games over without a result. */
        private val NO_RESULT = ABORTED + "unknownFinish"

        /** How long the sending dialog waits for Lichess before saying it did
         * not answer (Chess.com's value is not published; developer,
         * 2026-12-23: tuned after use). */
        const val SEND_TIMEOUT_MS = 10_000L
    }
}
