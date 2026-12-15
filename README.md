# RPGuard

**RPGuard** is a protection and block restoration plugin for Minecraft servers running Paper.

The plugin helps server administrators control block placement and breaking while keeping the world protected from unwanted modifications. Blocks broken by authorized players can be automatically restored after a configurable delay, helping maintain the original state of the map.

## Features

- **Block Placement Protection** — Prevents players from placing blocks without the required permission.
- **Controlled Block Breaking** — Allows administrators to control who can break blocks.
- **Automatic Block Restoration** — Broken blocks can be restored after a configurable amount of time.
- **Permanent Block Breaking** — Players with the appropriate permission can break blocks without restoration.
- **Explosion Protection** — Prevents explosions from destroying blocks, including explosions caused by TNT and hostile mobs.
- **Fire Protection** — Prevents fire from burning blocks.
- **Shared SQLite Storage** — Stores pending block restorations in MCore's shared database (`plugins/MCore/mcore.db`).
- **Configurable Settings** — Customize restoration delays and processing options.

## Requirements

- Paper server compatible with plugin API `26.3`.
- Java 25.
- MCore installed and enabled before RPGuard.

## Permissions

| Permission | Description |
|---|---|
| `rpguard.build` | Allows placing blocks despite RPGuard's restrictions. |
| `rpguard.mine` | Allows breaking blocks. |
| `rpguard.mine.permanent` | Allows breaking blocks permanently without restoration. |

## Configuration

```yaml
# Delay in seconds before a broken block is restored.
restore-seconds: 300

# Number of blocks processed per restoration check.
batch-size: 100
```

- `restore-seconds` — delay in seconds before a broken block is restored.
- `batch-size` — maximum number of block changes processed per restoration check.

## Storage

RPGuard does not create its own database. All pending block restorations are stored through MCore in the shared SQLite database (`plugins/MCore/mcore.db`), in the `rpguard_block_changes` table. If a world or chunk is not loaded when a block is due, the record stays in the database and is processed on a later check.

## Compatibility

- Minecraft server software: Paper
- Platform: Bukkit / Paper plugin API
- Storage: SQLite via MCore
- Developed primarily for the Minecraft and Paper version used by the PiratMC server. Compatibility with other versions is not guaranteed, but contributions and community testing are welcome.

## Purpose

RPGuard is designed for servers that need controlled world modification without losing the original map. It can be useful for adventure maps, protected public areas, resource zones, and other server environments where blocks should return to their original state after being mined.

## Build

Java 25 and Gradle are required. MCore is a separate repository; clone both projects side by side and build MCore first, then RPGuard:

```bash
git clone https://github.com/piratmc1/MCore.git
git clone <RPGuard-repository-URL>

cd MCore
gradle build

cd ../RPGuard
gradle build
```

The RPGuard JAR is created in `build/libs/`. Install both the MCore JAR and the RPGuard JAR on your server.

## License

See the repository's license file for usage and distribution terms.

Created and maintained by Date44.

Copyright (c) 2026 Date44.

Licensed under the GNU General Public License v3.0.
See [LICENSE](LICENSE) for details.
