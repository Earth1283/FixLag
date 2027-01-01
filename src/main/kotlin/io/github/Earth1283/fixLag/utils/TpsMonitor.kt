package io.github.Earth1283.fixLag.utils

import io.github.Earth1283.fixLag.FixLag
import org.bukkit.Bukkit
import org.bukkit.Server
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitTask

/** Samples the 1-minute TPS once per second instead of allocating Server#getTPS() on hot events. */
class TpsMonitor(private val plugin: JavaPlugin) {
    private var task: BukkitTask? = null
    @Volatile private var cachedTps1m: Double = 20.0
    private var lastServer: Server? = null
    private var lastTick: Int = Int.MIN_VALUE

    fun start(onSample: (Double) -> Unit = {}) {
        stop()
        sample()
        onSample(cachedTps1m)
        task = Bukkit.getScheduler().runTaskTimer(plugin, Runnable {
            sample()
            onSample(cachedTps1m)
        }, 20L, 20L)
    }

    fun stop() {
        task?.cancel()
        task = null
    }

    fun tps1m(): Double {
        if (task != null) return cachedTps1m
        val server = Bukkit.getServer()
        val tick = server.currentTick
        if (server !== lastServer || tick != lastTick) {
            cachedTps1m = server.tps[0]
            lastServer = server
            lastTick = tick
        }
        return cachedTps1m
    }

    private fun sample() {
        val server = Bukkit.getServer()
        cachedTps1m = server.tps[0]
        lastServer = server
        lastTick = server.currentTick
    }

    companion object {
        @Volatile private var fallbackServer: Server? = null
        @Volatile private var fallbackTick: Int = Int.MIN_VALUE
        @Volatile private var fallbackTps: Double = 20.0

        fun tps1mOf(plugin: JavaPlugin?): Double {
            val monitor: TpsMonitor? = (plugin as? FixLag)?.let {
                try {
                    it.tpsMonitor
                } catch (_: UninitializedPropertyAccessException) {
                    null
                }
            }
            if (monitor != null) return monitor.tps1m()
            val server = Bukkit.getServer()
            val tick = server.currentTick
            if (server !== fallbackServer || tick != fallbackTick) {
                fallbackTps = server.tps[0]
                fallbackServer = server
                fallbackTick = tick
            }
            return fallbackTps
        }
    }
}
