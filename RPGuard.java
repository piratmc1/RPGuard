package com.date44.rPGuard;

import com.date44.mCore.MCore;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.sql.SQLException;
import java.util.UUID;

public final class RPGuard extends JavaPlugin implements Listener {
    private static final String BUILD = "rpguard.build";
    private static final String MINE = "rpguard.mine";
    private static final String PERMANENT_MINE = "rpguard.mine.permanent";
    private MCore core;
    private long restoreSeconds;
    private int batchSize;

    @Override
    public void onEnable() {
        if (!(Bukkit.getPluginManager().getPlugin("MCore") instanceof MCore mCore)) {
            getLogger().severe("MCore is required for RPGuard.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        core = mCore;
        saveDefaultConfig();
        restoreSeconds = getConfig().getLong("restore-seconds", 300);
        batchSize = getConfig().getInt("batch-size", 100);
        try {
            core.permissions().register(this, BUILD, MINE, PERMANENT_MINE);
            core.database().execute("CREATE TABLE IF NOT EXISTS rpguard_block_changes (id INTEGER PRIMARY KEY, world_id TEXT NOT NULL, x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL, original_data TEXT NOT NULL, restore_at INTEGER NOT NULL, UNIQUE(world_id, x, y, z))");
            core.database().execute("CREATE INDEX IF NOT EXISTS idx_rpguard_restore_at ON rpguard_block_changes(restore_at)");
        } catch (SQLException exception) {
            getLogger().severe("Could not initialize MCore storage: " + exception.getMessage());
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getScheduler().runTaskTimer(this, this::restoreDueBlocks, 20L, 20L);
    }

    @EventHandler public void onBlockPlace(BlockPlaceEvent event) { if (!core.permissions().has(event.getPlayer(), BUILD)) event.setCancelled(true); }
    @EventHandler public void onEntityExplode(EntityExplodeEvent event) { event.blockList().clear(); }
    @EventHandler public void onBlockExplode(BlockExplodeEvent event) { event.blockList().clear(); }
    @EventHandler public void onBlockBurn(BlockBurnEvent event) { event.setCancelled(true); }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (!core.permissions().has(player, MINE)) { event.setCancelled(true); return; }
        logger.info("Player " + player.getName() + " broke block at " + event.getBlock().getWorld().getName() + " (" + event.getBlock().getX() + ", " + event.getBlock().getY() + ", " + event.getBlock().getZ() + ")");
        if (core.permissions().has(player, PERMANENT_MINE)) return;
        logger.info("Scheduling block restore in " + restoreSeconds + " seconds.");
        Block block = event.getBlock();
        try {
            core.database().update("INSERT INTO rpguard_block_changes (world_id, x, y, z, original_data, restore_at) VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT(world_id, x, y, z) DO NOTHING", statement -> {
                statement.setString(1, block.getWorld().getUID().toString()); statement.setInt(2, block.getX()); statement.setInt(3, block.getY()); statement.setInt(4, block.getZ()); statement.setString(5, block.getBlockData().getAsString()); statement.setLong(6, System.currentTimeMillis() / 1000 + restoreSeconds);
            });
        } catch (SQLException exception) { event.setCancelled(true); getLogger().severe("Could not save block change: " + exception.getMessage()); }
    }

    private void restoreDueBlocks() {
        try {
            core.database().query("SELECT id, world_id, x, y, z, original_data FROM rpguard_block_changes WHERE restore_at <= ? ORDER BY restore_at LIMIT ?", statement -> { statement.setLong(1, System.currentTimeMillis() / 1000); statement.setInt(2, batchSize); }, results -> {
                while (results.next()) {
                    long id = results.getLong("id");
                    World world = Bukkit.getWorld(UUID.fromString(results.getString("world_id")));
                    int x = results.getInt("x"), y = results.getInt("y"), z = results.getInt("z");
                    if (world == null || !world.isChunkLoaded(x >> 4, z >> 4)) continue;
                    Block block = world.getBlockAt(x, y, z);
                    logger.info("Restoring block at " + world.getName() + " (" + x + ", " + y + ", " + z + ")");
                    if (block.getType().isAir()) block.setBlockData(Bukkit.createBlockData(results.getString("original_data")), false);
                    core.database().update("DELETE FROM rpguard_block_changes WHERE id = ?", statement -> statement.setLong(1, id));
                }
            });
        } catch (SQLException exception) { getLogger().severe("Restore error: " + exception.getMessage()); }
    }
}