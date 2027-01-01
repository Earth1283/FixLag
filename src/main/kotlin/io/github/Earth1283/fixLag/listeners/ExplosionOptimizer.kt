package io.github.Earth1283.fixLag.listeners

import io.github.Earth1283.fixLag.FixLag
import io.github.Earth1283.fixLag.utils.TpsMonitor
import org.bukkit.Location
import org.bukkit.block.Block
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockExplodeEvent
import org.bukkit.event.entity.EntityExplodeEvent

class ExplosionOptimizer(private val plugin: FixLag) : Listener {

    private val config = plugin.configManager
    private val messageManager = plugin.messageManager
    private var lastLogTime: Long? = null

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onEntityExplode(event: EntityExplodeEvent) {
        optimizeExplosion(event.blockList(), event.location)
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onBlockExplode(event: BlockExplodeEvent) {
        optimizeExplosion(event.blockList(), event.block.location)
    }

    private fun optimizeExplosion(blockList: MutableList<Block>, location: Location) {
        if (!config.isExplosionOptimizationEnabled) return

        val tps = TpsMonitor.tps1mOf(plugin)
        if (tps > config.explosionOptimizationTpsThreshold) return

        val maxBlocks = config.explosionOptimizationMaxBlocksLimit
        val trimmed = maxBlocks > 0 && blockList.size > maxBlocks
        if (trimmed) {
            blockList.subList(maxBlocks, blockList.size).clear()
        }

        val now = System.nanoTime()
        if ((!trimmed && !config.isExplosionOptimizationDisableDrops) || lastLogTime?.let { now - it < 30_000_000_000L } == true) return
        lastLogTime = now
        messageManager.logInfo("log_explosion_optimized",
                "<world>", location.world?.name ?: "unknown",
                "<x>", location.blockX.toString(),
                "<y>", location.blockY.toString(),
                "<z>", location.blockZ.toString(),
                "<tps>", "%.2f".format(tps),
                "<count>", blockList.size.toString(),
                "<drops>", config.isExplosionOptimizationDisableDrops.toString())
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onEntityExplodeYield(event: EntityExplodeEvent) {
        if (config.isExplosionOptimizationEnabled && config.isExplosionOptimizationDisableDrops) {
            val tps = TpsMonitor.tps1mOf(plugin)
            if (tps <= config.explosionOptimizationTpsThreshold) {
                event.yield = 0f
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onBlockExplodeYield(event: BlockExplodeEvent) {
        if (config.isExplosionOptimizationEnabled && config.isExplosionOptimizationDisableDrops) {
            val tps = TpsMonitor.tps1mOf(plugin)
            if (tps <= config.explosionOptimizationTpsThreshold) {
                event.yield = 0f
            }
        }
    }
}
