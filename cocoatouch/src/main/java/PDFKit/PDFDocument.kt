package PDFKit

import Foundation.*
import UIKit.UIApplication
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.IOException
import java.util.UUID


// A PDF in memory. `PDFDocument(data:)` is nil for what is not a PDF Android can open. Pages are
// read with PdfRenderer, which needs a file: the bytes go to a file in the app's cache that is
// deleted as soon as it is open, so nothing of the document stays on disk.
class PDFDocument private constructor(private val bytes: ByteArray) {

    private val lock = Any()

    val pageCount: Int
        get() {
            return synchronized(lock) {
                try {
                    open()?.use { it.pageCount } ?: 0
                } catch (error: Throwable) {
                    0
                }
            }
        }

    fun dataRepresentation(): Data? {
        return Data(bytes.copyOf())
    }

    // A renderer over the document, to be closed by the caller; null when there is no Context.
    internal fun open(): PdfRenderer? {
        val context = UIApplication.shared.context
        val file = File(context.cacheDir, "pdfkit-" + UUID.randomUUID().toString())
        try {
            file.writeBytes(bytes)
            val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            return PdfRenderer(descriptor)
        } finally {
            file.delete()
        }
    }

    internal fun <T> withRenderer(block: (PdfRenderer) -> T): T? {
        return synchronized(lock) {
            try {
                open()?.use(block)
            } catch (error: IOException) {
                null
            } catch (error: SecurityException) {
                null
            }
        }
    }

    companion object {

        private val header = "%PDF-".toByteArray()

        // A document only from bytes that start as a PDF does and that Android opens. Where PdfRenderer
        // cannot run at all (a JVM test) the header decides.
        operator fun invoke(data: Data): PDFDocument? {
            val bytes = UIKit.android.dataBytes(data)
            if (bytes.size < header.size || !header.indices.all { bytes[it] == header[it] }) {
                return null
            }
            val document = PDFDocument(bytes)
            try {
                document.open()?.close()
            } catch (error: IOException) {
                return null
            } catch (error: SecurityException) {
                return null
            } catch (error: Throwable) {
                return document
            }
            return document
        }
    }
}
