package ovh.battistella.sillon.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import ovh.battistella.sillon.R

val Fraunces = FontFamily(Font(R.font.fraunces_semibold, FontWeight.SemiBold))

val DmSans = FontFamily(
    Font(R.font.dmsans_regular, FontWeight.Normal),
    Font(R.font.dmsans_medium, FontWeight.Medium),
    Font(R.font.dmsans_semibold, FontWeight.SemiBold),
    Font(R.font.dmsans_bold, FontWeight.Bold),
)

val SillonTypography = sillonTypography(DmSans)
