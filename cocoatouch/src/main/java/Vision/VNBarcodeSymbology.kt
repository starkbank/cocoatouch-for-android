package Vision


// Vision's kinds of barcode, by the names the app reads them with. Nothing in this module reads
// barcodes: the app's scanner util (Google's code scanner on Android) is told what to read in these terms.
enum class VNBarcodeSymbology(val rawValue: String) {
    qr("VNBarcodeSymbologyQR"),
    i2of5("VNBarcodeSymbologyI2of5"),
    i2of5Checksum("VNBarcodeSymbologyI2of5Checksum"),
    itf14("VNBarcodeSymbologyITF14"),
    code128("VNBarcodeSymbologyCode128"),
    code39("VNBarcodeSymbologyCode39"),
    codabar("VNBarcodeSymbologyCodabar");

    companion object {
        operator fun invoke(rawValue: String): VNBarcodeSymbology? {
            return entries.firstOrNull { it.rawValue == rawValue }
        }
    }
}
