package app.kawaii95.launcher.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import app.kawaii95.launcher.theme.K95Fonts
import app.kawaii95.launcher.util.px
import app.kawaii95.launcher.util.pxSp

// Cozy Camp colors from design/tokens.json. Real theming arrives in M1.
private val Ink = Color(0xFF4A3426)
private val Ground = Color(0xFFFBF5E8)
private val Paper = Color(0xFFFFFFFF)
private val Bar1 = Color(0xFFB9CC92)
private val Accent = Color(0xFFF2A88E)
private val Muted = Color(0xFF8A7460)

@Composable
fun KeyTesterScreen(onOpenHomeSettings: () -> Unit, onClear: () -> Unit, onShare: () -> Unit, onClose: () -> Unit) {
    val last = KeyLog.lastKey.value
    Column(
        Modifier
            .fillMaxSize()
            .background(Ground)
            .systemBarsPadding()
            .padding(8.px),
        verticalArrangement = Arrangement.spacedBy(8.px),
    ) {
        // Window: title bar + last key readout
        Column(
            Modifier
                .fillMaxWidth()
                .border(BorderStroke(2.px, Ink))
                .background(Paper)
        ) {
            Box(Modifier.fillMaxWidth().background(Bar1).padding(horizontal = 8.px, vertical = 4.px)) {
                BasicText("♥ keytest.exe", style = TextStyle(fontFamily = K95Fonts.title, fontSize = 30.pxSp, color = Ink))
            }
            Column(Modifier.padding(8.px)) {
                BasicText(
                    last?.name ?: "press any key",
                    style = TextStyle(fontFamily = K95Fonts.body, fontSize = 30.pxSp, color = Ink),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(16.px)) {
                    Num("key", last?.keyCode)
                    Num("scan", last?.scanCode)
                }
                if (last != null) {
                    BasicText(last.action, style = TextStyle(fontFamily = K95Fonts.numbers, fontSize = 34.pxSp, color = Muted))
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.px)) {
            TouchButton("Home app", onOpenHomeSettings)
            TouchButton("Clear", onClear)
            TouchButton("Share", onShare)
            TouchButton("Close", onClose)
        }
        BasicText(
            "All keys are logged. Hold BACK to share the log. Leave with HOME or Close.",
            style = TextStyle(fontFamily = K95Fonts.body, fontSize = 22.pxSp, color = Muted),
        )

        LazyColumn(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .border(BorderStroke(2.px, Ink))
                .background(Paper)
                .padding(4.px)
        ) {
            items(KeyLog.entries) { e ->
                BasicText(
                    e.text,
                    style = TextStyle(
                        fontFamily = K95Fonts.numbers,
                        fontSize = 32.pxSp,
                        color = if (e.isKey) Ink else Accent,
                    ),
                )
            }
        }
    }
}

@Composable
private fun Num(label: String, value: Int?) {
    Row {
        BasicText("$label ", style = TextStyle(fontFamily = K95Fonts.body, fontSize = 24.pxSp, color = Muted))
        BasicText(
            value?.toString() ?: "--",
            style = TextStyle(fontFamily = K95Fonts.numbers, fontSize = 110.pxSp, color = Ink),
        )
    }
}

@Composable
private fun TouchButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .border(BorderStroke(2.px, Ink))
            .background(Bar1)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.px, vertical = 10.px)
    ) {
        BasicText(label, style = TextStyle(fontFamily = K95Fonts.body, fontSize = 26.pxSp, color = Ink))
    }
}
