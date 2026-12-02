package dev.slne.surf.core.paper.essentials.command.argument

import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.StringArgument
import dev.slne.surf.core.paper.essentials.util.time.parseSignedTimeTicks

/**
 * A `minecraft:time` value that may be negative (vanilla `TimeArgument.time(Integer.MIN_VALUE)` of
 * `/time add`), in ticks. CommandAPI's `TimeArgument` only accepts values ≥ 0.
 */
class SignedTimeArgument(nodeName: String) :
    CustomArgument<Int, String>(StringArgument(nodeName), { info ->
        parseSignedTimeTicks(info.input())
            ?: throw translatedArgumentError(info.sender, "essentials.argument.invalid-signed-time")
    })
