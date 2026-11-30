package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.entitySelectorArgumentManyPlayers

fun attributeCommand() = commandTree("attribute") {
    entitySelectorArgumentManyPlayers("players") {
        //TODO: Implement attribute command
    }
}