package social.entourage.android.tools.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneDigitsTest {

    @Test
    fun arabicIndicDigits_becomeAsciiDigits() {
        assertEquals("0612345678", "٠٦١٢٣٤٥٦٧٨".toAsciiDigits())
    }

    @Test
    fun persianDigits_becomeAsciiDigits() {
        assertEquals("0612345678", "۰۶۱۲۳۴۵۶۷۸".toAsciiDigits())
    }

    @Test
    fun asciiNumber_andSeparators_areUnchanged() {
        assertEquals("+33 6 12-34-56-78", "+33 6 12-34-56-78".toAsciiDigits())
    }

    @Test
    fun mixedDigits_areAllConverted() {
        assertEquals("+33612345678", "+٣٣6١٢345٦٧8".toAsciiDigits())
    }
}
