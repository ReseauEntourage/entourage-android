package social.entourage.android.events.details.feed

import org.junit.Assert.assertEquals
import org.junit.Test

class RegistrationWordingTest {

    @Test
    fun female_isFeminine() {
        assertEquals(RegistrationWording.FEMININE, registrationWordingFor("female"))
    }

    @Test
    fun male_isMasculine() {
        assertEquals(RegistrationWording.MASCULINE, registrationWordingFor("male"))
    }

    @Test
    fun secret_keepsTheNeutralForm() {
        assertEquals(RegistrationWording.NEUTRAL, registrationWordingFor("secret"))
    }

    @Test
    fun nullEmptyOrUnknown_keepTheNeutralForm() {
        assertEquals(RegistrationWording.NEUTRAL, registrationWordingFor(null))
        assertEquals(RegistrationWording.NEUTRAL, registrationWordingFor(""))
        assertEquals(RegistrationWording.NEUTRAL, registrationWordingFor("other"))
    }
}
