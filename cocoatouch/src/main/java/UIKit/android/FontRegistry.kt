package UIKit.android

import Foundation.*
import android.graphics.Typeface
import java.io.File
import java.nio.ByteBuffer


// The fonts of the main bundle's Fonts/ folder, found by their PostScript or full name (what
// UIFont(name:size:) and the xibs use: "Pretendard-SemiBold"), read from each file's name table.
internal object FontRegistry {

    class Entry(
        val path: String,
        val postScriptName: String,
        val familyName: String
    )

    private var entries: Map<String, Entry>? = null
    private val typefaces = HashMap<String, Typeface>()

    fun entry(name: String): Entry? {
        return index()[name.lowercase()]
    }

    @Synchronized
    fun typeface(entry: Entry): Typeface? {
        typefaces[entry.path]?.let { return it }
        val bytes = AssetCatalog.read(entry.path) ?: return null
        if (!AndroidRuntime.isConfigured) {
            return null
        }
        val typeface = runCatching {
            val folder = File(AndroidRuntime.context.cacheDir, "cocoatouch-fonts")
            folder.mkdirs()
            val file = File(folder, entry.path.substringAfterLast('/'))
            if (!file.exists() || file.length() != bytes.size.toLong()) {
                file.writeBytes(bytes)
            }
            Typeface.createFromFile(file)
        }.getOrNull() ?: return null
        typefaces[entry.path] = typeface
        return typeface
    }

    @Synchronized
    private fun index(): Map<String, Entry> {
        entries?.let { return it }
        val found = HashMap<String, Entry>()
        for (path in Bundle.main.paths) {
            val lower = path.lowercase()
            if (!lower.startsWith("fonts/") || !(lower.endsWith(".ttf") || lower.endsWith(".otf"))) {
                continue
            }
            val bytes = AssetCatalog.read(path) ?: continue
            val names = runCatching { names(bytes) }.getOrNull() ?: mapOf()
            val postScript = names[6] ?: path.substringAfterLast('/').substringBeforeLast('.')
            val family = names[16] ?: names[1] ?: postScript
            val entry = Entry(path, postScript, family)
            found.putIfAbsent(postScript.lowercase(), entry)
            names[4]?.let { found.putIfAbsent(it.lowercase(), entry) }
        }
        entries = found
        return found
    }

    // The strings of an OpenType 'name' table by name id, preferring Windows English ones.
    private fun names(bytes: ByteArray): Map<Int, String> {
        val buffer = ByteBuffer.wrap(bytes)
        val tableCount = buffer.getShort(4).toInt() and 0xFFFF
        var tableOffset = -1
        for (index in 0 until tableCount) {
            val record = 12 + index * 16
            val tag = String(bytes, record, 4, Charsets.US_ASCII)
            if (tag == "name") {
                tableOffset = buffer.getInt(record + 8)
                break
            }
        }
        if (tableOffset < 0) {
            return mapOf()
        }
        val count = buffer.getShort(tableOffset + 2).toInt() and 0xFFFF
        val storage = tableOffset + (buffer.getShort(tableOffset + 4).toInt() and 0xFFFF)
        val result = HashMap<Int, String>()
        val ranks = HashMap<Int, Int>()
        for (index in 0 until count) {
            val record = tableOffset + 6 + index * 12
            val platform = buffer.getShort(record).toInt() and 0xFFFF
            val language = buffer.getShort(record + 4).toInt() and 0xFFFF
            val nameId = buffer.getShort(record + 6).toInt() and 0xFFFF
            val length = buffer.getShort(record + 8).toInt() and 0xFFFF
            val offset = buffer.getShort(record + 10).toInt() and 0xFFFF
            val rank = when {
                platform == 3 && language == 0x409 -> 3
                platform == 3 -> 2
                platform == 1 -> 1
                else -> 0
            }
            if ((ranks[nameId] ?: -1) >= rank || storage + offset + length > bytes.size) {
                continue
            }
            val charset = if (platform == 3 || platform == 0) Charsets.UTF_16BE else Charsets.ISO_8859_1
            result[nameId] = String(bytes, storage + offset, length, charset)
            ranks[nameId] = rank
        }
        return result
    }
}
