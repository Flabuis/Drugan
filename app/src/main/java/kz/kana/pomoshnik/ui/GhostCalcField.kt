package kz.kana.pomoshnik.ui

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import kz.kana.pomoshnik.calc.Calc

/**
 * Поле ввода с калькулятором-подсказкой.
 * Пишешь "20+60" — серым появляется "=80".
 * Пробел — подсказка вставляется в текст.
 * Backspace сразу после этого — "=80" убирается, пишешь сам.
 */
@Composable
fun GhostCalcField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "такси 1000 или обед 500+300",
) {
    // текст до вставки и после неё — чтобы backspace мог откатить
    var accepted by remember { mutableStateOf<Pair<String, String>?>(null) }

    val cursorAtEnd = value.selection.collapsed && value.selection.end == value.text.length
    val ghost = if (cursorAtEnd) Calc.ghostFor(value.text) else null
    val ghostColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)

    OutlinedTextField(
        value = value,
        onValueChange = { new ->
            val old = value.text
            val acc = accepted
            when {
                // пробел при видимой подсказке — вставляем результат
                ghost != null && new.text == "$old " -> {
                    val result = "$old =${Calc.plain(ghost)} "
                    accepted = old to result
                    onValueChange(TextFieldValue(result, TextRange(result.length)))
                }
                // backspace сразу после вставки — откатываем подсказку
                acc != null && old == acc.second && new.text == acc.second.dropLast(1) -> {
                    val back = acc.first + " "
                    accepted = null
                    onValueChange(TextFieldValue(back, TextRange(back.length)))
                }
                else -> {
                    if (new.text != old) accepted = null
                    onValueChange(new)
                }
            }
        },
        modifier = modifier,
        placeholder = { Text(placeholder) },
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
        visualTransformation = GhostTransformation(ghost?.let { " =" + Calc.format(it) }, ghostColor),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = {
            accepted = null
            onSubmit()
        }),
    )
}

/** Дорисовывает серый хвост "=80" в конце, не трогая настоящий текст. */
private class GhostTransformation(
    private val ghost: String?,
    private val color: Color,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        if (ghost == null) return TransformedText(text, OffsetMapping.Identity)
        val len = text.length
        val out = buildAnnotatedString {
            append(text)
            withStyle(SpanStyle(color = color)) { append(ghost) }
        }
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int = offset
            override fun transformedToOriginal(offset: Int): Int = offset.coerceAtMost(len)
        }
        return TransformedText(out, mapping)
    }

    override fun equals(other: Any?): Boolean =
        other is GhostTransformation && other.ghost == ghost && other.color == color

    override fun hashCode(): Int = ghost.hashCode() * 31 + color.hashCode()
}
