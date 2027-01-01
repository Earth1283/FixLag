package io.github.Earth1283.fixLag.listeners

import io.github.Earth1283.fixLag.FixLag
import io.github.Earth1283.fixLag.utils.EntityScan
import io.github.Earth1283.fixLag.utils.EntitySweeper
import io.github.Earth1283.fixLag.utils.TpsMonitor
import org.bukkit.Bukkit
import org.bukkit.entity.*
import org.bukkit.scheduler.BukkitRunnable
import java.util.UUID

class CollisionOptimizer(private val plugin: FixLag) : BukkitRunnable() {
    private val disabledCollisions = mutableSetOf<UUID>()
    private val fallbackSweeper by lazy { EntitySweeper(plugin) }
    private val sweeper: EntitySweeper
        get() = try { plugin.entitySweeper } catch (_: UninitializedPropertyAccessException) { null } ?: fallbackSweeper
    private val restoreScan = EntityScan(plugin)
    private var optimizeJob: EntitySweeper.SweepJob? = null
    private var optimizing = false

    override fun run() {
        val optimize = plugin.configManager.isCollisionOptimizerEnabled &&
            TpsMonitor.tps1mOf(plugin) < plugin.configManager.collisionOptimizerTpsThreshold
        if (optimize != optimizing) cancelActiveWork()
        optimizing = optimize
        if (!optimize && disabledCollisions.isEmpty()) return
        if (!optimize) {
            if (restoreScan.isRunning) return
            val ids = disabledCollisions.toList()
            restoreScan.startIds(ids, { entity ->
                if (disabledCollisions.remove(entity.uniqueId) && entity is LivingEntity) entity.isCollidable = true
            }, { disabledCollisions.removeAll(ids.toSet()) })
            return
        }
        if (optimizeJob != null) return
        optimizeJob = sweeper.enqueue(
            targetClass = LivingEntity::class.java,
            visit = { entity ->
                if (entity is LivingEntity && entity !is Player) {
                    if (optimizing && plugin.configManager.isCollisionOptimizerEnabled &&
                        (entity is Animals || entity is Monster || entity is Ambient)
                    ) {
                        if (entity.isCollidable) {
                            entity.isCollidable = false
                            disabledCollisions.add(entity.uniqueId)
                        }
                    } else if (disabledCollisions.remove(entity.uniqueId)) {
                        entity.isCollidable = true
                    }
                }
            },
            complete = {
                optimizeJob = null
                if (!optimizing) disabledCollisions.clear()
            }
        )
    }

    private fun cancelActiveWork() {
        sweeper.cancel(optimizeJob)
        optimizeJob = null
        restoreScan.stop()
    }

    fun restoreAll() {
        cancelActiveWork()
        disabledCollisions.forEach { (Bukkit.getEntity(it) as? LivingEntity)?.isCollidable = true }
        disabledCollisions.clear()
        optimizing = false
    }

    fun hasTrackedEntities(): Boolean = disabledCollisions.isNotEmpty()

    fun restoreIfTracked(id: UUID, entity: Entity) {
        if (disabledCollisions.remove(id) && entity is LivingEntity) {
            entity.isCollidable = true
        }
    }
}
