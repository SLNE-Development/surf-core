package dev.slne.surf.core.core.common.clan

import dev.slne.surf.core.api.clan.clan.Clan
import dev.slne.surf.core.api.clan.invite.ClanInvite
import dev.slne.surf.core.api.clan.member.ClanMember
import dev.slne.surf.core.core.common.clan.clan.ClanImpl
import dev.slne.surf.core.core.common.clan.invite.ClanInviteImpl
import dev.slne.surf.core.core.common.clan.member.ClanMemberImpl
import kotlinx.serialization.modules.SerializersModule

object ClanCoreSerializerModule {
    val module = SerializersModule {
        polymorphic(ClanInvite::class, ClanInviteImpl::class, ClanInviteImpl.serializer())
        polymorphic(ClanMember::class, ClanMemberImpl::class, ClanMemberImpl.serializer())
        polymorphic(Clan::class, ClanImpl::class, ClanImpl.serializer())
    }
}