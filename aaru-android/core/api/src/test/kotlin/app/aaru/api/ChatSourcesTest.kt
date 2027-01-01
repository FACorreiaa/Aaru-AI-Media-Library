package app.aaru.api

import app.aaru.api.generated.models.ChatSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChatSourcesTest {
    private fun source(url: String) = ChatSource(url, "A page")

    @Test
    fun `a web page is linked, and named by its site`() {
        val page = source("https://www.example.com/dune-part-three?a=1")
        assertEquals("https://www.example.com/dune-part-three?a=1", page.link.toString())
        assertEquals("example.com", page.site)
        assertEquals("news.example.org", source("http://news.example.org").site)
    }

    @Test
    fun `nothing else is a link`() {
        val programs = listOf("javascript:alert(1)", "intent://scan/#Intent;end", "file:///etc/hosts", "tel:1")
        (programs + "https://" + "").forEach { assertNull(it, source(it).link) }
        assertEquals("", source("tel:1").site)
    }
}
