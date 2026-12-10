package dev.proxylink.core

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

// the QR code maker of the app: ZXing, error correction level H (about 30 % of the code can be lost), the size follows the text (the standard
// versions 1 to 40), no quiet zone (the view draws it). the codes show the ticket of an image offer and the pairing ticket of a phone
object QrCode {
    // dark = true. returns [row][column], square; null when the text does not fit into a code
    fun encode(text: String): Array<BooleanArray>? = try {
        val hints = mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.H, EncodeHintType.MARGIN to 0)
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
        Array(m.height) { y -> BooleanArray(m.width) { x -> m.get(x, y) } }
    } catch (e: Exception) {
        null
    }
}
