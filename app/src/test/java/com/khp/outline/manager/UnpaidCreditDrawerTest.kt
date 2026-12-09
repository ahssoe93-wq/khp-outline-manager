package com.khp.outline.manager

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.0.10: the drawer row and the dedicated screen title both read
 * "Credit ( Unpaid yet )" — singular "Credit", parentheses with spaces,
 * "Unpaid" capital U, "yet" lowercase — in BOTH locales (the label stays
 * in English in the Myanmar file too).
 */
class UnpaidCreditDrawerTest {

    private fun stringsFile(locale: String): File {
        val candidates = listOf(
            File("src/main/res/values$locale/strings.xml"),
            File("app/src/main/res/values$locale/strings.xml"),
        )
        val found = candidates.firstOrNull { it.exists() }
        assertTrue("strings.xml not found for locale '$locale'", found != null)
        return found!!
    }

    private fun stringValue(file: File, name: String): String {
        val text = file.readText()
        val regex = Regex("""<string name="$name">(.*?)</string>""")
        val match = regex.find(text)
        assertTrue("string '$name' missing in ${file.path}", match != null)
        return match!!.groupValues[1]
    }

    @Test
    fun `credits_unpaid_yet label is exact in both locales`() {
        val expected = "Credit ( Unpaid yet )"
        assertEquals(expected, stringValue(stringsFile(""), "credits_unpaid_yet"))
        assertEquals(expected, stringValue(stringsFile("-my"), "credits_unpaid_yet"))
    }
}
