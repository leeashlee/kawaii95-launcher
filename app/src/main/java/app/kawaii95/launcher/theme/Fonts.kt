package app.kawaii95.launcher.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import app.kawaii95.launcher.R

@OptIn(ExperimentalTextApi::class)
object K95Fonts {
    /** Titles. Pixelify Sans is a variable font; the design uses weight 600. */
    val title = FontFamily(
        Font(
            R.font.pixelify_sans,
            weight = FontWeight.SemiBold,
            variationSettings = FontVariation.Settings(FontVariation.weight(600)),
        )
    )

    /** Body text (has Japanese glyphs). */
    val body = FontFamily(Font(R.font.dotgothic16))

    /** Every number: clocks, counts, keypad digits. */
    val numbers = FontFamily(Font(R.font.vt323))
}
