package io.github.Earth1283.fixLag.utils

import be.seeseemelk.mockbukkit.WorldMock
import io.github.Earth1283.fixLag.TestFixture
import org.bukkit.entity.Entity
import org.bukkit.entity.ExperienceOrb
import org.junit.jupiter.api.Test
import org.mockito.Mockito.*
import kotlin.test.*

class EntitySweeperTest : TestFixture() {
    @Test
    fun `two concurrent jobs share a single world entities call`() {
        val world = spy(WorldMock())
        server.addWorld(world)
        val entities = listOf(
            mock(Entity::class.java).also { `when`(it.isValid).thenReturn(true) },
            mock(Entity::class.java).also { `when`(it.isValid).thenReturn(true) }
        )
        doReturn(entities).`when`(world).entities

        var countA = 0
        var countB = 0
        var doneA = false
        var doneB = false
        val sweeper = EntitySweeper(plugin)
        sweeper.enqueue(visit = { countA++ }, complete = { doneA = true })
        sweeper.enqueue(visit = { countB++ }, complete = { doneB = true })

        repeat(5) { server.scheduler.performOneTick() }
        assertTrue(doneA && doneB)
        assertEquals(2, countA)
        assertEquals(2, countB)
        verify(world, times(1)).entities
    }

    @Test
    fun `a single typed job calls getEntitiesByClass instead of world entities`() {
        val world = spy(WorldMock())
        server.addWorld(world)
        val orb = mock(ExperienceOrb::class.java).also { `when`(it.isValid).thenReturn(true) }
        doReturn(listOf(orb)).`when`(world).getEntitiesByClass(ExperienceOrb::class.java)

        var seen = 0
        var done = false
        val sweeper = EntitySweeper(plugin)
        sweeper.enqueue(targetClass = ExperienceOrb::class.java, visit = { seen++ }, complete = { done = true })

        repeat(5) { server.scheduler.performOneTick() }
        assertTrue(done)
        assertEquals(1, seen)
        verify(world, times(1)).getEntitiesByClass(ExperienceOrb::class.java)
        verify(world, never()).entities
    }

    @Test
    fun `a throwing job does not break sibling jobs`() {
        val world = spy(WorldMock())
        server.addWorld(world)
        val entities = List(3) { mock(Entity::class.java).also { `when`(it.isValid).thenReturn(true) } }
        doReturn(entities).`when`(world).entities

        var badFlushed = false
        var goodCount = 0
        var goodDone = false
        val sweeper = EntitySweeper(plugin)
        sweeper.enqueue(
            visit = { throw IllegalStateException("boom") },
            afterBatch = { badFlushed = true },
            complete = { error("failed job must not complete") }
        )
        sweeper.enqueue(
            visit = { goodCount++ },
            complete = { goodDone = true }
        )

        repeat(5) { server.scheduler.performOneTick() }
        assertTrue(badFlushed)
        assertTrue(goodDone)
        assertEquals(3, goodCount)
    }
}
