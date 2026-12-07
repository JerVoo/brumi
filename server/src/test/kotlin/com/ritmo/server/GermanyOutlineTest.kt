package com.ritmo.server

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
        val app = File("../core-model/src/main/kotlin/com/ritmo/core/model/Germany.kt")
        val server = File("src/main/kotlin/com/ritmo/server/Germany.kt")
        assertEquals(outline(app), outline(server))
    }
}
