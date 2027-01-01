package io.github.Earth1283.fixLag.utils

import org.bukkit.Bukkit
import org.bukkit.Server
import org.bukkit.entity.Entity
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitTask
import java.util.UUID
import java.util.logging.Level

/** Shared per-tick CPU budget across all incremental entity scans and sweepers. */
object TickBudget {
    const val BUDGET_NANOS = 2_000_000L
    private var lastServer: Server? = null
    private var lastTick: Int = Int.MIN_VALUE
    private var usedNanos: Long = 0L

    fun remainingNanos(): Long {
        val server = Bukkit.getServer()
        val tick = server.currentTick
        if (server !== lastServer || tick != lastTick) {
            lastServer = server
            lastTick = tick
            usedNanos = 0L
        }
        return (BUDGET_NANOS - usedNanos).coerceAtLeast(0L)
    }

    fun record(nanos: Long) {
        if (nanos > 0L) usedNanos += nanos
    }
}

/** Visits loaded entities via world entity lists without processing a whole world in one server tick. */
class EntityScan(private val plugin: JavaPlugin) {
    private var task: BukkitTask? = null
    val isRunning: Boolean get() = task != null

    fun start(
        visit: (Entity) -> Unit,
        complete: () -> Unit = {},
        afterBatch: () -> Unit = {},
        maxPerTick: Int = DEFAULT_MAX_PER_TICK
    ): Boolean = startList(
        snapshot = { Bukkit.getWorlds().flatMap { it.entities } },
        maxPerTick = maxPerTick,
        visit = visit,
        complete = complete,
        afterBatch = afterBatch
    )

    fun <T : Entity> startTyped(
        type: Class<T>,
        maxPerTick: Int = DEFAULT_MAX_PER_TICK,
        visit: (T) -> Unit,
        complete: () -> Unit = {},
        afterBatch: () -> Unit = {}
    ): Boolean = startList(
        snapshot = { Bukkit.getWorlds().flatMap { it.getEntitiesByClass(type) } },
        maxPerTick = maxPerTick,
        visit = visit,
        complete = complete,
        afterBatch = afterBatch
    )

    private fun <T : Entity> startList(
        snapshot: () -> List<T>,
        maxPerTick: Int,
        visit: (T) -> Unit,
        complete: () -> Unit,
        afterBatch: () -> Unit
    ): Boolean {
        if (isRunning) return false
        val entities = snapshot()
        var index = 0
        schedule({
            if (index >= entities.size) return@schedule true
            val remaining = TickBudget.remainingNanos()
            if (remaining <= 0L) return@schedule false
            val startNs = System.nanoTime()
            val deadline = startNs + remaining
            var visited = 0
            try {
                while (isRunning && index < entities.size && visited < maxPerTick &&
                    (visited == 0 || System.nanoTime() < deadline)
                ) {
                    val entity = entities[index++]
                    visited++
                    if (entity.isValid) visit(entity)
                }
            } finally {
                TickBudget.record(System.nanoTime() - startNs)
                afterBatch()
            }
            index >= entities.size
        }, complete)
        return true
    }

    /** Restore tracked entities by ID, even if they moved to another chunk or world. */
    fun startIds(ids: Collection<UUID>, visit: (Entity) -> Unit, complete: () -> Unit = {}): Boolean {
        if (isRunning) return false
        val list = ids.toList()
        var index = 0
        schedule({
            if (index >= list.size) return@schedule true
            val remaining = TickBudget.remainingNanos()
            if (remaining <= 0L) return@schedule false
            val startNs = System.nanoTime()
            val deadline = startNs + remaining
            var visited = 0
            try {
                while (isRunning && index < list.size && visited < DEFAULT_MAX_PER_TICK &&
                    (visited == 0 || System.nanoTime() < deadline)
                ) {
                    Bukkit.getEntity(list[index++])?.let(visit)
                    visited++
                }
            } finally {
                TickBudget.record(System.nanoTime() - startNs)
            }
            index >= list.size
        }, complete)
        return true
    }

    private fun schedule(batch: () -> Boolean, complete: () -> Unit) {
        task = Bukkit.getScheduler().runTaskTimer(plugin, Runnable {
            try {
                if (batch()) {
                    stop()
                    complete()
                }
            } catch (e: Exception) {
                // A failed callback must not leave the scan permanently marked as running.
                stop()
                plugin.logger.log(Level.WARNING, "Entity scan failed", e)
            }
        }, 1L, 1L)
    }

    fun stop() {
        task?.cancel()
        task = null
    }

    companion object {
        const val DEFAULT_MAX_PER_TICK = 512
    }
}
