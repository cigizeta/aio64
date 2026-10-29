package io.github.cigizeta.mentes.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.cigizeta.mentes.chess.Color
import io.github.cigizeta.mentes.chess.Line
import io.github.cigizeta.mentes.chess.Move
import io.github.cigizeta.mentes.chess.Piece
import io.github.cigizeta.mentes.chess.PieceType
import io.github.cigizeta.mentes.chess.START_FEN
import io.github.cigizeta.mentes.lichess.GameFull
import io.github.cigizeta.mentes.lichess.GamePlayer
import io.github.cigizeta.mentes.lichess.LichessClient
import io.github.cigizeta.mentes.lichess.LichessException
import io.github.cigizeta.mentes.supportsDrag
import io.github.cigizeta.mentes.ui.board.Board
import io.github.cigizeta.mentes.ui.board.pieceIcon
import androidx.compose.ui.graphics.Color as UiColor

private val CANCEL_RED = UiColor(0xFFD0384E)
private val CONFIRM_GREEN = UiColor(0xFF3E9A3E)
private val SIDE_MIN = 220.dp

private sealed interface GameLoad {
    data object Loading : GameLoad
    data class Loaded(val game: GameFull, val line: Line) : GameLoad
    data class Failed(val message: String) : GameLoad
}

/** An ongoing game, laid out after the official Lichess app. */
@Composable
fun GameScreen(
    token: String,
    gameId: String,
    myColor: Color,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var load by remember { mutableStateOf<GameLoad>(GameLoad.Loading) }

    LaunchedEffect(gameId) {
        val client = LichessClient(token)
        load = try {
            val game = client.gameFull(gameId)
            val fen = game.initialFen.takeUnless { it == "startpos" } ?: START_FEN
            Line.fromUci(fen, game.state.uciMoves)?.let { GameLoad.Loaded(game, it) }
                ?: GameLoad.Failed("This game's moves could not be read.")
        } catch (e: LichessException) {
            GameLoad.Failed(e.message ?: "Unknown error.")
        } finally {
            client.close()
        }
    }

    Box(modifier.fillMaxSize()) {
        when (val l = load) {
            GameLoad.Loading -> Column {
                TopBar("", onBack)
                Text("Loading...", Modifier.padding(16.dp))
            }
            is GameLoad.Failed -> Column {
                TopBar("", onBack)
                Text(l.message, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
            }
            is GameLoad.Loaded -> GameView(l.game, l.line, myColor, onBack)
        }
    }
}

@Composable
private fun GameView(game: GameFull, line: Line, myColor: Color, onBack: () -> Unit) {
    // ply = number of moves shown; line.moves.size is the latest position.
    var ply by remember(line) { mutableStateOf(line.moves.size) }
    var selected by remember(line) { mutableStateOf<Int?>(null) }
    var pending by remember(line) { mutableStateOf<Move?>(null) }
    var promotionChoices by remember(line) { mutableStateOf<List<Move>>(emptyList()) }

    val latest = line.last

    // The input handlers below are called from gesture detectors that may
    // hold an old copy of them, so they read the state when called and never
    // use values captured at composition time.
    fun canMove() =
        ply == line.moves.size && pending == null && game.state.status == "started" && latest.sideToMove == myColor

    fun targetsOf(from: Int?): Set<Int> =
        from?.let { f -> latest.legalMoves.filter { it.from == f }.map { it.to }.toSet() }.orEmpty()

    val shown = if (pending != null) latest.play(pending!!) else line.positions[ply]
    val lastMove = pending ?: line.moves.getOrNull(ply - 1)
    val targets = targetsOf(selected)

    fun choose(from: Int, to: Int) {
        val moves = latest.legalMoves.filter { it.from == from && it.to == to }
        selected = null
        when {
            moves.isEmpty() -> {}
            moves.size == 1 -> pending = moves[0]
            else -> promotionChoices = moves
        }
    }

    fun onTap(square: Int) {
        if (!canMove()) return
        val from = selected
        when {
            from != null && square in targetsOf(from) -> choose(from, square)
            latest[square]?.color == myColor && square != from -> selected = square
            else -> selected = null
        }
    }

    fun goTo(target: Int) {
        ply = target.coerceIn(0, line.moves.size)
        pending = null
        selected = null
    }

    val opponent = if (myColor == Color.WHITE) game.black else game.white
    val me = if (myColor == Color.WHITE) game.white else game.black
    val title = listOfNotNull(
        game.daysPerTurn?.let { if (it == 1) "1 day" else "$it days" },
        if (game.rated) "Rated" else "Casual",
    ).joinToString(" • ")

    val board = @Composable { mod: Modifier ->
        Board(
            position = shown,
            flipped = myColor == Color.BLACK,
            lastMove = lastMove,
            selected = selected,
            targets = targets,
            dragEnabled = supportsDrag && canMove(),
            onTap = ::onTap,
            onDrag = { from, to -> if (canMove()) choose(from, to) },
            modifier = mod,
        )
    }
    // Under the board: the confirmation while a move is pending, your own
    // bar otherwise, as in the official app.
    val myRow = @Composable {
        if (pending != null) {
            ConfirmRow(onCancel = { pending = null })
        } else {
            PlayerBar(me, toMove = latest.sideToMove == myColor)
        }
    }
    val toolbar = @Composable {
        Toolbar(
            canBack = ply > 0,
            canForward = ply < line.moves.size,
            onBack = { goTo(ply - 1) },
            onForward = { goTo(ply + 1) },
            onLatest = { goTo(line.moves.size) },
        )
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 600.dp) {
            // The board takes the height, but never squeezes the side column
            // below SIDE_MIN: the move list needs room to be readable.
            val boardSize = minOf(maxHeight - 16.dp, maxWidth - 16.dp - 12.dp - SIDE_MIN)
            Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                board(Modifier.size(boardSize))
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TopBar(title, onBack)
                    PlayerBar(opponent, toMove = latest.sideToMove != myColor)
                    MoveList(line.sans, ply, onSelect = ::goTo, Modifier.weight(1f))
                    myRow()
                    toolbar()
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                TopBar(title, onBack)
                MoveStrip(line.sans, ply, onSelect = ::goTo)
                Spacer(Modifier.height(8.dp))
                PlayerBar(opponent, toMove = latest.sideToMove != myColor)
                board(Modifier.fillMaxWidth())
                myRow()
                Spacer(Modifier.weight(1f))
                toolbar()
            }
        }
    }

    if (promotionChoices.isNotEmpty()) {
        PromotionDialog(
            color = myColor,
            onPick = { type ->
                pending = promotionChoices.first { it.promotion == type }
                promotionChoices = emptyList()
            },
            onDismiss = { promotionChoices = emptyList() },
        )
    }
}

@Composable
private fun TopBar(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack) { Text("←", fontSize = 22.sp) }
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        // The game menu (resign, draw, ...) arrives with live play.
        TextButton(onClick = {}, enabled = false) { Text("⋯", fontSize = 22.sp) }
    }
}

@Composable
private fun PlayerBar(player: GamePlayer, toMove: Boolean, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        player.title?.let { Text(it, color = UiColor(0xFFBF811D), fontWeight = FontWeight.Bold) }
        Text(player.name ?: player.displayName, fontWeight = if (toMove) FontWeight.Bold else FontWeight.Medium)
        player.rating?.let { Text("$it", style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun ConfirmRow(onCancel: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SquareButton("✕", CANCEL_RED, enabled = true, onClick = onCancel)
        // The text takes what is left, so the two buttons always stay square.
        Text("Confirm move", Modifier.weight(1f), textAlign = TextAlign.Center, maxLines = 1)
        // Sending moves arrives with live play; until then the tick is off.
        SquareButton("✓", CONFIRM_GREEN, enabled = false, onClick = {})
    }
}

@Composable
private fun SquareButton(glyph: String, color: UiColor, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .requiredSize(40.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (enabled) color else color.copy(alpha = 0.35f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(glyph, color = UiColor.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Toolbar(canBack: Boolean, canForward: Boolean, onBack: () -> Unit, onForward: () -> Unit, onLatest: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
        ToolbarButton("≡", enabled = false, onClick = {})
        // A plain arrow to the bar: the "next track" symbol renders as a
        // colored emoji on Windows.
        ToolbarButton("⇥", enabled = canForward, onClick = onLatest)
        ToolbarButton("‹", enabled = canBack, onClick = onBack)
        ToolbarButton("›", enabled = canForward, onClick = onForward)
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.ToolbarButton(glyph: String, enabled: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled, modifier = Modifier.weight(1f)) {
        Text(glyph, fontSize = 24.sp, textAlign = TextAlign.Center)
    }
}

private val FIGURINES = mapOf('K' to '♔', 'Q' to '♕', 'R' to '♖', 'B' to '♗', 'N' to '♘')

/** SAN with piece letters shown as symbols (Nxe4 as a knight symbol, xe4). */
private fun figurine(san: String): String = san.map { FIGURINES[it] ?: it }.joinToString("")

/** Numbered rows, two moves per row; the shown move is highlighted. */
@Composable
private fun MoveList(sans: List<String>, ply: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val state = rememberLazyListState()
    val rows = (sans.size + 1) / 2
    LaunchedEffect(sans.size) { if (rows > 0) state.scrollToItem(rows - 1) }
    LazyColumn(modifier.fillMaxWidth(), state = state) {
        items(rows) { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text("${row + 1}.", Modifier.width(40.dp))
                for (i in listOf(2 * row, 2 * row + 1)) {
                    if (i < sans.size) MoveCell(figurine(sans[i]), i + 1 == ply, { onSelect(i + 1) }, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun MoveStrip(sans: List<String>, ply: Int, onSelect: (Int) -> Unit) {
    val state = rememberLazyListState()
    LaunchedEffect(sans.size, ply) { if (sans.isNotEmpty()) state.scrollToItem((ply - 1).coerceAtLeast(0)) }
    LazyRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp), state = state) {
        itemsIndexed(sans) { i, san ->
            val label = if (i % 2 == 0) "${i / 2 + 1}. ${figurine(san)}" else figurine(san)
            MoveCell(label, i + 1 == ply, { onSelect(i + 1) })
        }
    }
}

@Composable
private fun MoveCell(text: String, current: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clickable(onClick = onClick)
            .then(if (current) Modifier.background(MaterialTheme.colorScheme.primaryContainer) else Modifier)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text,
            fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
            color = if (current) MaterialTheme.colorScheme.primary else UiColor.Unspecified,
        )
    }
}

@Composable
private fun PromotionDialog(color: Color, onPick: (PieceType) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Promote to") },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (type in listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT)) {
                    Image(
                        rememberVectorPainter(pieceIcon(Piece(color, type))),
                        contentDescription = type.name.lowercase(),
                        modifier = Modifier.size(56.dp).clickable { onPick(type) },
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
