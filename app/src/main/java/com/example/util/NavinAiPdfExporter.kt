package com.example.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

object NavinAiPdfExporter {
    fun exportAndShareReplyPdf(
        context: Context,
        title: String,
        bodyText: String,
        officerName: String,
        beatName: String,
        dateTime: String
    ): Result<File> {
        return runCatching {
            val outDir = File(context.cacheDir, "navin_ai_pdfs").apply { mkdirs() }
            val outFile = File(outDir, "NavinAI_Legal_A4_${System.currentTimeMillis()}.pdf")
            FileOutputStream(outFile).use { out ->
                LegalReportFormatter.writeRawTextA4LegalPdf(
                    context = context,
                    outputStream = out,
                    subjectTitle = title.ifBlank { "Navin AI સત્તાવાર કાયદાકીય દસ્તાવેજ" },
                    bodyText = bodyText,
                    officerName = officerName,
                    beatName = beatName,
                    dateTimeText = dateTime
                )
            }

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(
                Intent.createChooser(intent, "A4 PDF પ્રિન્ટ / ડાઉનલોડ કરો").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            outFile
        }
    }
}
