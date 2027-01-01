package io.github.Earth1283.fixLag.managers

import io.github.Earth1283.fixLag.FixLag
import io.github.Earth1283.fixLag.utils.EntityScan
import io.github.Earth1283.fixLag.utils.EntitySweeper
import io.github.Earth1283.fixLag.utils.TpsMonitor
import org.bukkit.Bukkit
import org.bukkit.entity.Entity
import org.bukkit.entity.Mob
import org.bukkit.entity.Tameable
import org.bukkit.scheduler.BukkitRunnable
import java.util.UUID

class PanicModeManager(private val plugin: FixLag) : BukkitRunnable() {
    private val config = plugin.configManager
    private val fallbackSweeper by lazy { EntitySweeper(plugin) }
    private val sweeper: EntitySweeper
        get() = try { plugin.entitySweeper } catch (_: UninitializedPropertyAccessException) { null } ?: fallbackSweeper
    private val restoreScan = EntityScan(plugin)
    private var freezeJob: EntitySweeper.SweepJob? = null
    private val frozenEntities = mutableSetOf<UUID>()
    var isPanicActive = false
        private set
    val frozenMobCount: Int get() = frozenEntities.size

    override fun run() {
        if (!config.isPanicModeEnabled) {
            restoreAll()
            return
        }
        val tps = TpsMonitor.tps1mOf(plugin)
        val active = if (isPanicActive) tps < config.panicModeRecoverTps else tps < config.panicModeTpsThreshold
        val changed = active != isPanicActive
        if (changed) {
            cancelActiveWork()
            isPanicActive = active
        }
        if (!active && frozenEntities.isEmpty()) return
        var changedCount = 0
        if (!active) {
            if (restoreScan.isRunning) return
            val ids = frozenEntities.toList()
            restoreScan.startIds(ids, { entity ->
                if (frozenEntities.remove(entity.uniqueId) && entity is Mob) {
                    entity.isAware = true
                    changedCount++
                }
            }, {
                frozenEntities.removeAll(ids.toSet())
                if (changed) plugin.messageManager.logInfo("log_panic_deactivated", "<count>", changedCount.toString())
            })
            return
        }
        if (freezeJob != null) return
        freezeJob = sweeper.enqueue(
            targetClass = Mob::class.java,
            visit = { entity ->
                if (entity is Mob) {
                    if (isPanicActive && config.isPanicModeEnabled) {
                        if (entity.customName == null && !(entity is Tameable && entity.isTamed) && entity.isAware) {
                            entity.isAware = false
                            frozenEntities.add(entity.uniqueId)
                            changedCount++
                        }
                    } else if (frozenEntities.remove(entity.uniqueId)) {
                        entity.isAware = true
                        changedCount++
                    }
                }
            },
            complete = {
                freezeJob = null
                if (!isPanicActive) frozenEntities.clear()
                if (changed) {
                    if (active) plugin.messageManager.logWarn("log_panic_activated", "<count>", changedCount.toString())
                    else plugin.messageManager.logInfo("log_panic_deactivated", "<count>", changedCount.toString())
                }
            }
        )
    }

    private fun cancelActiveWork() {
        sweeper.cancel(freezeJob)
        freezeJob = null
        restoreScan.stop()
    }

    /** Also called on disable, before entities can be saved with awareness disabled. */
    fun restoreAll() {
        cancelActiveWork()
        frozenEntities.forEach { (Bukkit.getEntity(it) as? Mob)?.isAware = true }
        frozenEntities.clear()
        isPanicActive = false
    }

    fun hasTrackedEntities(): Boolean = frozenEntities.isNotEmpty()

    fun restoreIfTracked(id: UUID, entity: Entity) {
        if (frozenEntities.remove(id) && entity is Mob) {
            entity.isAware = true
        }
    }
}
