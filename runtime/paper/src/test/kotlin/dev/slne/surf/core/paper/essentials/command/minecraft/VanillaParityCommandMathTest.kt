package dev.slne.surf.core.paper.essentials.command.minecraft

import java.util.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class VanillaParityCommandMathTest {

    // experience

    @Test
    fun `set points stores the progress within the current level`() {
        assertEquals(0.5f, experienceProgressForPoints(5, 10))
        assertEquals(0f, experienceProgressForPoints(0, 7))
    }

    @Test
    fun `set points at or above the next level is rejected like vanilla`() {
        assertNull(experienceProgressForPoints(10, 10))
        assertNull(experienceProgressForPoints(-1, 10))
    }

    @Test
    fun `query points floors the progress`() {
        assertEquals(4, experiencePointsInLevel(0.49f, 10))
        assertEquals(0, experiencePointsInLevel(0f, 17))
    }

    // give

    @Test
    fun `give allows a hundred stacks`() {
        assertEquals(6400, maxGiveCount(64))
        assertEquals(100, maxGiveCount(1))
    }

    @Test
    fun `give splits the count into full stacks and a rest`() {
        assertEquals(listOf(64, 64, 2), splitIntoStacks(130, 64))
        assertEquals(listOf(1, 1, 1), splitIntoStacks(3, 1))
        assertEquals(emptyList<Int>(), splitIntoStacks(0, 64))
    }

    // attribute

    @Test
    fun `attribute scale truncates like vanilla`() {
        assertEquals(20, scaledAttributeValue(20.0, null))
        assertEquals(2, scaledAttributeValue(0.25, 10.0))
        assertEquals(-2, scaledAttributeValue(-2.9, 1.0))
    }

    // advancement

    private val parents = mapOf("b" to "a", "c" to "b", "d" to "b", "e" to "c")
    private val children = parents.entries.groupBy({ it.value }, { it.key })

    private fun select(node: String, mode: AdvancementMode) =
        selectAdvancements(node, mode, { parents[it] }, { children[it].orEmpty() })

    @Test
    fun `advancement modes select parents and children like vanilla`() {
        assertEquals(listOf("b"), select("b", AdvancementMode.ONLY))
        assertEquals(listOf("a", "b"), select("b", AdvancementMode.UNTIL))
        assertEquals(listOf("b", "c", "d", "e"), select("b", AdvancementMode.FROM))
        assertEquals(listOf("a", "b", "c", "d", "e"), select("b", AdvancementMode.THROUGH))
        assertEquals(listOf("b", "a", "c"), select("c", AdvancementMode.UNTIL))
    }

    // function

    @Test
    fun `macro call from the console runs the vanilla function directly`() {
        assertEquals(
            "minecraft:function ns:fn {a:1}",
            buildFunctionDispatchCommand("ns:fn", "{a:1}", null)
        )
        assertEquals(
            "minecraft:function #ns:tag with storage ns:data path.x",
            buildFunctionDispatchCommand("#ns:tag", "with storage ns:data path.x", null)
        )
    }

    @Test
    fun `macro call keeps the source position and entity`() {
        val uuid = UUID.fromString("00000000-0000-0000-0000-000000000001")
        val source = FunctionDispatchSource("minecraft:the_nether", 1.5, 64.0, -0.000001, 90f, -12.5f, uuid)

        assertEquals(
            "execute in minecraft:the_nether positioned 1.5 64 -0.000001 rotated 90 -12.5 " +
                "as 00000000-0000-0000-0000-000000000001 run minecraft:function ns:fn {a:1}",
            buildFunctionDispatchCommand("ns:fn", "{a:1}", source)
        )
    }

    @Test
    fun `coordinates never use exponent notation`() {
        val source = FunctionDispatchSource("minecraft:overworld", 1.0E-9, 1.0E7, -0.0, 0f, 0f, null)

        assertEquals(
            "execute in minecraft:overworld positioned 0 10000000 0 rotated 0 0 run minecraft:function a:b",
            buildFunctionDispatchCommand("a:b", "", source)
        )
    }

    // weather

    @Test
    fun `weather ticks are shown with a readable duration`() {
        assertEquals("common.time.minutes" to 10, weatherDurationUnit(12000))
        assertEquals("common.time.hours" to 1, weatherDurationUnit(72000))
        assertEquals("essentials.duration.seconds" to 1, weatherDurationUnit(30))
    }
}
