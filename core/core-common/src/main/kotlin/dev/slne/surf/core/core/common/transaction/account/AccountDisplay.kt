package dev.slne.surf.core.core.common.transaction.account

import net.kyori.adventure.text.Component

/**
 * How [AccountImpl.asComponent] renders an account. The API method has no receiver, so the
 * client installs a renderer in the default language (German) when the transaction feature
 * loads; commands render accounts in the sender's language themselves. Without a renderer (the
 * microservice) an account is its plain name.
 */
object AccountDisplay {
    @Volatile
    var renderer: suspend (AccountImpl) -> Component = { Component.text(it.name) }

    suspend fun render(account: AccountImpl): Component = renderer(account)
}
