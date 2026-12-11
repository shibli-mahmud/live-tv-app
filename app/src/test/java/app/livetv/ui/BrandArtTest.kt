package app.livetv.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The launcher icon, TV banner and Studio Shibli art are made by the designer (design/brand/BRANDING.md) and must
 * never be regenerated here. This only checks that they are in place at the expected sizes.
 */
class BrandArtTest {
    private fun size(path: String): Pair<Int, Int> {
        val f = File("src/main/res/$path")
        assertTrue("missing $path", f.exists())
        val b = f.readBytes()   // PNG IHDR: width and height are big-endian ints at bytes 16 and 20
        fun int(o: Int) = (0..3).fold(0) { acc, i -> (acc shl 8) or (b[o + i].toInt() and 0xff) }
        return int(16) to int(20)
    }

    @Test fun tvBannerInPlace() {
        assertEquals(320 to 180, size("drawable-xhdpi/tv_banner.png"))
        assertEquals(640 to 360, size("drawable-xxxhdpi/tv_banner.png"))
    }

    @Test fun iconAndBrandArtInPlace() {
        for (d in listOf("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi")) for (n in listOf("ic_launcher", "ic_launcher_round", "ic_launcher_foreground", "ic_launcher_background", "ic_launcher_monochrome"))
            assertTrue("missing mipmap-$d/$n.png", File("src/main/res/mipmap-$d/$n.png").exists())
        size("drawable-nodpi/brand_studio_shibli_mark.png")
        size("drawable-nodpi/brand_studio_shibli_wordmark.png")
    }
}
