package com.mashangkaifan.eat.feature.gathering

import androidx.compose.ui.graphics.asAndroidBitmap
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class InviteQrTest {
    @Test fun inviteCodeRoundTripsThroughQrBitmap() {
        val bitmap = QrCodec.encode("EAT-GATHERING:ABCDEFGHJKLM", 256)
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.asAndroidBitmap().getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        assertEquals("EAT-GATHERING:ABCDEFGHJKLM", QrCodec.decodeRgb(bitmap.width, bitmap.height, pixels))
    }
    @Test fun invalidImageAndContentAreHandled() {
        assertNull(QrCodec.decodeRgb(2, 2, intArrayOf(0, 0, 0, 0)))
        assertThrows(IllegalArgumentException::class.java) { QrCodec.encode("", 256) }
    }
}
