package com.ickma.homecompare.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.Text

object Palette {
    val accent = Color(0xFF3B82F6)
    val accentSoft = Color(0x553B82F6)
    val card = Color(0x1FFFFFFF)
    val cardStrong = Color(0x33FFFFFF)
    val muted = Color(0xB3FFFFFF)
    val faint = Color(0x80FFFFFF)
    val good = Color(0xFF34D399)
    val warn = Color(0xFFFBBF24)
    val danger = Color(0xFFF87171)
    val star = Color(0xFFFACC15)
}

@Composable
fun Section(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier.fillMaxWidth().background(Palette.card, RoundedCornerShape(20.dp)).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        content()
    }
}

/** A button that shows on/off state. Used as a filter chip or a segment. */
@Composable
fun ChoiceButton(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        modifier = modifier,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = if (selected) Palette.accent else Palette.cardStrong,
                contentColor = Color.White,
            ),
    ) {
        Text(text, fontSize = 16.sp)
    }
}

@Composable
fun PlainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = Palette.cardStrong, contentColor = Color.White),
    ) {
        Text(text, fontSize = 16.sp)
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = Palette.accent, contentColor = Color.White),
    ) {
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun DangerButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(containerColor = Color(0x66F87171), contentColor = Color.White),
    ) {
        Text(text, fontSize = 16.sp)
    }
}

/** A row of choice buttons. */
@Composable
fun <T> SegmentRow(options: List<T>, selected: T?, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        options.forEach { ChoiceButton(label(it), it == selected, { onSelect(it) }) }
    }
}

/** 1 to 5 stars. Tap the current rating again to clear it. */
@Composable
fun StarRating(rating: Int, onRate: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        (1..5).forEach { n ->
            Button(
                onClick = { onRate(if (n == rating) 0 else n) },
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = Color.Transparent,
                        contentColor = if (n <= rating) Palette.star else Palette.faint,
                    ),
            ) {
                Text(if (n <= rating) "★" else "☆", fontSize = 26.sp)
            }
        }
    }
}

@Composable
fun FieldLabel(text: String) {
    Text(text, fontSize = 15.sp, color = Palette.muted)
}

@Composable
fun RowScope.Spacer1() = androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))

/** A value with a minus and a plus button. */
@Composable
fun Stepper(value: String, onMinus: () -> Unit, onPlus: () -> Unit, minusEnabled: Boolean = true, plusEnabled: Boolean = true) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PlainButton("−", onMinus, Modifier.width(64.dp), enabled = minusEnabled)
        Text(value, fontSize = 18.sp, modifier = Modifier.width(260.dp))
        PlainButton("+", onPlus, Modifier.width(64.dp), enabled = plusEnabled)
    }
}
