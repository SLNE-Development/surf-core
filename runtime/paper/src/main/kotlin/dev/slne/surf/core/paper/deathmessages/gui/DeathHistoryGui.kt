package dev.slne.surf.core.paper.deathmessages.gui

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.paper.builder.buildItem
import dev.slne.surf.api.paper.builder.displayName
import dev.slne.surf.api.paper.builder.lore
import dev.slne.surf.api.paper.extensions.server
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.formatDateTime
import dev.slne.surf.core.paper.deathmessages.database.Death
import me.devnatan.inventoryframework.View
import me.devnatan.inventoryframework.ViewConfigBuilder
import me.devnatan.inventoryframework.context.OpenContext
import me.devnatan.inventoryframework.context.RenderContext
import me.devnatan.inventoryframework.state.State
import org.bukkit.Material
import org.bukkit.inventory.ItemStack

/** The inventory a player had when they died (`/death inventory`), in the viewer's language. */
object DeathHistoryView : View() {
    private val deathState: State<Death> = initialState("death")

    /**
     * Layout Overview:
     *
     * A = Armor & Offhand slots Order: [39, 38, 37, 36, 40]
     * M = Main inventory (slots 9–35)
     * H = Hotbar (slots 0–8)
     * P = Placeholder (non-interactive)
     * C = Close button (closes the inventory)
     * I = Info item (death information)
     * Total size: 6 rows (6 × 9 = 54 slots)
     **/
    override fun onInit(config: ViewConfigBuilder) {
        config
            .size(6)
            .layout(
                "AAAAAPPCI",
                "MMMMMMMMM",
                "MMMMMMMMM",
                "MMMMMMMMM",
                "PPPPPPPPP",
                "HHHHHHHHH"
            )
            .cancelInteractions()
    }

    override fun onOpen(open: OpenContext) {
        val death = deathState.get(open)
        val language = SurfTranslations.language(open.player.uniqueId)

        open.modifyConfig().title(
            SurfTranslations.translate(
                language, "deathmessages.gui.title",
                "player" to death.playerName(),
                "date" to death.diedAt.formatDateTime(language),
            )
        )
    }

    override fun onFirstRender(render: RenderContext) {
        val death = deathState.get(render)
        val language = SurfTranslations.language(render.player.uniqueId)
        val inv = death.deathInventory

        val armorItems = listOf(39, 38, 37, 36, 40)
        var armorIdx = 0
        render.layoutSlot('A').onRender { slot ->
            val invIndex = armorItems.getOrNull(armorIdx++) ?: return@onRender
            slot.item = inv.getOrNull(invIndex)
        }

        var mainIdx = 9
        render.layoutSlot('M').onRender { slot ->
            slot.item = inv.getOrNull(mainIdx++)
        }

        var hotbarIdx = 0
        render.layoutSlot('H').onRender { slot ->
            slot.item = inv.getOrNull(hotbarIdx++)
        }

        render.layoutSlot('P', buildItem(Material.GRAY_STAINED_GLASS_PANE) {
            displayName(SurfTranslations.translate(language, "deathmessages.gui.placeholder"))
        })

        render.layoutSlot('C', buildItem(Material.IRON_DOOR) {
            displayName(SurfTranslations.translate(language, "deathmessages.gui.close"))
        }).onClick { click -> click.closeForPlayer() }

        render.layoutSlot('I', death.buildInfoItem(language))
    }

    private fun Death.playerName(): String = server.getOfflinePlayer(playerUuid).name ?: playerUuid.toString()

    private fun Death.buildInfoItem(language: String): ItemStack {
        fun line(key: String, vararg placeholders: Pair<String, Any?>) =
            SurfTranslations.translate(language, "deathmessages.gui.$key", *placeholders)

        return buildItem(Material.REPEATING_COMMAND_BLOCK) {
            displayName(line("info-title"))

            lore(
                line("info-player", "player" to playerName()),
                line("info-time", "time" to diedAt.formatDateTime(language)),
                line("info-coordinates", "coordinates" to "${location.blockX}, ${location.blockY}, ${location.blockZ}"),
                line("info-reason", "reason" to (reason?.colorIfAbsent(Colors.VARIABLE_VALUE) ?: line("info-reason-none"))),
                line("info-keep-inventory", "value" to SurfTranslations.translator.raw(
                    if (isKeepInventory) "deathmessages.gui.yes" else "deathmessages.gui.no", language
                )),
                line("info-uuid", "uuid" to deathUuid.toString()),
            )
        }
    }
}
