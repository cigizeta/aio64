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
 * Renders Aio64's icon into the .ico the Windows installer needs, and optionally the MSI dialogs'
 * artwork:
 *
 *     iconGen <icon svg> <out dir> [<msi dir>]
 *
 * writes `aio64.ico` (bitmaps 16 to 128 px, PNG 256 px) to the out dir, and to the msi dir, when
 * given, `banner.bmp` and `dialog.bmp`: the WiX UI's banner and Welcome/Finish background, which
 * otherwise show WiX's stock artwork instead of Aio64's (developer, 2026-12-23). A folder of its
 * own: the out dir is on the app's classpath, and the bitmaps have no use there.
 */
fun main(args: Array<String>) {
    require(args.size in 2..3) { "usage: iconGen <icon svg> <out dir> [<msi dir>]" }
    val svg = File(args[0]).readText()
    val out = File(args[1]).apply { mkdirs() }

    // Windows reads PNG inside an .ico reliably only for 256 px; smaller sizes are classic bitmaps.
    val entries = listOf(16, 24, 32, 48, 64, 128).map { it to dib(render(svg, it)) } +
        listOf(256 to png(render(svg, 256)))
    File(out, "aio64.ico").writeBytes(ico(entries))

    if (args.size == 3) {
        val msi = File(args[2]).apply { mkdirs() }
        File(msi, "banner.bmp").writeBytes(bmp(banner(svg)))
        File(msi, "dialog.bmp").writeBytes(bmp(dialog(svg)))
    }
}

// The WiX UI's fixed sizes. The banner's left part carries the page's title and description, so
// the icon goes on its right; the dialog's text starts 164 px in, so the artwork stays left of it.
private const val BANNER_W = 493
private const val BANNER_H = 58
private const val DIALOG_W = 493
private const val DIALOG_H = 312
private const val DIALOG_STRIP = 164

/** The dialog's left strip: a lighter cream than the icon's own (#e9dfc9), which hid the icon's
 * rounded square (developer, 2026-12-23). */
private const val CREAM = 0xFFF7F2E8.toInt()
private const val WHITE = 0xFFFFFFFF.toInt()

/** White, the icon at 44 px on the right, centered in height. */
private fun banner(svg: String): Image {
    val surface = Surface.makeRasterN32Premul(BANNER_W, BANNER_H)
    surface.canvas.clear(WHITE)
    val size = 44
    surface.canvas.drawImage(render(svg, size), (BANNER_W - size - 12).toFloat(), ((BANNER_H - size) / 2).toFloat())
    return surface.makeImageSnapshot()
}

/** White, with the left strip in cream and the icon at 96 px centered in it, near the top. */
private fun dialog(svg: String): Image {
    val surface = Surface.makeRasterN32Premul(DIALOG_W, DIALOG_H)
    surface.canvas.clear(WHITE)
    surface.canvas.drawRect(org.jetbrains.skia.Rect.makeWH(DIALOG_STRIP.toFloat(), DIALOG_H.toFloat()), org.jetbrains.skia.Paint().apply { color = CREAM })
    val size = 96
    surface.canvas.drawImage(render(svg, size), ((DIALOG_STRIP - size) / 2).toFloat(), 48f)
    return surface.makeImageSnapshot()
}

/** A 24-bit BMP, as WiX's UI wants: a 14-byte file header, a BITMAPINFOHEADER, then BGR rows
 * bottom-up, each padded to 4 bytes. The images are opaque, so alpha is dropped. */
private fun bmp(image: Image): ByteArray {
    val w = image.width
    val h = image.height
    val bitmap = Bitmap()
    bitmap.allocPixels(ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL))
    image.readPixels(bitmap)
    val pixels = bitmap.readPixels()!! // top-down, BGRA
    val rowBytes = (w * 3 + 3) / 4 * 4
    val data = rowBytes * h
    val buffer = ByteBuffer.allocate(14 + 40 + data).order(ByteOrder.LITTLE_ENDIAN)
    buffer.put('B'.code.toByte()).put('M'.code.toByte()).putInt(14 + 40 + data).putInt(0).putInt(14 + 40)
    buffer.putInt(40).putInt(w).putInt(h).putShort(1).putShort(24)
    buffer.putInt(0).putInt(data).putInt(2835).putInt(2835).putInt(0).putInt(0)
    for (row in h - 1 downTo 0) {
        for (x in 0 until w) {
            val i = (row * w + x) * 4
            buffer.put(pixels[i]).put(pixels[i + 1]).put(pixels[i + 2])
        }
        repeat(rowBytes - w * 3) { buffer.put(0) }
    }
    return buffer.array()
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
