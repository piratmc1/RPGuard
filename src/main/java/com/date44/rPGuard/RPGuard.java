package com.date44.rPGuard;

import com.date44.mCore.MCore;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class RPGuard extends JavaPlugin implements Listener {
    private MCore core;

    @Override
    public void onEnable() {
        if (!(Bukkit.getPluginManager().getPlugin("MCore") instanceof MCore mCore)) {
            getLogger().severe("MCore is required for RPGuard.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        core = mCore;
        core.permissions().register(this, "rpguard.build", "rpguard.mine", "rpguard.mine.permanent");
        Bukkit.getPluginManager().registerEvents(this, this);
    }

    @EventHandler
    public void onBlockPlace(BlockPlaceEvent event) {
        if (!core.permissions().has(event.getPlayer(), "rpguard.build")) event.setCancelled(true);
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (!core.permissions().has(player, "rpguard.mine")) event.setCancelled(true);
    }
}