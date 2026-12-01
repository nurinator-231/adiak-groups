package az.adiak.teammaker.mobile

import az.adiak.teammaker.mobile.data.Channels
import az.adiak.teammaker.mobile.data.Message
import az.adiak.teammaker.mobile.data.REACTION_PALETTE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Channel keys must match the web client byte for byte; the server builds them the same way. */
class ChatTest {

    @Test
    fun dmKeyIsSortedByUuid() {
        val a = "11111111-1111-1111-1111-111111111111"
        val b = "22222222-2222-2222-2222-222222222222"
        assertEquals("d:$a:$b", Channels.dm(a, b))
        assertEquals("d:$a:$b", Channels.dm(b, a))
    }

    @Test
    fun dmPeerReturnsTheOtherSide() {
        val a = "11111111-1111-1111-1111-111111111111"
        val b = "22222222-2222-2222-2222-222222222222"
        assertEquals(b, Channels.dmPeer(Channels.dm(a, b), a))
        assertEquals(a, Channels.dmPeer(Channels.dm(a, b), b))
        assertNull(Channels.dmPeer("g:3", a))
    }

    @Test
    fun groupKeysParseBackToTheId() {
        assertEquals("g:12", Channels.group(12))
        assertTrue(Channels.isGroup("g:12"))
        assertEquals(12L, Channels.groupId("g:12"))
        assertNull(Channels.groupId("all"))
        assertFalse(Channels.isGroup(Channels.ALL))
    }

    @Test
    fun messageKindsAreDerivedFromFileType() {
        val text = Message(id = 1, channel = Channels.ALL)
        assertFalse(text.hasFile)
        assertFalse(text.isSticker)

        val sticker = Message(id = 2, channel = Channels.ALL, filePath = "s/abc.webp", fileType = "sticker")
        assertTrue(sticker.isSticker)
        assertFalse(sticker.hasFile)

        val photo = Message(id = 3, channel = Channels.ALL, filePath = "uid/1.jpg", fileType = "image/jpeg")
        assertTrue(photo.isImage)
        assertTrue(photo.hasFile)
    }

    @Test
    fun reactionPaletteMatchesTheServerCheck() {
        assertEquals(listOf("\uD83D\uDC4D", "\u2764\uFE0F", "\uD83D\uDE02", "\uD83D\uDE2E", "\uD83D\uDE22", "\uD83D\uDE4F"), REACTION_PALETTE)
    }
}
