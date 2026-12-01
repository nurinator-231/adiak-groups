package az.adiak.teammaker.mobile

import az.adiak.teammaker.mobile.data.Note
import az.adiak.teammaker.mobile.data.noteText
import az.adiak.teammaker.mobile.data.noteTextKeys
import az.adiak.teammaker.mobile.i18n.I18n
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotesTest {

    @Test
    fun `every note sentence exists in the dictionary`() {
        val missing = noteTextKeys.filterNot { I18n.known(it) }
        assertTrue("missing note sentences: $missing", missing.isEmpty())
    }

    @Test
    fun `placeholders are filled from params`() {
        val note = Note(
            id = 1,
            kind = "points.add",
            params = JsonObject(
                mapOf(
                    "n" to JsonPrimitive(5),
                    "total" to JsonPrimitive(42),
                ),
            ),
        )
        val text = noteText(note)
        assertEquals("+5 xal!", text.title)
        assertEquals("Ümumi xalınız indi 42", text.body)
    }

    @Test
    fun `unknown kinds fall back to the raw kind`() {
        val text = noteText(Note(kind = "custom.kind"))
        assertEquals("custom.kind", text.title)
        assertEquals("", text.body)
    }
}
