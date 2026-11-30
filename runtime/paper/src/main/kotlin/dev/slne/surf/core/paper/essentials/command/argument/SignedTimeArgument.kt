package dev.slne.surf.core.paper.essentials.command.argument

import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.StringArgument
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.paper.essentials.util.time.parseSignedTimeTicks

/**
 * A `minecraft:time` value that may be negative (vanilla `TimeArgument.time(Integer.MIN_VALUE)` of
 * `/time add`), in ticks. CommandAPI's `TimeArgument` only accepts values ≥ 0.
 */
class SignedTimeArgument(nodeName: String) :
    CustomArgument<Int, String>(StringArgument(nodeName), { info ->
        parseSignedTimeTicks(info.input())
            ?: throw CustomArgumentException.fromAdventureComponent {
                buildText {
                    appendErrorPrefix()
                    error("Ungültige Zeitangabe. Erlaubt sind z.B. ")
                    variableValue("100")
                    error(", ")
                    variableValue("-5s")
                    error(" oder ")
                    variableValue("0.5d")
                    error(".")
                }
            }
    })
