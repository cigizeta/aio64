package io.github.cigizeta.aio64.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

/** Human titles (GM, IM, FM...): an orange-brown, as Lichess shows them. */
private val TITLE = Color(0xFFBF811D)

/** BOT: a color of its own, so a bot is never challenged by mistake. */
private val BOT = Color(0xFFC2185B)

/**
 * A player's name with the title before it, the title bold and colored
 * (BOT apart from human titles); the name as plain text. [after] follows,
 * plain (a rating, for instance).
 */
fun titledName(title: String?, name: String, after: String = ""): AnnotatedString = buildAnnotatedString {
    if (!title.isNullOrBlank()) {
        withStyle(SpanStyle(color = if (title == "BOT") BOT else TITLE, fontWeight = FontWeight.Bold)) { append(title) }
        append(" ")
    }
    append(name)
    append(after)
}
