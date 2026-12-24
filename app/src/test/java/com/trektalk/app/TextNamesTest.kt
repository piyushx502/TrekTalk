package com.trektalk.app

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/** In the finished app, all modules share their texts. Of two with the same name, only one is left. */
class TextNamesTest {
    private fun texts(file: File): List<Pair<String, String>> {
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
        val nodes = root.childNodes
        return (0 until nodes.length).mapNotNull { nodes.item(it) as? Element }
            .filter { it.tagName == "string" || it.tagName == "plurals" }
            .map { "${it.tagName} ${it.getAttribute("name")}" to it.textContent.trim() }
    }

    @Test
    fun `no module replaces a text of another one`() {
        val files = File("..").walk().onEnter { it.name != "build" && !it.name.startsWith(".") || it.path == ".." }
            .filter { it.path.replace('\\', '/').endsWith("src/main/res/values/strings.xml") }.toList()
        assertTrue("only ${files.size} files found", files.size >= 8)
        val replaced = files.flatMap(::texts).groupBy({ it.first }, { it.second }).filterValues { it.toSet().size > 1 }
        assertEquals(emptyMap<String, List<String>>(), replaced)
    }
}
