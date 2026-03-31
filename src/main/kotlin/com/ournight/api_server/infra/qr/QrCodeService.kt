package com.ournight.api_server.infra.qr

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.client.j2se.MatrixToImageWriter
import com.ournight.api_server.domain.store.dao.StoreTableRepository
import com.ournight.api_server.infra.s3.S3Service
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.io.ByteArrayOutputStream

@Service
class QrCodeService(
    private val storeTableRepository: StoreTableRepository,
    private val s3Service: S3Service
) {

    @Transactional
    fun getOrGenerateQrImages(qrLinks: List<String>): List<QrGenerateResult> {
        val tables = storeTableRepository.findByQrLinkIn(qrLinks)
        val tableMap = tables.associateBy { it.qrLink }

        return qrLinks.map { link ->
            val table = tableMap[link]
                ?: throw IllegalArgumentException("해당 qrLink에 매칭되는 테이블이 없습니다: $link")

            val imageUrl = table.qrImageUrl ?: run {
                val qrBytes = generateQrPng(link)
                val uploadedUrl = s3Service.uploadBytes(qrBytes, "image/png", "qr-codes")
                table.qrImageUrl = uploadedUrl
                uploadedUrl
            }

            QrGenerateResult(qrLink = link, qrImageUrl = imageUrl)
        }
    }

    private fun generateQrPng(content: String, size: Int = 300): ByteArray {
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.MARGIN to 1
        )
        val bitMatrix = MultiFormatWriter().encode(
            content, BarcodeFormat.QR_CODE, size, size, hints
        )
        val output = ByteArrayOutputStream()
        MatrixToImageWriter.writeToStream(bitMatrix, "PNG", output)
        return output.toByteArray()
    }
}

data class QrGenerateResult(
    val qrLink: String,
    val qrImageUrl: String
)
