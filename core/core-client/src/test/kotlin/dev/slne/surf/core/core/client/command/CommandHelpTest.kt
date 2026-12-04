package dev.slne.surf.core.core.client.command

import dev.slne.surf.core.core.client.chat.command.ChatCommands
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CommandHelpTest {

    @Test
    fun `clicking a help line suggests the command up to its first argument`() {
        assertEquals("/friend add ", CommandHelp.suggestionOf("/friend add <spieler>"))
        assertEquals("/friend list ", CommandHelp.suggestionOf("/friend list [seite]"))
        assertEquals("/clan leave", CommandHelp.suggestionOf("/clan leave"))
    }

    @Test
    fun `admin usage joins root, feature, action and arguments`() {
        val help = AdminActionHelp("enqueue", "<spieler> [server]", "", "surf.core.admin.queue.enqueue")
        assertEquals("/surfcore queue enqueue <spieler> [server]", help.usage("surfcore", "queue"))

        val noArguments = AdminActionHelp("reload", "", "", "surf.core.admin.queue.reload")
        assertEquals("/surfcorevelocity queue reload", noArguments.usage("surfcorevelocity", "queue"))
    }

    @Test
    fun `toggle accepts english words only`() {
        assertEquals(true, Toggle.parse("on"))
        assertEquals(false, Toggle.parse("OFF"))
        assertEquals(null, Toggle.parse("an"))
        assertEquals(null, Toggle.parse("aus"))
        assertEquals(null, Toggle.parse("maybe"))
        // Only the documented values, no synonyms.
        assertEquals(null, Toggle.parse("true"))
        assertEquals(null, Toggle.parse("enable"))
        assertEquals(null, Toggle.parse("disable"))
    }

    @Test
    fun `a lookup query string is split into its filters`() {
        val query = ChatCommands.parseLookupQuery("--sender Notch --message \"Hallo Welt\" --range 1d")

        assertEquals("Notch", query["--sender"])
        assertEquals("\"Hallo Welt\"", query["--message"])
        assertEquals("1d", query["--range"])
        assertTrue(ChatCommands.lookupFilterKeys.containsAll(query.keys))
    }
}
