package dev.shen.interactionfix;

import io.papermc.paper.event.block.BlockLockCheckEvent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class InteractionRedstoneFix extends JavaPlugin implements Listener, CommandExecutor {
    private final Map<World, LinkedHashSet<BlockPos>> pending = new LinkedHashMap<>();
    private boolean repairQueued;
    private String watchedPlayer = "";
    private long interactCount, inventoryCount, damageCount, breakCount, placeCount;
    private long extendCount, retractCount, physicsCount, recoveryCount, sentUpdates;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);
        if (getCommand("irfix") != null) getCommand("irfix").setExecutor(this);

        if (getConfig().getBoolean("register-last", true)) {
            getServer().getScheduler().runTaskLater(this, () -> {
                if (!isEnabled()) return;
                HandlerList.unregisterAll((Listener) this);
                getServer().getPluginManager().registerEvents(this, this);
                getLogger().info("Registered interaction recovery listeners after other startup listeners.");
            }, 1L);
        }
        getLogger().info("InteractionRedstoneFix 1.2.0 enabled for Paper 26.4.");
        getLogger().warning("Protection override is enabled by configuration. Review plugins/InteractionRedstoneFix/config.yml before production use.");
    }

    @Override
    public void onDisable() {
        HandlerList.unregisterAll((Listener) this);
        pending.clear();
        repairQueued = false;
    }

    private boolean restorePlayerEvents() {
        return getConfig().getBoolean("interactions.restore-cancelled-events", true);
    }

    private boolean watching(Player player) {
        return !watchedPlayer.isEmpty() && watchedPlayer.equalsIgnoreCase(player.getName());
    }

    private void recovered(String event, Player player) {
        recoveryCount++;
        if (watching(player)) getLogger().info("RESTORED " + event + " for " + player.getName());
    }

    private void finalState(String event, Player player, boolean cancelled, String detail) {
        if (watching(player)) getLogger().info("FINAL " + event + " player=" + player.getName()
                + " cancelled=" + cancelled + " " + detail);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInteract(PlayerInteractEvent event) {
        if (!event.hasBlock()) return;
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (event.getHand() != EquipmentSlot.HAND
                && !getConfig().getBoolean("interactions.process-offhand-block-use", false)) return;

        interactCount++;
        if (!restorePlayerEvents()) return;
        if (event.isCancelled() || event.useInteractedBlock() == Event.Result.DENY) {
            event.setCancelled(false);
            event.setUseInteractedBlock(Event.Result.ALLOW);
            recovered("PlayerInteractEvent", event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void monitorInteract(PlayerInteractEvent event) {
        if (event.hasBlock() && event.getAction() == Action.RIGHT_CLICK_BLOCK)
            finalState("PlayerInteractEvent", event.getPlayer(), event.isCancelled(),
                    "hand=" + event.getHand() + " useBlock=" + event.useInteractedBlock());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInventoryOpen(InventoryOpenEvent event) {
        inventoryCount++;
        if (!restorePlayerEvents() || !event.isCancelled()) return;
        event.setCancelled(false);
        HumanEntity actor = event.getPlayer();
        if (actor instanceof Player player) recovered("InventoryOpenEvent", player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void monitorInventoryOpen(InventoryOpenEvent event) {
        if (event.getPlayer() instanceof Player player)
            finalState("InventoryOpenEvent", player, event.isCancelled(), "inventory=" + event.getInventory().getType());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onBlockLockCheck(BlockLockCheckEvent event) {
        if (getConfig().getBoolean("interactions.override-paper-block-lock-check", true)
                && event.getResult() != Event.Result.ALLOW) {
            event.setResult(Event.Result.ALLOW);
            Player player = event.getPlayer();
            recovered("BlockLockCheckEvent", player);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onBlockDamage(BlockDamageEvent event) {
        damageCount++;
        if (restorePlayerEvents() && event.isCancelled()) {
            event.setCancelled(false);
            recovered("BlockDamageEvent", event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void monitorBlockDamage(BlockDamageEvent event) {
        finalState("BlockDamageEvent", event.getPlayer(), event.isCancelled(), "block=" + pos(event.getBlock()));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onBlockBreak(BlockBreakEvent event) {
        breakCount++;
        if (restorePlayerEvents() && event.isCancelled()) {
            event.setCancelled(false);
            recovered("BlockBreakEvent", event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void monitorBlockBreak(BlockBreakEvent event) {
        finalState("BlockBreakEvent", event.getPlayer(), event.isCancelled(), "block=" + pos(event.getBlock()));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onBlockPlace(BlockPlaceEvent event) {
        placeCount++;
        if (restorePlayerEvents() && event.isCancelled()) {
            event.setCancelled(false);
            recovered("BlockPlaceEvent", event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void monitorBlockPlace(BlockPlaceEvent event) {
        finalState("BlockPlaceEvent", event.getPlayer(), event.isCancelled(), "block=" + pos(event.getBlockPlaced()));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        extendCount++;
        if (getConfig().getBoolean("pistons.restore-cancelled-events", true) && event.isCancelled())
            event.setCancelled(false);
        queueRepair(event.getBlock(), event.getDirection(), event.getBlocks());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        retractCount++;
        if (getConfig().getBoolean("pistons.restore-cancelled-events", true) && event.isCancelled())
            event.setCancelled(false);
        queueRepair(event.getBlock(), event.getDirection(), event.getBlocks());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void monitorPistonExtend(BlockPistonExtendEvent event) {
        if (getConfig().getBoolean("debug-pistons", false))
            getLogger().info("FINAL PISTON EXTEND at " + pos(event.getBlock()) + " cancelled=" + event.isCancelled());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void monitorPistonRetract(BlockPistonRetractEvent event) {
        if (getConfig().getBoolean("debug-pistons", false))
            getLogger().info("FINAL PISTON RETRACT at " + pos(event.getBlock()) + " cancelled=" + event.isCancelled());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onPistonPhysics(BlockPhysicsEvent event) {
        if (!event.isCancelled() || !getConfig().getBoolean("pistons.restore-redstone-physics", true)) return;
        if (isRedstonePiston(event.getBlock().getType()) || isRedstonePiston(event.getChangedType()))
            event.setCancelled(false);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void monitorPistonPhysics(BlockPhysicsEvent event) {
        if (!event.isCancelled()) return;
        if (isRedstonePiston(event.getBlock().getType()) || isRedstonePiston(event.getChangedType())) {
            physicsCount++;
            if (getConfig().getBoolean("debug-pistons", false))
                getLogger().warning("Piston/redstone physics still cancelled at " + pos(event.getBlock()));
        }
    }

    private boolean isRedstonePiston(Material material) {
        String n = material.name();
        return n.equals("PISTON") || n.equals("STICKY_PISTON") || n.equals("PISTON_HEAD")
                || n.equals("OBSERVER") || n.equals("REDSTONE_WIRE") || n.equals("REDSTONE_BLOCK")
                || n.equals("REDSTONE_TORCH") || n.equals("REDSTONE_WALL_TORCH")
                || n.equals("REPEATER") || n.equals("COMPARATOR") || n.equals("LEVER")
                || n.endsWith("_BUTTON") || n.endsWith("_PRESSURE_PLATE");
    }

    private String pos(Block block) {
        return block.getWorld().getName() + "@" + block.getX() + "," + block.getY() + "," + block.getZ();
    }

    private void queueRepair(Block piston, BlockFace direction, List<Block> moved) {
        if (!getConfig().getBoolean("pistons.resync-client-block-states", true)) return;
        World world = piston.getWorld();
        LinkedHashSet<BlockPos> keys = pending.computeIfAbsent(world, ignored -> new LinkedHashSet<>());
        add(keys, piston);
        add(keys, piston.getRelative(direction));
        for (Block b : moved) {
            add(keys, b);
            add(keys, b.getRelative(direction));
        }
        for (BlockPos key : new ArrayList<>(keys)) {
            Block b = world.getBlockAt(key.x, key.y, key.z);
            for (BlockFace face : BlockFace.values()) {
                if (face == BlockFace.SELF || face == BlockFace.UP || face == BlockFace.DOWN
                        || face == BlockFace.NORTH || face == BlockFace.SOUTH
                        || face == BlockFace.EAST || face == BlockFace.WEST) {
                    Block near = b.getRelative(face);
                    if (isRedstonePiston(near.getType())) add(keys, near);
                }
            }
        }
        scheduleRepair();
    }

    private void add(Set<BlockPos> keys, Block block) {
        keys.add(new BlockPos(block.getX(), block.getY(), block.getZ()));
    }

    private void scheduleRepair() {
        if (repairQueued || !isEnabled()) return;
        repairQueued = true;
        long delay = Math.max(1L, getConfig().getLong("pistons.resync-delay-ticks", 2L));
        Bukkit.getScheduler().runTaskLater(this, () -> {
            repairQueued = false;
            Map<World, List<BlockPos>> batch = new LinkedHashMap<>();
            for (var entry : pending.entrySet()) batch.put(entry.getKey(), new ArrayList<>(entry.getValue()));
            pending.clear();
            sync(batch);
            long secondDelay = Math.max(2L, getConfig().getLong("pistons.second-resync-delay-ticks", 4L));
            Bukkit.getScheduler().runTaskLater(this, () -> sync(batch), secondDelay);
            if (!pending.isEmpty()) scheduleRepair();
        }, delay);
    }

    private void sync(Map<World, List<BlockPos>> batch) {
        int chunkRadius = Math.max(2, getServer().getViewDistance() + 1);
        for (var entry : batch.entrySet()) {
            World world = entry.getKey();
            for (Player player : world.getPlayers()) {
                int pcx = player.getLocation().getBlockX() >> 4;
                int pcz = player.getLocation().getBlockZ() >> 4;
                for (BlockPos p : entry.getValue()) {
                    if (Math.abs((p.x >> 4) - pcx) > chunkRadius || Math.abs((p.z >> 4) - pcz) > chunkRadius) continue;
                    Block block = world.getBlockAt(p.x, p.y, p.z);
                    player.sendBlockChange(block.getLocation(), block.getBlockData());
                    sentUpdates++;
                }
            }
        }
    }

    private void syncNear(Player player, int radius) {
        World world = player.getWorld();
        int x0 = player.getLocation().getBlockX(), y0 = player.getLocation().getBlockY(), z0 = player.getLocation().getBlockZ();
        int minY = Math.max(world.getMinHeight(), y0 - radius), maxY = Math.min(world.getMaxHeight() - 1, y0 + radius);
        int sent = 0;
        for (int x = x0 - radius; x <= x0 + radius; x++)
            for (int y = minY; y <= maxY; y++)
                for (int z = z0 - radius; z <= z0 + radius; z++) {
                    Block b = world.getBlockAt(x, y, z);
                    if (isRedstonePiston(b.getType()) || b.getType().name().endsWith("_DOOR")
                            || b.getType().name().endsWith("_TRAPDOOR") || b.getType() == Material.CHEST
                            || b.getType() == Material.BARREL || b.getType() == Material.HOPPER
                            || b.getType() == Material.ENDER_CHEST) {
                        player.sendBlockChange(b.getLocation(), b.getBlockData());
                        sent++;
                    }
                }
        sentUpdates += sent;
        player.sendMessage("§a[IRFix] Sent " + sent + " authoritative block-state updates.");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("interactionredstonefix.admin")) {
            sender.sendMessage("§cYou do not have permission.");
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("status")) {
            sender.sendMessage("§6[IRFix] 1.2.0 | interact=" + interactCount + " inventory=" + inventoryCount
                    + " damage=" + damageCount + " break=" + breakCount + " place=" + placeCount);
            sender.sendMessage("§7pistonExtend=" + extendCount + " pistonRetract=" + retractCount
                    + " stillCancelledPhysics=" + physicsCount + " recovered=" + recoveryCount + " blockUpdates=" + sentUpdates);
            sender.sendMessage("§7watch=" + (watchedPlayer.isEmpty() ? "off" : watchedPlayer));
            return true;
        }
        if (args[0].equalsIgnoreCase("watch") && args.length > 1) {
            watchedPlayer = args[1].equalsIgnoreCase("off") ? "" : args[1];
            sender.sendMessage("§a[IRFix] Watch " + (watchedPlayer.isEmpty() ? "off" : watchedPlayer));
            return true;
        }
        if (args[0].equalsIgnoreCase("sync")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("§cRun /irfix sync in-game.");
                return true;
            }
            int radius = 4;
            if (args.length > 1) try { radius = Integer.parseInt(args[1]); } catch (NumberFormatException ignored) { }
            syncNear(player, Math.max(1, Math.min(6, radius)));
            return true;
        }
        if (args[0].equalsIgnoreCase("reload")) {
            reloadConfig();
            sender.sendMessage("§a[IRFix] Reloaded.");
            return true;
        }
        sender.sendMessage("§e/irfix [status|watch <player|off>|sync [radius]|reload]");
        return true;
    }

    private record BlockPos(int x, int y, int z) { }
}
