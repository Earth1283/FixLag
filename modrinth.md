# FixLag

FixLag is a Minecraft server plugin for configurable entity cleanup, low-TPS performance controls, and server diagnostics. It’s built against the Paper 1.21 API and requires Java 21 or newer.

## Entity cleanup and recovery

- **Scheduled cleanup** removes configured entity types from loaded chunks. The default list includes dropped items, arrows, fireworks, boats, minecarts, and bats. The default interval is three minutes, and custom-named entities and renamed item stacks are skipped by default.
- **Smart Clear** can trigger an additional cleanup when the one-minute TPS average falls below a configurable threshold (16 TPS by default). It has its own cooldown. Run `/fixlag` to trigger a manual cleanup.
- **Item recovery** lets players with `fixlag.retrieve` claim dropped item stacks and eligible tridents from a shared queue. The queue holds up to 500 stacks by default, with a five-minute recovery window while the server is running. Disk persistence is enabled by default and can carry eligible stacks across restarts.

## Performance controls

- **Low-TPS controls** can temporarily pause mob spawns from spawners, throttle hopper transfers, disable collisions for certain mobs, and limit how many blocks explosions destroy or suppress their block drops. **Panic Mode** suspends AI for eligible mobs below 14 TPS by default and restores it at 18 TPS.
- **Dynamic Distance** adjusts world view and simulation distances within configured bounds as TPS drops and recovers. It’s off by default.
- **Entity optimizations** include merging nearby XP orbs and disabling gravity and collisions on newly spawned armor stands. Optional features include stacking compatible mobs, limiting new spawns per entity type in each chunk, and pausing trapped villagers’ AI outside work hours.
- **Configurable bug workarounds** prevent dolphin drowning damage and despawning of bred trader llamas, and limit unusually large movements of ridden pigs. The TNT raycast mitigation caps primed TNT velocity, which can affect TNT cannons.

## Monitoring and commands

Staff can receive alerts for low TPS, high JVM heap usage, high average player ping, and concentrations of configured entity types near players.

| Command | Permission | What it does |
| --- | --- | --- |
| `/fixlag` | `fixlag.command` | Runs a manual entity cleanup. |
| `/fixlag retrieve` | `fixlag.retrieve` | Opens the shared recovery inventory in-game. |
| `/fixlag checkchunks` | `fixlag.checkchunks` | Ranks loaded chunks by entity count. |
| `/fixlag checkredstone` | `fixlag.checkredstone` | Ranks chunks by redstone and piston events recorded over 200 server ticks. |
| `/fixlag optimizeconfig` | `fixlag.optimizeconfig` | Previews changes to selected settings in `bukkit.yml`, `spigot.yml`, `server.properties`, and Paper config files. Use `accept` to write the changes or `save-new` to save copies. |
| `/fixlag status` | `fixlag.status` | Shows TPS, Panic Mode state, recovery queue size, and feature toggles. |
| `/fixlag reload` | `fixlag.reload` | Reloads FixLag’s configuration and messages. |
| `/serverinfo` | `fixlag.serverinfo` | Shows TPS, JVM memory use, system load when available, average ping, and per-world entity and loaded chunk counts. |
| `/gcinfo` | `fixlag.gcinfo` | Shows JVM memory and garbage collection details. |

Command permissions default to server operators.

## Getting started

1. Put the FixLag JAR in your server’s `plugins` folder and start or restart the server.
2. Review `plugins/FixLag/config.yml`, especially `entities-to-delete` and the thresholds for the features you use.
3. Run `/fixlag reload` after editing the file and use `/fixlag status` to check your settings.

Report bugs on [GitHub Issues](https://github.com/Earth1283/FixLag/issues).
