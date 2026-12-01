package az.adiak.teammaker.mobile.i18n

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class I18nTest {

    @After
    fun reset() {
        I18n.lang = Lang.Az
    }

    @Test
    fun azerbaijaniIsTheDefault() {
        assertEquals(Lang.Az, I18n.lang)
    }

    @Test
    fun knownKeysComeFromTheWebDictionary() {
        I18n.lang = Lang.Az
        assertEquals("Qruplar", I18n.t("Groups"))
        assertEquals("Xal", I18n.t("Points"))
        assertTrue(I18n.known("Groups"))
    }

    @Test
    fun placeholdersAreFilled() {
        I18n.lang = Lang.Az
        assertEquals("Xoş gəlmisiniz, Ayan", I18n.t("Welcome, {name}", "name" to "Ayan"))
    }

    @Test
    fun englishFallsBackToTheKey() {
        I18n.lang = Lang.En
        assertEquals("Groups", I18n.t("Groups"))
    }

    @Test
    fun unknownKeysFallBackToTheKey() {
        I18n.lang = Lang.Az
        assertEquals("Some future string", I18n.t("Some future string"))
    }
}
