package io.github.Earth1283.fixLag.listeners

import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent
import io.github.Earth1283.fixLag.managers.ConfigManager
import org.bukkit.Bukkit
import org.bukkit.Chunk
import org.bukkit.entity.EntityType
import org.bukkit.entity.Tameable
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntitySpawnEvent
import org.bukkit.event.world.EntitiesUnloadEvent
import org.bukkit.plugin.java.JavaPlugin
import java.util.EnumMap
import java.util.UUID

class ChunkEntityLimiter(private val plugin: JavaPlugin, private val config: ConfigManager) : Listener {

    private class ChunkEntry(var computedTick: Int, val counts: EnumMap<EntityType, Int>)

    private val cache = HashMap<UUID, HashMap<Long, ChunkEntry>>()

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onEntitySpawn(event: EntitySpawnEvent) {
        if (!config.isChunkEntityLimitsEnabled) return

        val type = event.entityType
        val limits = config.chunkEntityLimitsByType
        val limit = limits[type] ?: return

        val entity = event.entity
        if (config.isChunkEntityLimitsSkipNamed && entity.customName != null) {
            return
        }
        if (config.isChunkEntityLimitsSkipTamed && entity is Tameable && entity.isTamed) {
            return
        }

        val chunk = event.location.chunk
        val worldId = chunk.world.uid
        val key = chunkKey(chunk)
        val currentTick = Bukkit.getServer().currentTick
        val worldMap = cache.getOrPut(worldId) { HashMap() }
        var entry = worldMap[key]

        if (entry == null || currentTick - entry.computedTick >= TTL_TICKS) {
            val counts = EnumMap<EntityType, Int>(EntityType::class.java)
            for (e in chunk.entities) {
                if (e.isValid && !e.isDead && e.type in limits) {
                    counts[e.type] = (counts[e.type] ?: 0) + 1
                }
            }
            entry = ChunkEntry(currentTick, counts)
            worldMap[key] = entry
        }

        val count = entry.counts[type] ?: 0
        if (count >= limit) {
            event.isCancelled = true
        } else {
            entry.counts[type] = count + 1
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onEntityRemoveFromWorld(event: EntityRemoveFromWorldEvent) {
        if (!config.isChunkEntityLimitsEnabled || cache.isEmpty()) return
        val type = event.entityType
        if (type !in config.chunkEntityLimitsByType) return

        val worldMap = cache[event.world.uid] ?: return
        val loc = event.entity.location
        val entry = worldMap[chunkKey(loc.blockX shr 4, loc.blockZ shr 4)] ?: return
        val count = entry.counts[type] ?: return
        if (count > 0) {
            entry.counts[type] = count - 1
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onEntitiesUnload(event: EntitiesUnloadEvent) {
        if (cache.isEmpty()) return
        val worldId = event.world.uid
        val worldMap = cache[worldId] ?: return
        worldMap.remove(chunkKey(event.chunk))
        if (worldMap.isEmpty()) {
            cache.remove(worldId)
        }
    }

    fun clearCache() {
        cache.clear()
    }

    private fun chunkKey(chunk: Chunk): Long = chunkKey(chunk.x, chunk.z)

    private fun chunkKey(chunkX: Int, chunkZ: Int): Long =
        (chunkZ.toLong() shl 32) or (chunkX.toLong() and 0xffffffffL)

    companion object {
        private const val TTL_TICKS = 20
    }
}
