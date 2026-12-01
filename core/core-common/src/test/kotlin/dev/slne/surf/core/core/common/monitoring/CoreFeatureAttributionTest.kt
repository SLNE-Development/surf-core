package dev.slne.surf.core.core.common.monitoring

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class CoreFeatureAttributionTest {
    @Test
    fun `features come from the surf-core package`() {
        val featureOf = CoreFeatureAttribution::featureOf
        assertEquals("chat", featureOf("dev.slne.surf.core.paper.chat.ChatListener"))
        assertEquals("core", featureOf("dev.slne.surf.core.paper.core.PaperCoreBootstrap"))
        assertEquals("player", featureOf("dev.slne.surf.core.velocity.player.ConnectionListener"))
        assertEquals("clan", featureOf("dev.slne.surf.core.core.common.clan.rpc.ClanRpc"))
        assertEquals("tab", featureOf("dev.slne.surf.core.core.client.tab.service.TabService"))
        assertEquals("friends", featureOf("dev.slne.surf.core.microservice.friends.FriendsModule"))
        assertEquals("command", featureOf("dev.slne.surf.core.api.paper.command.argument.Arg"))
        assertEquals("player", featureOf("dev.slne.surf.core.api.player.SurfPlayer"))
        assertNull(featureOf("dev.slne.surf.core.paper.SurfCorePaperPlugin"))
        assertNull(featureOf("dev.slne.surf.core.core.client.ClientCoreInstance"))
        assertNull(featureOf("dev.slne.surf.core.libs.sentry.Sentry"))
        assertNull(featureOf("com.example.dummy.chat.Chat"))
    }
}
