package dev.slne.surf.core.microservice.chat.repository.history

import dev.slne.surf.core.api.chat.entry.HistoryFilter
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class HistoryRepositoryTest {
    @Test
    fun `the limit is capped and at least one`() {
        assertEquals(HistoryFilter.MAX_LIMIT, HistoryRepository.effectiveLimit(100_000_000))
        assertEquals(1, HistoryRepository.effectiveLimit(-5))
        assertEquals(50, HistoryRepository.effectiveLimit(50))
    }

    @Test
    fun `the contains pattern escapes the LIKE wildcards`() {
        val pattern = HistoryRepository.containsPattern("50%_a\\b")

        assertEquals("%50\\%\\_a\\\\b%", pattern.pattern)
        assertEquals('\\', pattern.escapeChar)
    }
}
