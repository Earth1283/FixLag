package io.github.Earth1283.fixLag.managers

import com.google.gson.Gson
import com.google.gson.JsonArray
import org.bukkit.Bukkit
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitRunnable
import org.bukkit.scheduler.BukkitTask
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

class UpdateChecker(
    private val plugin: JavaPlugin,
    private val configManager: ConfigManager,
    private val messageManager: MessageManager
) {
    private val gson = Gson()
    private var task: BukkitTask? = null
    @Volatile private var lastCheckTimeMs: Long = 0L
    @Volatile private var lastCheckedUrl: String? = null

    fun startUpdateCheckTask() {
        stop()
        val updateUrl = configManager.updateUrl
        val currentVersion = plugin.description.version
        val intervalTicks = configManager.updateCheckIntervalTicks
        val initialDelayTicks = if (lastCheckTimeMs > 0L && lastCheckedUrl == updateUrl) {
            val remainingMs = (lastCheckTimeMs + intervalTicks * 50L) - System.currentTimeMillis()
            if (remainingMs > 0L) ((remainingMs + 49L) / 50L).coerceAtLeast(1L) else 0L
        } else {
            0L
        }
        task = object : BukkitRunnable() {
            override fun run() {
                try {
                    lastCheckTimeMs = System.currentTimeMillis()
                    lastCheckedUrl = updateUrl
                    val latestVersion = getLatestVersion(updateUrl, currentVersion)
                    if (!plugin.isEnabled) return
                    Bukkit.getScheduler().runTask(plugin, Runnable {
                        if (!plugin.isEnabled) return@Runnable
                        if (latestVersion != null) {
                            if (currentVersion != latestVersion) {
                                messageManager.logInfo("log_update_available", "<version>", latestVersion)
                                notifyUpdate(latestVersion)
                            } else {
                                messageManager.logInfo("log_update_uptodate")
                            }
                        } else {
                            messageManager.logWarn("log_update_check_failed")
                        }
                    })
                } catch (e: Exception) {
                    plugin.logger.warning("Update check failed: ${e.message}")
                }
            }
        }.runTaskTimerAsynchronously(plugin, initialDelayTicks, intervalTicks)
    }

    @Throws(IOException::class)
    private fun getLatestVersion(updateUrl: String, currentVersion: String): String? {
        val connection = URL(updateUrl).openConnection().apply {
            connectTimeout = 5000
            readTimeout = 5000
        }
        val http = connection as? HttpURLConnection
        if (http != null) {
            http.requestMethod = "GET"
            http.setRequestProperty("User-Agent", "FixLag/$currentVersion (https://github.com/Earth1283/FixLag)")
            http.setRequestProperty("Accept", "application/json")
        }
        try {
            if (http != null && http.responseCode !in 200..299) {
                plugin.logger.warning("Update check returned HTTP ${http.responseCode}")
                return null
            }
            BufferedReader(InputStreamReader(connection.getInputStream())).use { reader ->
                val versions = gson.fromJson(reader, JsonArray::class.java)
                if (versions != null && !versions.isJsonNull && versions.size() > 0) {
                    val latestVersionElement = versions[0]
                    if (latestVersionElement.isJsonObject) {
                        val latestVersionObject = latestVersionElement.asJsonObject
                        if (latestVersionObject.has("version_number")) {
                            return latestVersionObject["version_number"].asString
                        }
                    }
                }
                return null
            }
        } finally {
            http?.disconnect()
        }
    }

    fun stop() {
        task?.cancel()
        task = null
    }

    private fun notifyUpdate(latestVersion: String) {
        val message = messageManager.getMessage("update_available", "%fixlag_latest_version%", latestVersion) + "\n" +
            messageManager.getMessage("update_current_version", "%fixlag_current_version%", plugin.description.version)
        for (player in Bukkit.getOnlinePlayers()) {
            if (player.isOp() || player.hasPermission("fixlag.notify.update")) {
                player.sendMessage(message)
            }
        }
    }
}
