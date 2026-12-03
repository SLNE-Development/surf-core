package dev.slne.surf.core.paper.profile.menu.friends

import com.github.shynixn.mccoroutine.folia.entityDispatcher
import com.github.shynixn.mccoroutine.folia.launch
import dev.slne.surf.api.paper.builder.displayName
import dev.slne.surf.api.paper.builder.lore
import dev.slne.surf.api.paper.inventory.framework.dsl.onItemClick
import dev.slne.surf.api.paper.inventory.framework.dsl.openForPlayer
import dev.slne.surf.api.paper.inventory.framework.dsl.slot
import dev.slne.surf.api.paper.inventory.framework.dsl.withItem
import dev.slne.surf.api.paper.inventory.framework.modifyConfig
import dev.slne.surf.api.paper.inventory.framework.open
import dev.slne.surf.api.paper.inventory.framework.view.onOpen
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.api.paper.inventory.framework.view.icon.ViewIcon
import dev.slne.surf.api.paper.inventory.framework.view.icon.ViewIconColor
import dev.slne.surf.api.paper.inventory.framework.view.icon.ViewIconType
import dev.slne.surf.api.paper.inventory.framework.view.layoutTarget
import dev.slne.surf.api.paper.inventory.framework.view.onFirstRender
import dev.slne.surf.api.paper.inventory.framework.view.paginatedSurfView
import dev.slne.surf.api.paper.inventory.framework.view.pagination.AbstractPaginatedSurfView
import dev.slne.surf.api.paper.inventory.framework.view.pagination.pagination
import dev.slne.surf.api.paper.inventory.framework.view.settings
import dev.slne.surf.api.paper.inventory.framework.view.settings.PaginationViewRows
import dev.slne.surf.api.paper.inventory.framework.view.state.get
import dev.slne.surf.api.paper.inventory.framework.view.state.initialState
import dev.slne.surf.api.paper.inventory.framework.view.surfView
import dev.slne.surf.core.core.client.profile.menu.friends.FriendMenuEntry
import dev.slne.surf.core.core.client.profile.menu.friends.FriendRequestMenuEntry
import dev.slne.surf.core.core.client.profile.menu.friends.FriendsMenuContent
import dev.slne.surf.core.core.client.profile.menu.friends.OneLoadPerPlayer
import dev.slne.surf.core.core.client.profile.menu.friends.SentFriendRequestMenuEntry
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.plugin
import dev.slne.surf.core.paper.profile.menu.own.ownProfileMenu
import dev.slne.surf.core.paper.profile.menu.playClickSound
import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.ResolvableProfile
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemType

private const val FRIENDS_STATE = "friends"
private const val REQUEST_COUNT_STATE = "requestCount"
private const val REQUESTS_STATE = "requests"
private const val SENT_COUNT_STATE = "sentCount"
private const val SENT_REQUESTS_STATE = "sentRequests"
private const val FRIEND_STATE = "friend"

/** The friends of the viewer, as a list of player heads. */
@Suppress("UnstableApiUsage")
val friendsView: AbstractPaginatedSurfView = paginatedSurfView("Freunde") {
    settings {
        paginationViewRows(PaginationViewRows.TWO)
        cancelAllInteractions()
    }

    layoutTarget('I')
    onOpen { val language = player.language(); modifyConfig { title(FriendsMenuContent.title(FriendsMenuContent.TITLE_KEY, language)) } }

    val friendsState = initialState<List<FriendMenuEntry>>(FRIENDS_STATE)
    val requestCountState = initialState<Int>(REQUEST_COUNT_STATE)
    val sentCountState = initialState<Int>(SENT_COUNT_STATE)

    onFirstRender {
        val language = player.language()
        slot(3, 1) {
            withItem(ViewIcon(ViewIconType.CROSS, ViewIconColor.RED).build {
                displayName(FriendsMenuContent.backDisplayName(language))
            })
            onItemClick {
                playClickSound()
                openForPlayer(ownProfileMenu)
            }
        }

        if (player.hasPermission(CorePermissions.Friends.COMMAND_REVOKE)) {
            slot(3, 8) {
                withItem(ItemType.PAPER) {
                    displayName(FriendsMenuContent.sentRequestsButtonDisplayName(language, sentCountState[this@onFirstRender]))
                    lore(*FriendsMenuContent.sentRequestsButtonLore(language))
                }
                onItemClick {
                    playClickSound()
                    player.openSentFriendRequestsMenu()
                }
            }
        }

        if (player.hasPermission(CorePermissions.Friends.COMMAND_REQUESTS)) {
            slot(3, 9) {
                withItem(ItemType.WRITABLE_BOOK) {
                    displayName(FriendsMenuContent.requestsButtonDisplayName(language, requestCountState[this@onFirstRender]))
                    lore(*FriendsMenuContent.requestsButtonLore(language))
                }
                onItemClick {
                    playClickSound()
                    player.openFriendRequestsMenu()
                }
            }
        }
    }

    pagination {
        computedSource { context -> friendsState[context] }

        itemFactory { entry ->
            withItem(ItemType.PLAYER_HEAD) {
                displayName(FriendsMenuContent.friendDisplayName(entry))
                setData(
                    DataComponentTypes.PROFILE,
                    FriendHeads.head(entry.uuid, entry.name)
                )
                lore(*FriendsMenuContent.friendLore(entry))
            }

            onClick { click ->
                click.playClickSound()
                click.player.openFriendMenu(entry)
            }
        }
    }
}

/** The friend requests the viewer received; a click answers one. */
@Suppress("UnstableApiUsage")
val friendRequestsView: AbstractPaginatedSurfView = paginatedSurfView("Freundschaftsanfragen") {
    settings {
        paginationViewRows(PaginationViewRows.TWO)
        cancelAllInteractions()
    }

    layoutTarget('I')
    onOpen { val language = player.language(); modifyConfig { title(FriendsMenuContent.title(FriendsMenuContent.REQUESTS_TITLE_KEY, language)) } }

    val requestsState = initialState<List<FriendRequestMenuEntry>>(REQUESTS_STATE)

    onFirstRender {
        val language = player.language()
        slot(3, 1) {
            withItem(ViewIcon(ViewIconType.CROSS, ViewIconColor.RED).build {
                displayName(FriendsMenuContent.backDisplayName(language))
            })
            onItemClick {
                playClickSound()
                player.openFriendsMenu()
            }
        }
    }

    pagination {
        computedSource { context -> requestsState[context] }

        itemFactory { entry ->
            withItem(ItemType.PLAYER_HEAD) {
                displayName(FriendsMenuContent.requestDisplayName(entry))
                setData(
                    DataComponentTypes.PROFILE,
                    FriendHeads.head(entry.senderUuid, entry.name)
                )
                lore(*FriendsMenuContent.requestLore(entry))
            }

            onClick { click ->
                val accept = click.isLeftClick
                val permission = if (accept) CorePermissions.Friends.COMMAND_ACCEPT else CorePermissions.Friends.COMMAND_DENY
                if (!click.player.hasPermission(permission)) return@onClick

                click.playClickSound()
                click.player.answerFriendRequest(entry, accept)
            }
        }
    }
}

/** The friend requests the viewer sent; a click revokes one. */
@Suppress("UnstableApiUsage")
val sentFriendRequestsView: AbstractPaginatedSurfView = paginatedSurfView("Gesendete Anfragen") {
    settings {
        paginationViewRows(PaginationViewRows.TWO)
        cancelAllInteractions()
    }

    layoutTarget('I')
    onOpen { val language = player.language(); modifyConfig { title(FriendsMenuContent.title(FriendsMenuContent.SENT_REQUESTS_TITLE_KEY, language)) } }

    val sentState = initialState<List<SentFriendRequestMenuEntry>>(SENT_REQUESTS_STATE)

    onFirstRender {
        val language = player.language()
        slot(3, 1) {
            withItem(ViewIcon(ViewIconType.CROSS, ViewIconColor.RED).build {
                displayName(FriendsMenuContent.backDisplayName(language))
            })
            onItemClick {
                playClickSound()
                player.openFriendsMenu()
            }
        }
    }

    pagination {
        computedSource { context -> sentState[context] }

        itemFactory { entry ->
            withItem(ItemType.PLAYER_HEAD) {
                displayName(FriendsMenuContent.sentRequestDisplayName(entry))
                setData(
                    DataComponentTypes.PROFILE,
                    FriendHeads.head(entry.targetUuid, entry.name)
                )
                lore(*FriendsMenuContent.sentRequestLore(entry))
            }

            onClick { click ->
                if (!click.player.hasPermission(CorePermissions.Friends.COMMAND_REVOKE)) return@onClick

                click.playClickSound()
                click.player.revokeFriendRequest(entry)
            }
        }
    }
}

/**
 * Loads the requests this player sent, then opens their menu in place of the open inventory.
 */
fun Player.openSentFriendRequestsMenu() {
    openMenu { showSentFriendRequestsMenu() }
}

private suspend fun Player.showSentFriendRequestsMenu() {
    val sent = FriendsMenuContent.sentRequests(uniqueId)
    FriendHeads.preload(sent.associate { it.targetUuid to it.name })
    show { sentFriendRequestsView.open(this, mapOf(SENT_REQUESTS_STATE to sent)) }
}

private fun Player.revokeFriendRequest(entry: SentFriendRequestMenuEntry) {
    openMenu {
        FriendsMenuContent.revokeRequest(uniqueId, entry.targetUuid, this)
        showSentFriendRequestsMenu()
    }
}

/**
 * Loads the friends of this player, then opens the friends menu in place of the open inventory.
 */
fun Player.openFriendsMenu() {
    openMenu { showFriendsMenu() }
}

private suspend fun Player.showFriendsMenu() {
    val friends = FriendsMenuContent.friends(uniqueId)
    FriendHeads.preload(friends.associate { it.uuid to it.name })

    val state = mapOf(
        FRIENDS_STATE to friends,
        REQUEST_COUNT_STATE to FriendsMenuContent.receivedRequestCount(uniqueId),
        SENT_COUNT_STATE to FriendsMenuContent.sentRequestCount(uniqueId),
    )
    show { friendsView.open(this, state) }
}

/**
 * Loads the friend requests this player received, then opens their menu in place of the open inventory.
 */
fun Player.openFriendRequestsMenu() {
    openMenu { showFriendRequestsMenu() }
}

private suspend fun Player.showFriendRequestsMenu() {
    val requests = FriendsMenuContent.requests(uniqueId)
    FriendHeads.preload(requests.associate { it.senderUuid to it.name })
    show { friendRequestsView.open(this, mapOf(REQUESTS_STATE to requests)) }
}

private fun Player.answerFriendRequest(entry: FriendRequestMenuEntry, accept: Boolean) {
    openMenu {
        FriendsMenuContent.answerRequest(uniqueId, entry.senderUuid, accept, this)
        showFriendRequestsMenu()
    }
}

/**
 * Loads the data of a menu (or runs a menu action) off the click handler on the thread of this
 * player. The open menu stays until the next one is ready; clicks while a load of this player is
 * still running are ignored (see [OneLoadPerPlayer]).
 */
private fun Player.openMenu(open: suspend Player.() -> Unit) {
    OneLoadPerPlayer.FRIENDS_MENUS.launch(
        uniqueId,
        { block -> plugin.launch(plugin.entityDispatcher(this)) { block() } },
        { open() }
    )
}

/** Replaces the open inventory with the menu [open] opens, unless this player left meanwhile. */
private fun Player.show(open: Player.() -> Unit) {
    if (!isOnline) return

    closeInventory()
    open()
}


/** A single friend: their details and the way to end the friendship. */
@Suppress("UnstableApiUsage")
val friendDetailView = surfView("Freund") {
    settings {
        rows(3)
        cancelAllInteractions()
    }

    onOpen { val language = player.language(); modifyConfig { title(FriendsMenuContent.title(FriendsMenuContent.FRIEND_TITLE_KEY, language)) } }

    val friendState = initialState<FriendMenuEntry>(FRIEND_STATE)

    onFirstRender {
        val entry = friendState[this]
        val language = entry.language

        slot(2, 5) {
            withItem(ItemType.PLAYER_HEAD) {
                displayName(FriendsMenuContent.friendDisplayName(entry))
                setData(DataComponentTypes.PROFILE, FriendHeads.head(entry.uuid, entry.name))
                lore(*FriendsMenuContent.friendLore(entry))
            }
        }

        if (player.hasPermission(CorePermissions.Friends.COMMAND_REMOVE)) {
            slot(2, 7) {
                withItem(ItemType.BARRIER) {
                    displayName(FriendsMenuContent.removeButtonDisplayName(language))
                    lore(*FriendsMenuContent.removeButtonLore(language))
                }
                onItemClick {
                    playClickSound()
                    player.openFriendRemoveMenu(entry)
                }
            }
        }

        slot(3, 1) {
            withItem(ViewIcon(ViewIconType.CROSS, ViewIconColor.RED).build {
                displayName(FriendsMenuContent.backDisplayName(language))
            })
            onItemClick {
                playClickSound()
                player.openFriendsMenu()
            }
        }
    }
}

/** Asks to confirm ending the friendship with a friend. */
@Suppress("UnstableApiUsage")
val friendRemoveView = surfView("Freundschaft beenden?") {
    settings {
        rows(3)
        cancelAllInteractions()
    }

    onOpen { val language = player.language(); modifyConfig { title(FriendsMenuContent.title(FriendsMenuContent.REMOVE_TITLE_KEY, language)) } }

    val friendState = initialState<FriendMenuEntry>(FRIEND_STATE)

    onFirstRender {
        val entry = friendState[this]
        val language = entry.language

        slot(2, 5) {
            withItem(ItemType.PLAYER_HEAD) {
                displayName(FriendsMenuContent.removeQuestionDisplayName(entry))
                setData(DataComponentTypes.PROFILE, FriendHeads.head(entry.uuid, entry.name))
                lore(*FriendsMenuContent.removeQuestionLore(language))
            }
        }

        slot(2, 3) {
            withItem(ItemType.RED_CONCRETE) {
                displayName(FriendsMenuContent.removeConfirmDisplayName(language))
            }
            onItemClick {
                if (!player.hasPermission(CorePermissions.Friends.COMMAND_REMOVE)) return@onItemClick

                playClickSound()
                player.removeFriend(entry)
            }
        }

        slot(2, 7) {
            withItem(ItemType.LIME_CONCRETE) {
                displayName(FriendsMenuContent.removeCancelDisplayName(language))
            }
            onItemClick {
                playClickSound()
                player.openFriendMenu(entry)
            }
        }
    }
}

/**
 * Closes the open inventory of this player and opens the menu of the friend [entry].
 */
fun Player.openFriendMenu(entry: FriendMenuEntry) {
    openMenu {
        FriendHeads.preload(mapOf(entry.uuid to entry.name))
        show { friendDetailView.open(this, mapOf(FRIEND_STATE to entry)) }
    }
}

/**
 * Closes the open inventory of this player and asks them to confirm ending the friendship with [entry].
 */
fun Player.openFriendRemoveMenu(entry: FriendMenuEntry) {
    openMenu { show { friendRemoveView.open(this, mapOf(FRIEND_STATE to entry)) } }
}

private fun Player.removeFriend(entry: FriendMenuEntry) {
    openMenu {
        FriendsMenuContent.removeFriend(uniqueId, entry.uuid, this)
        showFriendsMenu()
    }
}
