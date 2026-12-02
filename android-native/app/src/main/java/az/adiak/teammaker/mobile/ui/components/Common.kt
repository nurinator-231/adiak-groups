package az.adiak.teammaker.mobile.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import az.adiak.teammaker.mobile.ui.theme.Adiak
import az.adiak.teammaker.mobile.ui.theme.AdiakRadius

/** Card surface: --adia-surface + 1px --adia-border + --adia-shadow-card. */
@Composable
fun AdiakCard(
    modifier: Modifier = Modifier,
    padding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val colors = Adiak.colors
    val shape = RoundedCornerShape(AdiakRadius.card.dp)
    val inner: @Composable () -> Unit = {
        // Column, not Box: cards routinely stack a title, a bar and a row of avatars.
        Column(Modifier.fillMaxWidth().padding(padding)) { content() }
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            tonalElevation = 0.dp,
            shadowElevation = 2.dp,
            content = inner,
        )
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            tonalElevation = 0.dp,
            shadowElevation = 2.dp,
            content = inner,
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = Adiak.colors.text,
        )
        trailing?.invoke()
    }
}

@Composable
fun InitialAvatar(
    name: String,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    val colors = Adiak.colors
    Box(
        modifier = modifier
            .size(size)
            .background(Brush.linearGradient(colors.gradientBrand), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials(name),
            color = colors.onPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.4f).sp,
        )
    }
}

fun initials(name: String): String {
    val parts = name.trim().split(" ", "(", ")", ".").filter { it.isNotBlank() }
    if (parts.isEmpty()) return "?"
    val first = parts.first().first()
    val last = if (parts.size > 1) parts.last().first() else ' '
    return ("" + first + last).trim().uppercase()
}

@Composable
fun Pill(
    text: String,
    background: Color? = null,
    foreground: Color? = null,
    modifier: Modifier = Modifier,
) {
    val colors = Adiak.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(AdiakRadius.pill.dp),
        color = background ?: colors.chipBg,
    ) {
        Text(
            text = text,
            color = foreground ?: colors.chipText,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Color? = null,
) {
    val colors = Adiak.colors
    Column(
        modifier = modifier
            .background(colors.surfaceSunken, RoundedCornerShape(AdiakRadius.control.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.displayMedium,
            fontSize = 22.sp,
            color = accent ?: colors.text,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = colors.secondary,
        )
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val colors = Adiak.colors
    Button(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp),
        enabled = enabled && !loading,
        shape = RoundedCornerShape(AdiakRadius.control.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.primaryFill,
            contentColor = colors.onPrimary,
            disabledContainerColor = colors.primaryFill.copy(alpha = 0.45f),
            disabledContentColor = colors.onPrimary,
        ),
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = colors.onPrimary,
                strokeWidth = 2.dp,
            )
        } else {
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
fun adiakTextFieldColors(): TextFieldColors {
    val colors = Adiak.colors
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = colors.text,
        unfocusedTextColor = colors.text,
        focusedBorderColor = colors.primaryFill,
        unfocusedBorderColor = colors.borderInput,
        focusedContainerColor = colors.surfaceSunken,
        unfocusedContainerColor = colors.surfaceSunken,
        focusedLabelColor = colors.primaryText,
        unfocusedLabelColor = colors.secondary,
        cursorColor = colors.primaryFill,
        focusedPlaceholderColor = colors.secondary,
        unfocusedPlaceholderColor = colors.secondary,
    )
}

@Composable
fun LoadingBlock(text: String, modifier: Modifier = Modifier) {
    val colors = Adiak.colors
    Column(
        modifier = modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CircularProgressIndicator(color = colors.primaryFill)
        Text(text, color = colors.secondary, textAlign = TextAlign.Center)
    }
}

@Composable
fun EmptyBlock(title: String, body: String, modifier: Modifier = Modifier) {
    val colors = Adiak.colors
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = colors.text, textAlign = TextAlign.Center)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = colors.secondary, textAlign = TextAlign.Center)
    }
}

/** Rounded progress track: rank ladder, capacity and weekly gain all use it. */
@Composable
fun AdiakProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 8.dp,
    color: Color? = null,
) {
    val colors = Adiak.colors
    val ratio = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(colors.border, RoundedCornerShape(height / 2)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(ratio)
                .height(height)
                .background(color ?: colors.primaryFill, RoundedCornerShape(height / 2)),
        )
    }
}

/** Compact bar chart: one bar per day, value label under it. */
@Composable
fun MiniBars(
    values: List<Int>,
    labels: List<String>,
    modifier: Modifier = Modifier,
) {
    val colors = Adiak.colors
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    Row(
        modifier = modifier.fillMaxWidth().height(96.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        values.forEachIndexed { index, value ->
            val ratio = (value.toFloat() / max).coerceIn(0.04f, 1f)
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                if (value > 0) {
                    Text(
                        text = value.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.secondary,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((56 * ratio).dp)
                        .background(
                            if (value > 0) colors.primaryFill else colors.border,
                            RoundedCornerShape(6.dp),
                        ),
                )
                Text(
                    text = labels.getOrElse(index) { "" },
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.secondary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

/** Label + trailing control, used by the settings sections. */
@Composable
fun SettingRow(label: String, content: @Composable () -> Unit) {
    val colors = Adiak.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = colors.text)
        content()
    }
}

/** Thin capacity bar: used by the group cards. */@Composable
fun CapacityBar(taken: Int, capacity: Int, modifier: Modifier = Modifier) {
    val colors = Adiak.colors
    val ratio = if (capacity <= 0) 0f else (taken.toFloat() / capacity).coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .background(colors.border, RoundedCornerShape(3.dp)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(ratio)
                .height(6.dp)
                .background(colors.primaryFill, RoundedCornerShape(3.dp)),
        )
    }
}
