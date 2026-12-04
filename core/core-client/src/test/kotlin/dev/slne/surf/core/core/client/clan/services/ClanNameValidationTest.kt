package dev.slne.surf.core.core.client.clan.services

import dev.slne.surf.core.api.clan.clan.Clan
import dev.slne.surf.core.api.clan.clan.ClanValidationResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ClanNameValidationTest {
    private val tagOutOfRange = ClanValidationResult.TagOutOfRange(Clan.MIN_TAG_LENGTH, Clan.MAX_TAG_LENGTH)

    @Test
    fun `a valid name and tag pass`() {
        assertEquals(ClanValidationResult.Valid, validateClanName("Wolves", "wlf"))
    }

    @Test
    fun `the tag length is checked as stored, after uppercasing`() {
        // "ß" is stored as "SS": four characters typed, seven stored.
        assertEquals(tagOutOfRange, validateClanName("Wolves", "aßßß"))
        assertEquals(ClanValidationResult.Valid, validateClanName("Wolves", "moß"))
    }

    @Test
    fun `surrounding spaces of the tag do not count`() {
        assertEquals(ClanValidationResult.Valid, validateClanName("Wolves", " wlf "))
    }

    @Test
    fun `a prohibited tag is rejected in any case`() {
        assertEquals(ClanValidationResult.TagViolation, validateClanName("Wolves", "nazi"))
    }

    @Test
    fun `invalid tag characters are reported`() {
        assertTrue(validateClanName("Wolves", "w-f") is ClanValidationResult.InvalidTagCharacters)
    }
}
