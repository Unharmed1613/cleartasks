package eu.cleartasks.app.info

import org.junit.Assert.assertEquals
import org.junit.Test

class ThisAppTest {
    @Test
    fun `the website exists in every language of the app`() {
        val folders = listOf(
            "ar", "de", "en", "es", "fr", "hi", "id", "it", "nl", "pl", "pt-br", "ru", "sl", "tr", "uk", "zh-hans", "zh-hant",
        )
        assertEquals(folders, ThisApp.websiteLanguages.sorted())
    }
}
