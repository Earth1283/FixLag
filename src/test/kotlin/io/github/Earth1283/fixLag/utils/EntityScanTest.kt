package io.github.Earth1283.fixLag.utils

import be.seeseemelk.mockbukkit.WorldMock
import io.github.Earth1283.fixLag.TestFixture
import org.bukkit.entity.Entity
import org.junit.jupiter.api.Test
import org.mockito.Mockito.*
import kotlin.test.*

class EntityScanTest : TestFixture() {
    @Test
    fun `a failed visitor releases the scan and flushes its batch`() {
        val entity = mock(Entity::class.java)
        scanWorld(entity)
        val scan = EntityScan(plugin)
        var flushed = false
        scan.start({ throw IllegalStateException("test visitor failure") }, afterBatch = { flushed = true })
        repeat(10) { server.scheduler.performOneTick() }
        assertFalse(scan.isRunning)
        assertTrue(flushed)
        var complete = false
        assertTrue(scan.start({}, { complete = true }))
        repeat(10) { server.scheduler.performOneTick() }
        assertTrue(complete)
    }

    @Test
    fun `large entity lists are processed over multiple ticks and overlapping scans are rejected`() {
        val world = spy(WorldMock())
        server.addWorld(world)
        val entities = List(1200) { mock(Entity::class.java).also { `when`(it.isValid).thenReturn(true) } }
        doReturn(entities).`when`(world).entities
        val scan = EntityScan(plugin)
        var visited = 0
        var complete = false
        assertTrue(scan.start({ visited++ }, { complete = true }))
        assertFalse(scan.start({ error("overlapping scan") }))
        server.scheduler.performOneTick()
        assertTrue(visited <= EntityScan.DEFAULT_MAX_PER_TICK)
        assertFalse(complete)
        repeat(100) { if (!complete) server.scheduler.performOneTick() }
        assertTrue(complete)
        assertEquals(1200, visited)
        verify(world, times(1)).entities
        verify(world, never()).loadedChunks
        assertFalse(scan.isRunning)
    }

    @Test
    fun `entities invalidated before their turn are skipped without touching chunks`() {
        val world = spy(WorldMock())
        server.addWorld(world)
        val invalid = mock(Entity::class.java).also { `when`(it.isValid).thenReturn(false) }
        doReturn(listOf(invalid)).`when`(world).entities
        var complete = false
        EntityScan(plugin).start({ error("invalid entity visited") }, { complete = true })
        repeat(5) { server.scheduler.performOneTick() }
        assertTrue(complete)
        verify(world, never()).loadedChunks
        verify(world, never()).getChunkAt(anyInt(), anyInt())
    }
}
