package app.honmani.reader.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.platform.Font as platformFont
import java.io.File

actual fun fontOfFile(file: File): Font = platformFont(file)
