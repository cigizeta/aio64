package io.github.cigizeta.aio64.icongen

import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Data
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Surface
import org.jetbrains.skia.svg.SVGDOM
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Renders Aio64's icon into the .ico the Windows installer needs:
 *
 *     iconGen <icon svg> <out dir>
 *
 * writes `aio64.ico`: bitmaps 16 to 128 px, PNG 256 px.
 */
fun main(args: Array<String>) {
    require(args.size == 2) { "usage: iconGen <icon svg> <out dir>" }
    val svg = File(args[0]).readText()
    val out = File(args[1]).apply { mkdirs() }

    // Windows reads PNG inside an .ico reliably only for 256 px; smaller sizes are classic bitmaps.
    val entries = listOf(16, 24, 32, 48, 64, 128).map { it to dib(render(svg, it)) } +
        listOf(256 to png(render(svg, 256)))
    File(out, "aio64.ico").writeBytes(ico(entries))
}

// The icon is drawn on a 16-unit grid: viewBox "0 0 16 16".
private const val GRID = 16f

/** The SVG rendered as a square image of [size] pixels. */
private fun render(svg: String, size: Int): Image {
    val dom = SVGDOM(Data.makeFromBytes(unscaled(svg).toByteArray()))
    dom.setContainerSize(GRID, GRID)
    val surface = Surface.makeRasterN32Premul(size, size)
    surface.canvas.scale(size / GRID, size / GRID)
    dom.render(surface.canvas)
    return surface.makeImageSnapshot()
}

/**
 * The root without `viewBox`, and with `width` and `height` equal to the grid, so one SVG unit is
 * one pixel and Skia scales nothing: [render] scales the canvas itself. The declared size (512,
 * for the window) would otherwise mix with the viewBox in Skia's own way.
 */
private fun unscaled(svg: String): String {
    val root = Regex("""<svg\b[^>]*>""").find(svg) ?: return svg
    val plain = root.value
        .replace(Regex("""\sviewBox="[^"]*""""), "")
        .replace(Regex("""\swidth="[^"]*""""), "")
        .replace(Regex("""\sheight="[^"]*""""), "")
        .replaceFirst("<svg", "<svg width=\"${GRID.toInt()}\" height=\"${GRID.toInt()}\"")
    return svg.replaceRange(root.range, plain)
}

private fun png(image: Image): ByteArray = image.encodeToData(EncodedImageFormat.PNG)!!.bytes

/**
 * An .ico bitmap entry: a BITMAPINFOHEADER whose height counts the colour rows and the mask's,
 * 32-bit BGRA rows bottom-up with straight (unpremultiplied) alpha, then a 1-bit AND mask, all
 * zero since the alpha channel carries the transparency, its rows padded to 4 bytes.
 */
private fun dib(image: Image): ByteArray {
    val size = image.width
    val bitmap = Bitmap()
    bitmap.allocPixels(ImageInfo(size, size, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL))
    image.readPixels(bitmap)
    val pixels = bitmap.readPixels()!! // top-down, 4 bytes per pixel
    val rowBytes = size * 4
    val maskRow = ((size + 31) / 32) * 4
    val buffer = ByteBuffer.allocate(40 + rowBytes * size + maskRow * size).order(ByteOrder.LITTLE_ENDIAN)
    buffer.putInt(40).putInt(size).putInt(size * 2)
    buffer.putShort(1).putShort(32)
    buffer.putInt(0).putInt(rowBytes * size + maskRow * size)
    buffer.putInt(0).putInt(0).putInt(0).putInt(0)
    for (row in size - 1 downTo 0) buffer.put(pixels, row * rowBytes, rowBytes)
    buffer.put(ByteArray(maskRow * size))
    return buffer.array()
}

/** An .ico: a 6-byte header, a 16-byte entry per image, then the images (bitmap or PNG data). */
private fun ico(images: List<Pair<Int, ByteArray>>): ByteArray {
    val header = ByteBuffer.allocate(6 + 16 * images.size).order(ByteOrder.LITTLE_ENDIAN)
    header.putShort(0).putShort(1).putShort(images.size.toShort())
    var offset = header.capacity()
    for ((size, data) in images) {
        val side = if (size >= 256) 0 else size // 0 means 256
        header.put(side.toByte()).put(side.toByte()).put(0).put(0)
        header.putShort(1).putShort(32)
        header.putInt(data.size).putInt(offset)
        offset += data.size
    }
    return ByteArrayOutputStream().apply {
        write(header.array())
        images.forEach { write(it.second) }
    }.toByteArray()
}
