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

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

public final class RPGuard extends JavaPlugin implements Listener {
    private static final String PERMISSION_BUILD = "rpguard.build";
    private static final String PERMISSION_MINE = "rpguard.mine";
    private static final String PERMISSION_PERMANENT_MINE = "rpguard.mine.permanent";

    private static final long DEFAULT_RESTORE_SECONDS = 300;
    private static final int DEFAULT_BATCH_SIZE = 100;
    private static final long RESTORE_CHECK_INTERVAL_TICKS = 20L;

    private static final String CREATE_TABLE_SQL = """
            CREATE TABLE IF NOT EXISTS rpguard_block_changes (
                id INTEGER PRIMARY KEY,
                world_id TEXT NOT NULL,
                x INTEGER NOT NULL,
                y INTEGER NOT NULL,
                z INTEGER NOT NULL,
                original_data TEXT NOT NULL,
                restore_at INTEGER NOT NULL,
                UNIQUE(world_id, x, y, z)
            )
            """;
    private static final String CREATE_INDEX_SQL =
            "CREATE INDEX IF NOT EXISTS idx_rpguard_restore_at ON rpguard_block_changes(restore_at)";
    private static final String INSERT_BLOCK_CHANGE_SQL = """
            INSERT INTO rpguard_block_changes (world_id, x, y, z, original_data, restore_at)
            VALUES (?, ?, ?, ?, ?, ?)
            ON CONFLICT(world_id, x, y, z) DO NOTHING
            """;
    private static final String SELECT_DUE_BLOCKS_SQL = """
            SELECT id, world_id, x, y, z, original_data
            FROM rpguard_block_changes
            WHERE restore_at <= ?
            ORDER BY restore_at
            LIMIT ?
            """;
    private static final String DELETE_BLOCK_CHANGE_SQL =
            "DELETE FROM rpguard_block_changes WHERE id = ?";

    private MCore core;
    private long restoreSeconds;
    private int batchSize;

    @Override
    public void onEnable() {
        if (!(Bukkit.getPluginManager().getPlugin("MCore") instanceof MCore mCore)) {
            disableWithError("MCore is required for RPGuard.");
            return;
        }
        core = mCore;

        saveDefaultConfig();
        restoreSeconds = getConfig().getLong("restore-seconds", DEFAULT_RESTORE_SECONDS);
        batchSize = getConfig().getInt("batch-size", DEFAULT_BATCH_SIZE);

        if (!initializeStorage()) {
            return;
        }

        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getScheduler().runTaskTimer(
                this,
                this::restoreDueBlocks,
                RESTORE_CHECK_INTERVAL_TICKS,
                RESTORE_CHECK_INTERVAL_TICKS);
    }

    private boolean initializeStorage() {
        try {
            core.permissions().register(
                    this,
                    PERMISSION_BUILD,
                    PERMISSION_MINE,
                    PERMISSION_PERMANENT_MINE);
            core.database().execute(CREATE_TABLE_SQL);
            core.database().execute(CREATE_INDEX_SQL);
            return true;
        } catch (SQLException exception) {
            disableWithError("Could not initialize MCore storage: " + exception.getMessage());
            return false;
        }
    }

    private void disableWithError(String message) {
        getLogger().severe(message);
        Bukkit.getPluginManager().disablePlugin(this);
    }

    @EventHandler
    public void onBlockPlace(BlockPlaceEvent event) {
        if (!core.permissions().has(event.getPlayer(), PERMISSION_BUILD)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().clear();
    }

    @EventHandler
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().clear();
    }

    @EventHandler
    public void onBlockBurn(BlockBurnEvent event) {
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        MCore.Permissions permissions = core.permissions();
        if (!permissions.has(player, PERMISSION_MINE)) {
            event.setCancelled(true);
            return;
        }
        if (permissions.has(player, PERMISSION_PERMANENT_MINE)) {
            return;
        }

        Block block = event.getBlock();
        try {
            saveBlockChange(block);
        } catch (SQLException exception) {
            event.setCancelled(true);
            getLogger().severe("Could not save block change: " + exception.getMessage());
        }
    }

    private void saveBlockChange(Block block) throws SQLException {
        core.database().update(INSERT_BLOCK_CHANGE_SQL, statement -> {
            statement.setString(1, block.getWorld().getUID().toString());
            statement.setInt(2, block.getX());
            statement.setInt(3, block.getY());
            statement.setInt(4, block.getZ());
            statement.setString(5, block.getBlockData().getAsString());
            statement.setLong(6, currentTimeSeconds() + restoreSeconds);
        });
    }

    private void restoreDueBlocks() {
        try {
            core.database().query(
                    SELECT_DUE_BLOCKS_SQL,
                    statement -> {
                        statement.setLong(1, currentTimeSeconds());
                        statement.setInt(2, batchSize);
                    },
                    this::restoreBlocks);
        } catch (SQLException exception) {
            getLogger().severe("Restore error: " + exception.getMessage());
        }
    }

    private void restoreBlocks(ResultSet results) throws SQLException {
        while (results.next()) {
            restoreBlockChange(results);
        }
    }

    private void restoreBlockChange(ResultSet results) throws SQLException {
        long id = results.getLong("id");
        World world = Bukkit.getWorld(UUID.fromString(results.getString("world_id")));
        int x = results.getInt("x");
        int y = results.getInt("y");
        int z = results.getInt("z");

        // Keep the record in the database until the next check if the world or chunk is not loaded.
        if (world == null || !isChunkLoaded(world, x, z)) {
            return;
        }

        Block block = world.getBlockAt(x, y, z);
        if (block.getType().isAir()) {
            block.setBlockData(Bukkit.createBlockData(results.getString("original_data")), false);
        }
        deleteBlockChange(id);
    }

    private static boolean isChunkLoaded(World world, int x, int z) {
        return world.isChunkLoaded(x >> 4, z >> 4);
    }

    private void deleteBlockChange(long id) throws SQLException {
        core.database().update(
                DELETE_BLOCK_CHANGE_SQL,
                statement -> statement.setLong(1, id));
    }

    private static long currentTimeSeconds() {
        return System.currentTimeMillis() / 1000;
    }
}
