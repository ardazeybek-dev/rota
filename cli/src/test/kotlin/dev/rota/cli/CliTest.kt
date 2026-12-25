package dev.rota.cli

import com.github.ajalt.clikt.testing.test
import com.github.ajalt.clikt.core.subcommands
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CliTest {
    private fun cli() = RotaCli().subcommands(Solve(), Check(), Init(), Bench())

    // Clikt's test() splits like a shell, so Windows backslashes need to become slashes.
    private val java.nio.file.Path.arg get() = toString().replace('\\', '/')

    @Test
    fun initThenSolve() {
        val dir = Files.createTempDirectory("rota")
        val file = dir.resolve("flat.rota")
        assertEquals(0, cli().test("init flat -o ${file.arg}").statusCode)
        val r = cli().test("solve ${file.arg} --no-color --ics ${dir.resolve("ics").arg}")
        assertEquals(0, r.statusCode, r.stderr)
        assertTrue(r.stdout.contains("fully staffed"))
        assertTrue(Files.list(dir.resolve("ics")).count() >= 3)
    }

    @Test
    fun everyPersonGetsTheirOwnCalendar() {
        val dir = Files.createTempDirectory("rota")
        val file = dir.resolve("a.rota")
        val names = listOf("Öz", "Üz", "\"A B\"", "A_B")
        Files.writeString(file, "period 2026-11\nshift a daily 9-17\n" + names.joinToString("\n") { "person $it" })
        val r = cli().test("solve ${file.arg} --no-color --ics ${dir.resolve("ics").arg}")
        assertEquals(0, r.statusCode, r.stderr)
        assertEquals(4, Files.list(dir.resolve("ics")).count(), r.stderr)
    }

    @Test
    fun unfilledRotaExitsWithTwo() {
        val file = Files.createTempFile("holiday", ".rota")
        cli().test("init impossible -o ${file.arg} --force")
        val r = cli().test("solve ${file.arg} --no-color")
        assertEquals(2, r.statusCode)
        assertTrue(r.stdout.contains("Unfilled shifts"))
    }

    @Test
    fun readsOlderEncodings() {
        val text = "person Ayşe\nperson Işık\n"
        val turkish = java.nio.charset.Charset.forName("windows-1254")
        assertEquals(text, decode(text.toByteArray()))
        assertEquals(text, decode(text.toByteArray(turkish), legacy = turkish))
        assertEquals(text, decode(text.toByteArray(Charsets.UTF_16)))
        assertEquals(text, decode(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + text.toByteArray(Charsets.UTF_16LE)))
    }

    @Test
    fun fileProblemsAreMessages() {
        val dir = Files.createTempDirectory("rota")
        val missing = cli().test("check ${dir.arg}/nothing.rota")
        assertEquals(1, missing.statusCode)
        assertTrue(missing.stderr.contains("no such file"), missing.stderr)
        val folder = cli().test("solve ${dir.arg}")
        assertEquals(1, folder.statusCode)
        assertTrue(folder.stderr.contains("is a folder"), folder.stderr)
        assertEquals(1, cli().test("init -o ${dir.arg} --force").statusCode)
    }

    @Test
    fun aRotaThatIsTooLargeIsAMessage() {
        val file = Files.createTempFile("large", ".rota")
        Files.writeString(file, "period 2026-11\nshift a daily 9-17 needs 1000000\nperson Ana\n")
        val r = cli().test("solve ${file.arg}")
        assertEquals(1, r.statusCode)
        assertTrue(r.stderr.contains("the limit is"), r.stderr)
    }

    @Test
    fun benchChecksItsNumbers() {
        assertEquals(0, cli().test("bench --people 5 --weeks 1 --runs 1").statusCode)
        for (args in listOf("--people 0", "--weeks 0", "--weeks 157", "--runs 0")) {
            val r = cli().test("bench $args")
            assertEquals(1, r.statusCode, args)
            assertTrue(r.stderr.contains(args.substringBefore(' ')), r.stderr)
        }
    }

    @Test
    fun checkReportsErrorsWithCaret() {
        val file = Files.createTempFile("bad", ".rota")
        Files.writeString(file, "period 2026-11\nshift a daily 9-17\npersn Ana\n")
        val r = cli().test("check ${file.arg}")
        assertEquals(1, r.statusCode)
        assertTrue(r.stderr.contains("did you mean 'person'") && r.stderr.contains("^^^^^"), r.stderr)
    }
}
