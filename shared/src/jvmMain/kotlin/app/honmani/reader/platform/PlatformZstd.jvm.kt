package app.honmani.reader.platform

import com.github.luben.zstd.ZstdInputStream
import java.io.InputStream

actual fun zstdStream(input: InputStream): InputStream = ZstdInputStream(input)
