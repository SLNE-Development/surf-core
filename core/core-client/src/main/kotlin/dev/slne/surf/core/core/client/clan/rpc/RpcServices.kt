package dev.slne.surf.core.core.client.clan.rpc

import dev.slne.surf.core.core.client.SurfPlayerClient
import dev.slne.surf.core.core.common.clan.rpc.ClanInviteRpcService
import dev.slne.surf.core.core.common.clan.rpc.ClanMemberRpcService
import dev.slne.surf.core.core.common.clan.rpc.ClanRpcService

val clanRpcService by lazy { SurfPlayerClient.rabbitApi.createRpcService<ClanRpcService>() }
val clanInviteRpcService by lazy { SurfPlayerClient.rabbitApi.createRpcService<ClanInviteRpcService>() }
val clanMemberRpcService by lazy { SurfPlayerClient.rabbitApi.createRpcService<ClanMemberRpcService>() }
