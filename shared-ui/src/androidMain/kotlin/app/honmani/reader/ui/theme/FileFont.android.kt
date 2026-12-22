package app.honmani.reader.ui.theme

import androidx.compose.ui.text.font.Font
import java.io.File

actual fun fontOfFile(file: File): Font = Font(file)
