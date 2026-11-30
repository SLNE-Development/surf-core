package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.core.messages.adventure.showTitle
import dev.slne.surf.api.core.minimessage.miniMessage
import dev.slne.surf.api.paper.extensions.server
import dev.slne.surf.api.paper.util.forEachPlayer
import dev.slne.surf.core.paper.essentials.util.permission.EssentialsPermissionRegistry

fun broadcastCommand() = commandTree("broadcast") {
    withPermission(EssentialsPermissionRegistry.BROADCAST_COMAMND)
    literalArgument("chat") {
        greedyStringArgument("message") {
            anyExecutor { executor, args ->
                val message: String by args
                val component = miniMessage.deserialize(message)

                server.broadcast(component)

                executor.sendText {
                    appendSuccessPrefix()
                    success("Die Nachricht wurde an alle Spieler gesendet.")
                }
            }
        }
    }

    literalArgument("actionbar") {
        greedyStringArgument("message") {
            anyExecutor { executor, args ->
                val message: String by args
                val component = miniMessage.deserialize(message)

                forEachPlayer { it.sendActionBar(component) }

                executor.sendText {
                    appendSuccessPrefix()
                    success("Die Nachricht wurde an alle Spieler gesendet.")
                }
            }
        }
    }

    literalArgument("title") {
        textArgument("title") {
            textArgument("subtitle") {
                anyExecutor { executor, args ->
                    val title: String by args
                    val subtitle: String by args
                    val titleComponent = miniMessage.deserialize(title)
                    val subtitleComponent = miniMessage.deserialize(subtitle)

                    forEachPlayer {
                        it.showTitle {
                            title {
                                append(titleComponent)
                            }
                            subtitle {
                                append(subtitleComponent)
                            }

                            times {
                                fadeIn(20)
                                stay(60)
                                fadeOut(20)
                            }
                        }
                    }

                    executor.sendText {
                        appendSuccessPrefix()
                        success("Die Nachricht wurde an alle Spieler gesendet.")
                    }
                }
            }
        }
    }
}