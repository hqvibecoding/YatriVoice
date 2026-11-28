package com.example

import android.graphics.Bitmap
import android.util.Base64
import com.example.core.Base64BitmapCache
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class YatriVoiceScaleTest {

    @Test
    fun `computeInSampleSize scales down 48MP photos safely`() {
        val sample = Base64BitmapCache.computeInSampleSize(8000, 6000, maxDimPx = 512)
        assertEquals(8, sample)
        val small = Base64BitmapCache.computeInSampleSize(256, 256, maxDimPx = 512)
        assertEquals(1, small)
    }

    @Test
    fun `Base64BitmapCache gracefully returns null on corrupt or empty payload`() = runTest {
        assertNull(Base64BitmapCache.decodeCached("", maxDimPx = 256))
        assertNull(Base64BitmapCache.decodeCached("not_valid_base64!!!@@@", maxDimPx = 256))
    }

    @Test
    fun `Base64BitmapCache decodes and caches valid data URI bitmap off main thread`() = runTest {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        val dataUri = "data:image/png;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)

        val decoded1 = Base64BitmapCache.decodeCached(dataUri, maxDimPx = 192)
        val decoded2 = Base64BitmapCache.decodeCached(dataUri, maxDimPx = 192)
        assertNotNull(decoded1)
        assertNotNull(decoded2)
        assertEquals(64, decoded1?.width)
    }
}
