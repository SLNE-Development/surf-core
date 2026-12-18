package dev.slne.surf.core.core.client.chat.service

import dev.slne.surf.core.api.settings.setting.DirectMessageSenders
import dev.slne.surf.core.api.settings.setting.SettingKeys
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.TestTranslations
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class DirectMessagePrivacyTest {
    @Test
    fun `everyone accepts every sender without asking for friends`() {
        assertNull(DirectMessagePrivacy.refusal(true, DirectMessageSenders.EVERYONE) { error("not asked") })
    }

    @Test
    fun `friends only accepts friends and refuses everyone else`() {
        assertNull(DirectMessagePrivacy.refusal(true, DirectMessageSenders.FRIENDS) { true })
        assertEquals(
            DirectMessageRefusal.FRIENDS_ONLY,
            DirectMessagePrivacy.refusal(true, DirectMessageSenders.FRIENDS) { false },
        )
    }

    @Test
    fun `friends only counts as everyone without friends lists`() {
        assertNull(DirectMessagePrivacy.refusal(true, DirectMessageSenders.FRIENDS) { null })
    }

    @Test
    fun `off refuses everyone, friends too`() {
        assertEquals(DirectMessageRefusal.DISABLED, DirectMessagePrivacy.refusal(false, DirectMessageSenders.EVERYONE) { true })
        assertEquals(DirectMessageRefusal.DISABLED, DirectMessagePrivacy.refusal(false, DirectMessageSenders.FRIENDS) { true })
    }

    @Test
    fun `the sender learns why`() {
        TestTranslations.load()

        fun plain(key: String, language: String) = SurfTranslations.translator.raw(key, language)

        assertEquals(
            "Der Spieler akzeptiert keine Direktnachrichten.",
            plain(DirectMessageRefusal.DISABLED.messageKey, "de").substringAfter("<error>").substringBefore("</error>"),
        )
        assertEquals(
            "Der Spieler akzeptiert nur Direktnachrichten von Freunden.",
            plain(DirectMessageRefusal.FRIENDS_ONLY.messageKey, "de").substringAfter("<error>").substringBefore("</error>"),
        )
        assertEquals(
            "The player only accepts direct messages from friends.",
            plain(DirectMessageRefusal.FRIENDS_ONLY.messageKey, "en").substringAfter("<error>").substringBefore("</error>"),
        )
    }

    @Test
    fun `senders default to everyone and unknown values read as everyone`() {
        val key = SettingKeys.DIRECT_MESSAGE_SENDERS
        assertEquals(DirectMessageSenders.EVERYONE, key.defaultValue)
        assertEquals(DirectMessageSenders.FRIENDS, key.deserialize("friends"))
        assertEquals(DirectMessageSenders.EVERYONE, key.deserialize("true"))
        assertEquals("chat:direct-message-senders", key.name)
    }

    @Test
    fun `the existing on-off setting keeps its name, type and default`() {
        val key = SettingKeys.DIRECT_MESSAGES
        assertEquals("chat:direct-messages", key.name)
        assertEquals(true, key.defaultValue)
        assertEquals("false", key.serialize(false))
    }
}
