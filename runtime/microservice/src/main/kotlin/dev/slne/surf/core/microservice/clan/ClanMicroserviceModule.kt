package dev.slne.surf.core.microservice.clan

import dev.slne.surf.core.core.common.clan.rpc.ClanInviteRpcService
import dev.slne.surf.core.core.common.clan.rpc.ClanMemberRpcService
import dev.slne.surf.core.core.common.clan.rpc.ClanRpcService
import dev.slne.surf.core.microservice.PlayerMicroserviceModule
import dev.slne.surf.core.microservice.PlayerSchemas
import dev.slne.surf.core.microservice.clan.db.migration.migrateClanInviteOptOuts
import dev.slne.surf.core.microservice.clan.db.migration.migrateLegacyClanUuidColumns
import dev.slne.surf.core.microservice.clan.db.table.ClanInvitesTable
import dev.slne.surf.core.microservice.clan.db.table.ClanMembersTable
import dev.slne.surf.core.microservice.clan.db.table.ClanPlayerTable
import dev.slne.surf.core.microservice.clan.db.table.ClansTable
import dev.slne.surf.core.microservice.clan.rpc.ClanInviteRpcServiceImpl
import dev.slne.surf.core.microservice.clan.rpc.ClanMemberRpcServiceImpl
import dev.slne.surf.core.microservice.clan.rpc.ClanRpcServiceImpl
import dev.slne.surf.core.microservice.createSchemaWithTables
import dev.slne.surf.core.microservice.error.registerReportedRpcService
import dev.slne.surf.rabbitmq.api.ServerRabbitMQApi

object ClanMicroserviceModule : PlayerMicroserviceModule {
    override suspend fun createTables() {
        createSchemaWithTables(
            PlayerSchemas.clan,
            ClansTable,
            ClanMembersTable,
            ClanPlayerTable,
            ClanInvitesTable
        )
        migrateLegacyClanUuidColumns()
        // The settings tables already exist: SettingsMicroserviceModule creates them first.
        migrateClanInviteOptOuts()
    }

    override fun registerRpcServices(rabbit: ServerRabbitMQApi) {
        rabbit.registerReportedRpcService<ClanRpcService>(ClanRpcServiceImpl)
        rabbit.registerReportedRpcService<ClanInviteRpcService>(ClanInviteRpcServiceImpl)
        rabbit.registerReportedRpcService<ClanMemberRpcService>(ClanMemberRpcServiceImpl)
    }
}
