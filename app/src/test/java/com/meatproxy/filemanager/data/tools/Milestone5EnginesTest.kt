package com.meatproxy.filemanager.data.tools

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class Milestone5EnginesTest {

    @Test
    fun contentSearch_findsPlainAndRegexMatchesWithLineNumbers() = runTest {
        val dir = createTempDirectory("search_test").toFile()
        try {
            File(dir, "App.kt").writeText(
                """
                package demo
                fun main() {
                    val userId = 4201
                    println("Hello World")
                }
                """.trimIndent()
            )
            File(dir, "config.json").writeText("""{"port": 8080, "host": "localhost"}""")

            val plain = ContentSearchEngine.searchContents(
                context = null,
                rootDir = dir,
                query = "localhost",
                useRegex = false,
                includePdfs = false
            ).toList()
            assertEquals(1, plain.size)
            assertEquals("config.json", plain.first().fileName)
            assertEquals(1, plain.first().lineNumber)

            val regex = ContentSearchEngine.searchContents(
                context = null,
                rootDir = dir,
                query = "userId\\s*=\\s*\\d{4}",
                useRegex = true,
                includePdfs = false
            ).toList()
            assertEquals(1, regex.size)
            assertEquals("App.kt", regex.first().fileName)
            assertEquals(3, regex.first().lineNumber)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun hexReader_pagesArbitraryRowsAccurately() {
        val dir = createTempDirectory("hex_test").toFile()
        try {
            val data = ByteArray(40) { idx -> (0x41 + (idx % 26)).toByte() } // 'A'..'Z'
            val f = File(dir, "sample.bin").apply { writeBytes(data) }

            assertEquals(3L, HexReader.totalRows(f.length()))
            val row0 = HexReader.readRow(f, 0L)
            assertEquals("00000000", row0.offsetHex)
            assertTrue(row0.hexBytes.startsWith("41 42 43 44"))
            assertEquals("ABCDEFGHIJKLMNOP", row0.ascii)

            val row2 = HexReader.readRow(f, 2L)
            assertEquals("00000020", row2.offsetHex)
            assertEquals("GHIJKLMN", row2.ascii.trimEnd())
        } finally {
            dir.deleteRecursively()
        }
    }
}
