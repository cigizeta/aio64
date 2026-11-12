package io.github.cigizeta.mentes

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.cigizeta.mentes.chess.Position
import io.github.cigizeta.mentes.ui.board.Board

/** For now, the board at the start position; move input comes with trees. */
@Composable
fun App() {
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            // The board is square: it takes the smaller side of the window,
            // or a landscape window would cut off its first and last ranks.
            BoxWithConstraints(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                Board(
                    position = Position.start(),
                    flipped = false,
                    lastMove = null,
                    selected = null,
                    targets = emptySet(),
                    dragEnabled = false,
                    onTap = {},
                    onDrag = { _, _ -> },
                    modifier = Modifier.size(minOf(maxWidth, maxHeight)),
                )
            }
        }
    }
}
