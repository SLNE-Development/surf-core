package dev.slne.surf.core.minestom.command

import dev.slne.surf.core.core.common.error.SurfErrorReporter
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * The scope command arguments resolve their values on, so the lookup can run while the command is
 * being parsed. Failures are reported (error reporting) and logged with their code.
 */
internal val commandArgumentScope = CoroutineScope(
    SupervisorJob() +
            Dispatchers.Default +
            CoroutineName("CommandArguments") +
            SurfErrorReporter.coroutineHandler("command")
)
