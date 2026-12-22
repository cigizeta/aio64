package io.github.cigizeta.aio64.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import io.github.cigizeta.aio64.appVersion

/** About's title: the app and its version. */
internal val ABOUT_TITLE = "Aio64 $appVersion"

/** Version aside, About's text: copyright, license, and the credits the
 * embedded parts require (Stockfish's GPL with its exact source, the piece
 * set's and the opening names' licenses). Links open in the browser. */
@Composable
internal fun AboutText(modifier: Modifier = Modifier) {
    val link = SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline)
    fun AnnotatedString.Builder.url(text: String, url: String = text) {
        withLink(LinkAnnotation.Url(url, TextLinkStyles(link))) { append(text) }
    }
    // One paragraph per subject, with clear gaps between them.
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Copyright (C) 2026-2027 Calogero Zarba\nFree software under the GNU Affero General Public License, version 3.")
        Text("Stockfish 19, under the GNU General Public License, version 3.")
        Text(
            buildAnnotatedString {
                append("Opening names: ")
                url("lichess-org/chess-openings", "https://github.com/lichess-org/chess-openings")
                append(", public domain (CC0).")
            },
        )
        Text(
            buildAnnotatedString {
                append("Wikibook: texts of ")
                url("Chess Opening Theory", "https://en.wikibooks.org/wiki/Chess_Opening_Theory")
                append(" on Wikibooks, shortened, under ")
                url("CC BY-SA 4.0", CC_BY_SA)
                append(".")
            },
        )
        Text("Pieces: cburnett set by Colin M.L. Burnett, GPLv2 or later.")
        Text("Built in Kotlin with Compose Multiplatform.")
    }
}

/** About: a screen in place of the app, as Settings, with the same tinted
 * title row and back arrow. */
@Composable
internal fun AboutScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().height(48.dp).background(MaterialTheme.colorScheme.surfaceVariant),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = "Back" }) { BackIcon() }
            Text(ABOUT_TITLE, style = MaterialTheme.typography.titleMedium)
        }
        AboutText(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp))
    }
}
