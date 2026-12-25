package dev.rota.cli

import com.github.ajalt.clikt.core.CliktError
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.file.AccessDeniedException
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import kotlin.io.path.isDirectory
import kotlin.io.path.readBytes

internal fun readSource(file: String): String = decode(
    if (file == "-") {
        System.`in`.readBytes()
    } else {
        orFail(file) {
            val path = Path.of(file)
            if (path.isDirectory()) throw CliktError("$file is a folder, expected a rota file")
            path.readBytes()
        }
    },
)

/** Runs file access and turns the usual failures into one-line messages. */
internal fun <T> orFail(file: String, action: () -> T): T = try {
    action()
} catch (e: NoSuchFileException) {
    throw CliktError("$file: no such file or folder")
} catch (e: AccessDeniedException) {
    throw CliktError("$file: access denied")
} catch (e: IOException) {
    throw CliktError("$file: ${e.message}")
}

/** Reads UTF-8, UTF-16 with a byte order mark, and files in the system's older single-byte encoding. */
internal fun decode(bytes: ByteArray, legacy: Charset = systemLegacyCharset()): String {
    fun startsWith(a: Int, b: Int) = bytes.size >= 2 && bytes[0] == a.toByte() && bytes[1] == b.toByte()
    if (startsWith(0xFF, 0xFE) || startsWith(0xFE, 0xFF)) return bytes.toString(Charsets.UTF_16)
    return try {
        Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
    } catch (e: CharacterCodingException) {
        bytes.toString(legacy)
    }
}

private fun systemLegacyCharset(): Charset {
    val native = System.getProperty("native.encoding")?.let { runCatching { Charset.forName(it) }.getOrNull() }
    return if (native == null || native == Charsets.UTF_8) Charset.forName("windows-1252") else native
}
