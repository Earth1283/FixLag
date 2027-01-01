package io.github.Earth1283.fixLag.listeners

import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent
import io.github.Earth1283.fixLag.TestFixture
import org.bukkit.Chunk
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.entity.Entity
import org.bukkit.entity.EntityType
import org.bukkit.entity.Zombie
import org.bukkit.event.entity.EntitySpawnEvent
import org.junit.jupiter.api.Test
import org.mockito.Mockito.*
import java.util.UUID
import kotlin.test.*

class ChunkEntityLimiterTest : TestFixture() {
    @Test
    fun `counts chunk entities once per TTL window and decrements on removal`() {
        configure("chunk-entity-limits.enabled", true)
        configure("chunk-entity-limits.limits.ZOMBIE", 2)

        val world = mock(World::class.java)
        `when`(world.uid).thenReturn(UUID.randomUUID())
        val chunk = mock(Chunk::class.java)
        `when`(chunk.world).thenReturn(world)
        `when`(chunk.x).thenReturn(0)
        `when`(chunk.z).thenReturn(0)
        val existing = mock(Zombie::class.java).also {
            `when`(it.type).thenReturn(EntityType.ZOMBIE)
            `when`(it.isValid).thenReturn(true)
            `when`(it.isDead).thenReturn(false)
        }
        `when`(chunk.entities).thenReturn(arrayOf<Entity>(existing))

        val loc = mock(Location::class.java)
        `when`(loc.chunk).thenReturn(chunk)
        `when`(loc.blockX).thenReturn(4)
        `when`(loc.blockZ).thenReturn(4)

        fun spawnEvent(): EntitySpawnEvent {
            val z = mock(Zombie::class.java).also {
                `when`(it.type).thenReturn(EntityType.ZOMBIE)
                `when`(it.location).thenReturn(loc)
            }
            return EntitySpawnEvent(z)
        }

        val limiter = ChunkEntityLimiter(plugin, config)

        // First spawn scans chunk (1 existing -> allowed, count becomes 2).
        val first = spawnEvent()
        limiter.onEntitySpawn(first)
        assertFalse(first.isCancelled)
        verify(chunk, times(1)).entities

        // Second spawn hits cache (count == 2 >= limit 2 -> cancelled).
        val second = spawnEvent()
        limiter.onEntitySpawn(second)
        assertTrue(second.isCancelled)
        verify(chunk, times(1)).entities

        // Removing one zombie decrements cached count to 1 -> next spawn allowed.
        val removed = mock(Zombie::class.java).also {
            `when`(it.type).thenReturn(EntityType.ZOMBIE)
            `when`(it.location).thenReturn(loc)
        }
        limiter.onEntityRemoveFromWorld(EntityRemoveFromWorldEvent(removed, world))
        val third = spawnEvent()
        limiter.onEntitySpawn(third)
        assertFalse(third.isCancelled)
        verify(chunk, times(1)).entities
    }
}
