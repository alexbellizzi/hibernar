package br.com.hibernar.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Paleta noturna: o app é olhado de madrugada, com a tela no mínimo.
 * Fundo azul-tinta, menta para o que está protegido, âmbar para o alarme.
 */
object Ink {
    val Night = Color(0xFF070B14)
    val Surface = Color(0xFF0F1626)
    val Raised = Color(0xFF17203A)
    val Line = Color(0xFF243050)
    val Mint = Color(0xFF4DD8C0)
    val Amber = Color(0xFFFFB84D)
    val Danger = Color(0xFFFF6B6B)
    val Text = Color(0xFFE8EDF7)
    val Muted = Color(0xFF7C8AA5)
}

private val scheme = darkColorScheme(
    primary = Ink.Mint,
    onPrimary = Ink.Night,
    secondary = Ink.Amber,
    onSecondary = Ink.Night,
    background = Ink.Night,
    onBackground = Ink.Text,
    surface = Ink.Surface,
    onSurface = Ink.Text,
    surfaceVariant = Ink.Raised,
    onSurfaceVariant = Ink.Muted,
    error = Ink.Danger,
    outline = Ink.Line,
)

@Composable
fun HibernarTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, content = content)
}
