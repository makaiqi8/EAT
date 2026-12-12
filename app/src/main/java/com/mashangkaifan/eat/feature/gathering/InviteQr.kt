package com.mashangkaifan.eat.feature.gathering

import android.graphics.Bitmap
import android.graphics.Color
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.mashangkaifan.eat.ui.components.copyText

object QrCodec {
    const val PREFIX = "EAT-GATHERING:"
    fun encode(content: String, size: Int = 512): ImageBitmap {
        require(content.isNotBlank()) { "二维码内容不能为空" }
        require(size > 0) { "二维码尺寸无效" }
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        for (y in 0 until size) for (x in 0 until size) bitmap.setPixel(x, y, if (matrix.get(x, y)) Color.BLACK else Color.WHITE)
        return bitmap.asImageBitmap()
    }
    fun decodeRgb(width: Int, height: Int, pixels: IntArray): String? = try {
        decode(RGBLuminanceSource(width, height, pixels))
    } catch (_: Exception) { null }
    fun decodeYuv(data: ByteArray, width: Int, height: Int): String? = try {
        decode(PlanarYUVLuminanceSource(data, width, height, 0, 0, width, height, false))
    } catch (_: Exception) { null }
    private fun decode(source: LuminanceSource): String = MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(source))).text
}

class QrCodeAnalyzer(private val onCode: (String) -> Unit) : ImageAnalysis.Analyzer {
    private var completed = false
    override fun analyze(image: ImageProxy) {
        try {
            if (completed) return
            val plane = image.planes.firstOrNull() ?: return
            val buffer = plane.buffer
            val data = ByteArray(image.width * image.height)
            for (row in 0 until image.height) for (column in 0 until image.width) {
                data[row * image.width + column] = buffer.get(row * plane.rowStride + column * plane.pixelStride)
            }
            val text = QrCodec.decodeYuv(data, image.width, image.height)
            if (text != null && text.startsWith(QrCodec.PREFIX)) {
                val code = text.removePrefix(QrCodec.PREFIX)
                if (code.length == 12) { completed = true; onCode(code) }
            }
        } finally {
            image.close()
        }
    }
}

@Composable
fun InviteQrDialog(inviteCode: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(onDismissRequest=onDismiss, title={ Text("聚会邀请二维码") },
        text={ Column(horizontalAlignment=androidx.compose.ui.Alignment.CenterHorizontally) {
            Image(QrCodec.encode(QrCodec.PREFIX + inviteCode), "聚会邀请二维码", Modifier.size(260.dp))
            Spacer(Modifier.height(12.dp)); Text("邀请码：$inviteCode")
        } },
        confirmButton={ TextButton(onClick={ copyText(context, "聚会邀请码", inviteCode) }) { Text("复制邀请码") } },
        dismissButton={ TextButton(onClick=onDismiss) { Text("关闭") } })
}
