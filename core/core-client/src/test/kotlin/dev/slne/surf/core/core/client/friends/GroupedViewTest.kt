package dev.slne.surf.core.core.client.friends

import kotlin.time.Duration.Companion.seconds
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class GroupedViewTest {
    private var list = listOf("a1", "a2", "b1")
    private var snapshots = 0
    private var now = 0L

    private val view = GroupedView(
        snapshot = { snapshots++; list },
        key = { it.first() },
        maxAge = 5.seconds,
        nanoTime = { now },
    )

    @Test
    fun `groups the elements by key`() {
        assertEquals(listOf("a1", "a2"), view['a'])
        assertEquals(listOf("b1"), view['b'])
        assertEquals(emptyList<String>(), view['c'])
    }

    @Test
    fun `reads do not copy the list again until it changes`() {
        view['a']
        view['b']
        view['a']

        assertEquals(1, snapshots)
    }

    @Test
    fun `a change is seen after the next invalidation`() {
        view['a']
        list = list + "a3"
        view.invalidate()

        assertEquals(listOf("a1", "a2", "a3"), view['a'])
        assertEquals(2, snapshots)
    }

    @Test
    fun `a change nobody reported is picked up once the view is too old`() {
        view['a']
        list = list + "a3"

        now += 4.seconds.inWholeNanoseconds
        assertEquals(listOf("a1", "a2"), view['a'])

        now += 2.seconds.inWholeNanoseconds
        assertEquals(listOf("a1", "a2", "a3"), view['a'])
    }
}
