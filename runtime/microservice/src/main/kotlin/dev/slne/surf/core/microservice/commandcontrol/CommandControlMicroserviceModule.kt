package dev.slne.surf.core.microservice.commandcontrol

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.common.change.ChangeTypes
import dev.slne.surf.core.core.common.change.Changes
import dev.slne.surf.core.core.common.config.ConfigScope
import dev.slne.surf.core.core.common.commandcontrol.CommandControlDefaults
import dev.slne.surf.core.core.common.commandcontrol.rpc.CommandControlRpcService
import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.core.microservice.MicroserviceModule
import dev.slne.surf.core.microservice.commandcontrol.repository.CommandControlRepository
import dev.slne.surf.core.microservice.commandcontrol.rpc.CommandControlRpcServiceImpl
import dev.slne.surf.core.microservice.commandcontrol.table.CommandControlGroupsTable
import dev.slne.surf.core.microservice.createSchemaWithTables
import dev.slne.surf.core.microservice.error.registerReportedRpcService
import dev.slne.surf.rabbitmq.api.ServerRabbitMQApi

/**
 * The commandcontrol groups (docs/commandcontrol.md): table `command_control_groups` in surf-core's
 * schema, seeded with [CommandControlDefaults], served to the Paper servers and announced as
 * `commandcontrol` changes on the change bus.
 */
object CommandControlMicroserviceModule : MicroserviceModule {
    private val log = logger()

    /** The default groups seeding inserted or refreshed on this start; announced in [start]. */
    private var seeded: List<String> = emptyList()

    override suspend fun createTables() {
        createSchemaWithTables(CoreSchemas.core, CommandControlGroupsTable)
        seeded = CommandControlRepository.seed(CommandControlDefaults.groups)
        if (seeded.isNotEmpty()) {
            log.atInfo().log("Seeded commandcontrol default groups: %s", seeded)
        }
    }

    override fun registerRpcServices(rabbit: ServerRabbitMQApi) {
        rabbit.registerReportedRpcService<CommandControlRpcService>(CommandControlRpcServiceImpl)
    }

    /** [createTables] runs before the change bus connects, so the seeded groups are announced here. */
    override suspend fun start() {
        // the defaults are global groups
        if (seeded.isNotEmpty()) Changes.publish(ChangeTypes.commandControl(ConfigScope.Global.key, seeded))
        seeded = emptyList()
    }
}
