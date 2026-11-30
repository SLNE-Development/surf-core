package dev.slne.surf.core.core.common.commandcontrol.utils

val String.commandLabel: String
    get()  {
        val parts = split(" ")
            .dropLastWhile { it.isEmpty() }
            .toTypedArray()

        if(parts[0].startsWith("/")) {
            parts[0] = parts[0].substring(1)
        }

        return parts[0].lowercase()
    }