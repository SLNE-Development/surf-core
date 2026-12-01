package dev.slne.surf.core.core.client.clan.rpc

import dev.slne.surf.core.core.common.monitoring.timed
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.common.clan.rpc.ClanInviteRpcService
import dev.slne.surf.core.core.common.clan.rpc.ClanMemberRpcService
import dev.slne.surf.core.core.common.clan.rpc.ClanRpcService

val clanRpcService by lazy { SurfCoreClient.rabbitApi.createRpcService<ClanRpcService>().timed() }
val clanInviteRpcService by lazy { SurfCoreClient.rabbitApi.createRpcService<ClanInviteRpcService>().timed() }
val clanMemberRpcService by lazy { SurfCoreClient.rabbitApi.createRpcService<ClanMemberRpcService>().timed() }
