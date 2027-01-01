package io.github.Earth1283.fixLag.utils

import io.github.Earth1283.fixLag.FixLag
import org.bukkit.Bukkit
import org.bukkit.entity.Entity
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitTask
import java.util.logging.Level

/**
 * Coalesces concurrent entity-scan requests into a single shared entity-list pass per cycle.
 * If all queued jobs target the same entity class, it uses World#getEntitiesByClass to avoid
 * scanning unrelated entities.
 */
class EntitySweeper(private val plugin: JavaPlugin) {

    class SweepJob internal constructor(
        val targetClass: Class<out Entity>?,
        val visit: (Entity) -> Unit,
        val afterBatch: () -> Unit,
        val complete: () -> Unit
    )

    private var task: BukkitTask? = null
    private val pending = mutableListOf<SweepJob>()
    private val activeJobs = mutableListOf<SweepJob>()
    private var snapshot: List<Entity> = emptyList()
    private var index: Int = 0

    val hasActiveWork: Boolean get() = activeJobs.isNotEmpty() || pending.isNotEmpty()

    fun enqueue(
        targetClass: Class<out Entity>? = null,
        visit: (Entity) -> Unit,
        afterBatch: () -> Unit = {},
        complete: () -> Unit = {}
    ): SweepJob {
        val job = SweepJob(targetClass, visit, afterBatch, complete)
        pending.add(job)
        if (task == null) {
            task = Bukkit.getScheduler().runTaskTimer(plugin, Runnable { tick() }, 1L, 1L)
        }
        return job
    }

    fun cancel(job: SweepJob?) {
        if (job == null) return
        pending.remove(job)
        activeJobs.remove(job)
        if (pending.isEmpty() && activeJobs.isEmpty()) {
            stopTask()
        }
    }

    fun stopAll() {
        pending.clear()
        activeJobs.clear()
        stopTask()
    }

    private fun stopTask() {
        task?.cancel()
        task = null
        snapshot = emptyList()
        index = 0
    }

    private fun tick() {
        if (activeJobs.isEmpty()) {
            if (pending.isEmpty()) {
                stopTask()
                return
            }
            activeJobs.addAll(pending)
            pending.clear()
            snapshot = buildSnapshot(activeJobs)
            index = 0
        }

        val remaining = TickBudget.remainingNanos()
        if (remaining <= 0L) return

        val startNs = System.nanoTime()
        val deadline = startNs + remaining
        var visited = 0
        val failed = mutableListOf<SweepJob>()

        try {
            while (index < snapshot.size && activeJobs.isNotEmpty() &&
                visited < EntityScan.DEFAULT_MAX_PER_TICK &&
                (visited == 0 || System.nanoTime() < deadline)
            ) {
                val entity = snapshot[index++]
                visited++
                if (!entity.isValid) continue

                var j = 0
                while (j < activeJobs.size) {
                    val job = activeJobs[j]
                    if (job.targetClass == null || job.targetClass.isInstance(entity)) {
                        try {
                            job.visit(entity)
                            j++
                        } catch (e: Exception) {
                            plugin.logger.log(Level.WARNING, "Entity sweep visitor failed", e)
                            activeJobs.removeAt(j)
                            failed.add(job)
                        }
                    } else {
                        j++
                    }
                }
            }
        } finally {
            TickBudget.record(System.nanoTime() - startNs)
            for (job in failed) safeCall("afterBatch", job.afterBatch)
            val surviving = activeJobs.toList()
            for (job in surviving) safeCall("afterBatch", job.afterBatch)
        }

        if (index >= snapshot.size || activeJobs.isEmpty()) {
            val finished = activeJobs.toList()
            activeJobs.clear()
            snapshot = emptyList()
            index = 0
            for (job in finished) safeCall("complete", job.complete)
            if (pending.isEmpty()) {
                stopTask()
            }
        }
    }

    private fun buildSnapshot(jobs: List<SweepJob>): List<Entity> {
        val firstClass = jobs.first().targetClass
        return if (firstClass != null && jobs.all { it.targetClass == firstClass }) {
            Bukkit.getWorlds().flatMap { it.getEntitiesByClass(firstClass) }
        } else {
            Bukkit.getWorlds().flatMap { it.entities }
        }
    }

    private fun safeCall(phase: String, action: () -> Unit) {
        try {
            action()
        } catch (e: Exception) {
            plugin.logger.log(Level.WARNING, "Entity sweep $phase failed", e)
        }
    }

    companion object {
        fun of(plugin: JavaPlugin): EntitySweeper {
            val existing: EntitySweeper? = (plugin as? FixLag)?.let {
                try {
                    it.entitySweeper
                } catch (_: UninitializedPropertyAccessException) {
                    null
                }
            }
            return existing ?: EntitySweeper(plugin)
        }
    }
}
