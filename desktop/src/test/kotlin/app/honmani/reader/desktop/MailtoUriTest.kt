package app.honmani.reader.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MailtoUriTest {
    @Test
    fun theTextCannotAddFieldsOfItsOwn() {
        val uri = DesktopPlatformActions.mailtoUri("a@example.org", "An answer", "猫 & 犬\n&bcc=b@example.org")

        assertEquals("mailto", uri.scheme)
        assertFalse(uri.toString(), "&bcc" in uri.toString())
        assertEquals("a@example.org?subject=An answer&body=猫 & 犬\r\n&bcc=b@example.org", uri.schemeSpecificPart)
        assertEquals(1, uri.rawSchemeSpecificPart.count { it == '&' })
    }
}
