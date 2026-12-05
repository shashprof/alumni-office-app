package com.alumnioffice.kengeri.events

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** QR codes for tickets and links. */
object Qr {
    /** Module grid (true = dark), without the quiet zone. */
    fun modules(text: String): Array<BooleanArray> {
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0,
            mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.CHARACTER_SET to "UTF-8"))
        return Array(m.height) { r -> BooleanArray(m.width) { c -> m.get(c, r) } }
    }

    /** Reads a QR code from ARGB pixels (desktop: a photo or screenshot of the ticket). */
    fun decode(argb: IntArray, w: Int, h: Int): String? = try {
        MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(w, h, argb))),
            mapOf(DecodeHintType.TRY_HARDER to true, DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE))).text
    } catch (e: Exception) { null }

    /** Ticket payload. Scanning accepts this or the bare code. */
    fun ticketPayload(eventId: String, code: String) = "AOK:${eventId.take(8)}:$code"

    /** The ticket code inside a scanned text. */
    fun codeFrom(scanned: String): String {
        val t = scanned.trim()
        return if (t.startsWith("AOK:")) t.substringAfterLast(':').uppercase() else t.uppercase().filter { it.isLetterOrDigit() }
    }

    private val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    fun newCode(existing: Set<String>): String {
        val r = java.security.SecureRandom()
        while (true) {
            val c = (1..6).map { ALPHABET[r.nextInt(ALPHABET.length)] }.joinToString("")
            if (c !in existing) return c
        }
    }
}
