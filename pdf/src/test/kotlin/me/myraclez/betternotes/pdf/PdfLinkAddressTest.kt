package me.myraclez.betternotes.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PdfLinkAddressTest {
    @Test
    fun onlyWebAndMailAddressesCanBeOpenedOrExported() {
        assertEquals("https://example.com/a?b=1", openablePdfAddress(" https://example.com/a?b=1 "))
        assertEquals("HTTP://EXAMPLE.COM", openablePdfAddress("HTTP://EXAMPLE.COM"))
        assertEquals("mailto:someone@example.com", openablePdfAddress("mailto:someone@example.com"))
        assertEquals("https://www.example.com", openablePdfAddress("www.example.com"))
        val refused =
            listOf(
                "javascript:alert(1)",
                "file:///sdcard/x.pdf",
                "intent://x#Intent;end",
                "content://x/y",
                "https:",
                "example.com",
                "https://a b",
                "www.example.com/a b",
                "https://example.com/a\u0000b",
                "",
            )
        for (address in refused) assertNull(openablePdfAddress(address))
    }
}
