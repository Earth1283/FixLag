package io.github.Earth1283.fixLag.managers

import io.github.Earth1283.fixLag.FixLag
import io.github.Earth1283.fixLag.utils.TickBudget
import org.bukkit.Bukkit
import org.bukkit.scheduler.BukkitTask

class OverloadChecker(private val plugin: FixLag) {
    private var checkTask: BukkitTask? = null
    private var scanTask: BukkitTask? = null

    fun startChecking(delayTicks: Long, periodTicks: Long) {
        stopChecking()
        checkTask = Bukkit.getScheduler().runTaskTimer(plugin, Runnable { check() }, delayTicks, periodTicks)
    }

    private fun check() {
        val targetTypes = plugin.configManager.entitiesToDeleteTypes
        if (scanTask != null || targetTypes.isEmpty()) return

        val radius = plugin.configManager.overloadRadius
        val threshold = plugin.configManager.overloadCriticalEntityCount
        val playerIds = Bukkit.getOnlinePlayers()
            .filter { !it.hasPermission("fixlag.overload.exempt") }
            .map { it.uniqueId }
        if (playerIds.isEmpty()) return

        var index = 0
        scanTask = Bukkit.getScheduler().runTaskTimer(plugin, Runnable {
            val remaining = TickBudget.remainingNanos()
            if (remaining <= 0L) return@Runnable
            val startNs = System.nanoTime()
            val deadline = startNs + remaining
            var processed = 0
            try {
                while (index < playerIds.size && (processed == 0 || System.nanoTime() < deadline)) {
                    val id = playerIds[index++]
                    processed++
                    val player = Bukkit.getPlayer(id) ?: continue
                    if (!player.isOnline || player.hasPermission("fixlag.overload.exempt")) continue
                    val loc = player.location
                    val world = loc.world ?: continue
                    val count = world.getNearbyEntities(loc, radius, radius, radius) { entity ->
                        entity.isValid && entity.type in targetTypes
                    }.size
                    if (count > threshold) {
                        val message = plugin.messageManager.getMessage(
                            "overload_warning",
                            "<count>", count.toString(),
                            "<player>", player.name
                        )
                        for (recipient in Bukkit.getOnlinePlayers()) {
                            if (recipient.hasPermission("fixlag.overload.notify")) {
                                recipient.sendMessage(message)
                            }
                        }
                    }
                }
            } finally {
                TickBudget.record(System.nanoTime() - startNs)
            }
            if (index >= playerIds.size) {
                scanTask?.cancel()
                scanTask = null
            }
        }, 1L, 1L)
    }

    fun stopChecking() {
        checkTask?.cancel()
        checkTask = null
        scanTask?.cancel()
        scanTask = null
    }
}
