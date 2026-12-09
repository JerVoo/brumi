package app.brumi.server

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** The server's copy of the Germany outline must stay equal to the app's (core-model). */
class GermanyOutlineTest {
    private fun outline(file: File): List<String> =
        Regex("""(\d+\.\d+) to (\d+\.\d+)""").findAll(file.readText()).map { it.value }.toList() +
            Regex("""BORDER_MARGIN_METERS = ([\d_.]+)""").find(file.readText())!!.value

    @Test
    fun `same outline and margin as the app`() {
        val app = File("../core-model/src/main/kotlin/app/brumi/core/model/Germany.kt")
        val server = File("src/main/kotlin/app/brumi/server/Germany.kt")
        assertEquals(outline(app), outline(server))
    }
}
