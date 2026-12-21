package app.honmani.reader.data.ocr

import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import javax.imageio.stream.MemoryCacheImageOutputStream
import kotlin.math.roundToInt

actual object PlatformImages {
    actual fun decode(bytes: ByteArray, maxDimension: Int): RgbImage? {
        if (bytes.isEmpty()) return null
        val buffered = ImageIO.read(ByteArrayInputStream(bytes)) ?: return null
        val w = buffered.width
        val h = buffered.height
        if (w <= 0 || h <= 0) return null
        val pixels = IntArray(w * h)
        buffered.getRGB(0, 0, w, h, pixels, 0, w)
        for (i in pixels.indices) {
            pixels[i] = pixels[i] and 0xFFFFFF
        }
        val image = RgbImage(w, h, pixels)
        if (maxDimension <= 0) return image
        val longest = maxOf(w, h)
        if (longest <= maxDimension) return image
        val scale = maxDimension.toFloat() / longest.toFloat()
        val targetW = (w * scale).roundToInt().coerceAtLeast(1)
        val targetH = (h * scale).roundToInt().coerceAtLeast(1)
        return image.resizeBilinear(targetW, targetH)
    }

    actual fun encodeJpeg(image: RgbImage, quality: Int): ByteArray {
        val buffered = toBufferedImage(image)
        val out = ByteArrayOutputStream()
        val writers = ImageIO.getImageWritersByFormatName("jpeg")
        check(writers.hasNext()) { "No JPEG ImageWriter available" }
        val writer = writers.next()
        try {
            val param = writer.defaultWriteParam.apply {
                if (canWriteCompressed()) {
                    compressionMode = ImageWriteParam.MODE_EXPLICIT
                    compressionQuality = quality.coerceIn(1, 100) / 100f
                }
            }
            MemoryCacheImageOutputStream(out).use { stream ->
                writer.output = stream
                writer.write(null, IIOImage(buffered, null, null), param)
                stream.flush()
            }
        } finally {
            writer.dispose()
        }
        return out.toByteArray()
    }

    actual fun encodePng(image: RgbImage): ByteArray {
        val buffered = toBufferedImage(image)
        val out = ByteArrayOutputStream()
        check(ImageIO.write(buffered, "png", out)) { "PNG encoding failed" }
        return out.toByteArray()
    }

    private fun toBufferedImage(image: RgbImage): BufferedImage {
        val buffered = BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_RGB)
        buffered.setRGB(0, 0, image.width, image.height, image.rgb, 0, image.width)
        return buffered
    }
}
