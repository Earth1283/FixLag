package io.github.Earth1283.fixLag.managers

import io.github.Earth1283.fixLag.FixLag
import io.github.Earth1283.fixLag.utils.EntitySweeper
import org.bukkit.Bukkit
import org.bukkit.block.BlockFace
import org.bukkit.entity.Entity
import org.bukkit.entity.Minecart
import org.bukkit.entity.Villager
import org.bukkit.scheduler.BukkitRunnable
import java.util.UUID

class VillagerLobotomizer(private val plugin: FixLag, private val config: ConfigManager) : BukkitRunnable() {
    private val fallbackSweeper by lazy { EntitySweeper(plugin) }
    private val sweeper: EntitySweeper
        get() = try { plugin.entitySweeper } catch (_: UninitializedPropertyAccessException) { null } ?: fallbackSweeper
    private var scanJob: EntitySweeper.SweepJob? = null
    private val frozen = mutableSetOf<UUID>()

    override fun run() {
        if (!config.isVillagerLobotomizationEnabled) { restoreAll(); return }
        if (plugin.panicModeManager.isPanicActive) return
        if (scanJob != null) return
        scanJob = sweeper.enqueue(
            targetClass = Villager::class.java,
            visit = { entity ->
                if (entity is Villager && config.isVillagerLobotomizationEnabled && !plugin.panicModeManager.isPanicActive) {
                    // Villagers need their brain during work hours to restock trades.
                    val freeze = entity.world.time !in 2000L..9000L && isTrapped(entity)
                    if (freeze && entity.isAware) {
                        entity.isAware = false
                        frozen.add(entity.uniqueId)
                    } else if (!freeze && frozen.remove(entity.uniqueId)) entity.isAware = true
                }
            },
            complete = { scanJob = null }
        )
    }

    fun restoreAll() {
        sweeper.cancel(scanJob)
        scanJob = null
        frozen.forEach { (Bukkit.getEntity(it) as? Villager)?.isAware = true }
        frozen.clear()
    }

    fun hasTrackedEntities(): Boolean = frozen.isNotEmpty()

    fun restoreIfTracked(id: UUID, entity: Entity) {
        if (frozen.remove(id) && entity is Villager) {
            entity.isAware = true
        }
    }

    private fun isTrapped(villager: Villager): Boolean {
        if (villager.vehicle is Minecart) return true
        val foot = villager.location.block
        return CARDINAL_FACES.all { face ->
            val x = foot.x + face.modX
            val z = foot.z + face.modZ
            foot.world.isChunkLoaded(x shr 4, z shr 4) && foot.getRelative(face).type.isSolid
        }
    }

    companion object {
        private val CARDINAL_FACES = arrayOf(BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST)
    }
}
