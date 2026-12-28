package app.honmani.reader.data.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PrintedAmountTest {
    @Test
    fun whatWasReadIsPagesThenPaperbacks() {
        assertNull(PrintedAmount.of(0))
        assertNull(PrintedAmount.of(299))
        assertEquals(PrintedAmount.Pages(1), PrintedAmount.of(400))
        assertEquals(PrintedAmount.Pages(13), PrintedAmount.of(7_910))
        assertEquals(PrintedAmount.Pages(199), PrintedAmount.of(119_600))
        assertEquals(PrintedAmount.Books(10), PrintedAmount.of(119_999))
        assertEquals(PrintedAmount.Books(28), PrintedAmount.of(338_437))
    }
}
