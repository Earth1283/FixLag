package io.github.Earth1283.fixLag.listeners

import io.github.Earth1283.fixLag.FixLag
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.world.EntitiesUnloadEvent

/**
 * Restores AI and collision flags right before entities are serialized and unloaded.
 * Uses EntitiesUnloadEvent (1.17+) instead of ChunkUnloadEvent so entities are still present.
 */
class EntityUnloadRestoreListener(private val plugin: FixLag) : Listener {

    @EventHandler(priority = EventPriority.MONITOR)
    fun onEntitiesUnload(event: EntitiesUnloadEvent) {
        val panic = plugin.panicModeManager
        val collision = plugin.collisionOptimizer
        val villager = plugin.villagerLobotomizer

        val restorePanic = panic.hasTrackedEntities()
        val restoreCollision = collision.hasTrackedEntities()
        val restoreVillager = villager.hasTrackedEntities()
        if (!restorePanic && !restoreCollision && !restoreVillager) return

        for (entity in event.entities) {
            val id = entity.uniqueId
            if (restorePanic) panic.restoreIfTracked(id, entity)
            if (restoreCollision) collision.restoreIfTracked(id, entity)
            if (restoreVillager) villager.restoreIfTracked(id, entity)
        }
    }
}
