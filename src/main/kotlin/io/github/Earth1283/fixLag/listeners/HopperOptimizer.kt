package io.github.Earth1283.fixLag.listeners

import io.github.Earth1283.fixLag.FixLag
import org.bukkit.Bukkit
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryMoveItemEvent
import org.bukkit.event.inventory.InventoryType
import java.util.concurrent.ThreadLocalRandom

class HopperOptimizer(private val plugin: FixLag) : Listener {

    // Hysteresis: enter throttle mode when TPS drops below threshold, exit only when TPS
    // recovers above recover-tps-threshold. The listener is only registered while throttling
    // so Paper keeps its fast path for hoppers whenever throttling is inactive.
    @Volatile var isThrottling: Boolean = false
        private set
    private var registered: Boolean = false

    fun updateThrottling(tps: Double) {
        val config = plugin.configManager
        if (!config.isHopperOptimizerEnabled) {
            setThrottling(false)
            return
        }
        val next = if (isThrottling) {
            tps < config.hopperOptimizerRecoverTpsThreshold
        } else {
            tps < config.hopperOptimizerTpsThreshold
        }
        setThrottling(next)
    }

    fun disable() {
        setThrottling(false)
    }

    private fun setThrottling(active: Boolean) {
        isThrottling = active
        if (active && !registered) {
            Bukkit.getPluginManager().registerEvents(this, plugin)
            registered = true
        } else if (!active && registered) {
            HandlerList.unregisterAll(this)
            registered = false
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onHopperMove(event: InventoryMoveItemEvent) {
        if (!isThrottling) return
        if (event.source.type != InventoryType.HOPPER) return

        if (ThreadLocalRandom.current().nextDouble() < plugin.configManager.hopperOptimizerCancelChance) {
            event.isCancelled = true
        }
    }
}
