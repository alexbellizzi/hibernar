package br.com.hibernar.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        color = Ink.Muted,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.4.sp,
        modifier = modifier.padding(start = 4.dp, bottom = 8.dp, top = 20.dp)
    )
}

@Composable
fun Card(
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Ink.Surface)
            .padding(16.dp),
        content = content
    )
}

@Composable
fun ToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onChange(!checked) }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                color = if (enabled) Ink.Text else Ink.Muted,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    color = Ink.Muted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Ink.Night,
                checkedTrackColor = Ink.Mint,
                uncheckedThumbColor = Ink.Muted,
                uncheckedTrackColor = Ink.Raised,
                uncheckedBorderColor = Ink.Line,
            )
        )
    }
}

@Composable
fun ActionRow(title: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, color = Ink.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Text(value, color = Ink.Mint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * Elemento-assinatura: a carga atual desenhada como trilho, com o limiar
 * marcado como um corte vertical. Dá para ver a folga sem ler número nenhum.
 */
@Composable
fun ThresholdTrack(level: Int, threshold: Int, hibernating: Boolean) {
    val accent = if (hibernating) Ink.Amber else Ink.Mint
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(14.dp)
    ) {
        val h = size.height
        val r = CornerRadius(h / 2, h / 2)

        drawRoundRect(color = Ink.Raised, size = Size(size.width, h), cornerRadius = r)

        val fill = size.width * (level.coerceIn(0, 100) / 100f)
        if (fill > 0f) {
            drawRoundRect(color = accent, size = Size(fill, h), cornerRadius = r)
        }

        val markX = size.width * (threshold.coerceIn(0, 100) / 100f)
        drawRect(
            color = Ink.Night,
            topLeft = Offset(markX - 1.5f, 0f),
            size = Size(3f, h)
        )
        drawRect(
            color = Color.White.copy(alpha = 0.85f),
            topLeft = Offset(markX - 0.5f, 0f),
            size = Size(1f, h)
        )
    }
}

@Composable
fun StatusPill(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}
