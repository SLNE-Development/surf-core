package dev.slne.surf.core.core.client.tab.command

import dev.slne.surf.core.core.client.tab.service.TablistService

/**
 * Reloads the tablist configuration and applies it to everyone currently online.
 */
fun reloadTablist() = TablistService.reload()
