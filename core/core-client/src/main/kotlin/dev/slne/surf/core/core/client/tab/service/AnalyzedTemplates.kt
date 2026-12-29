package dev.slne.surf.core.core.client.tab.service

import dev.slne.surf.core.core.client.tab.config.TablistSource

/**
 * [templates] as they were analysed from [sources] (the header and footer by language) while the set
 * of registered placeholders was at [version].
 */
internal class AnalyzedTemplates(
    val sources: Map<String, Pair<TablistSource, TablistSource>>,
    val templates: LocalizedTemplates,
    val version: Int
)
