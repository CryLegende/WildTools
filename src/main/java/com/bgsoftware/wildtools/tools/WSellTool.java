package com.bgsoftware.wildtools.tools;

import com.bgsoftware.wildtools.Locale;
import com.bgsoftware.wildtools.SellWandLogger;
import com.bgsoftware.wildtools.api.events.SellWandUseEvent;
import com.bgsoftware.wildtools.api.hooks.SellInfo;
import com.bgsoftware.wildtools.api.hooks.SoldItem;
import com.bgsoftware.wildtools.api.objects.ToolMode;
import com.bgsoftware.wildtools.api.objects.tools.SellTool;
import com.bgsoftware.wildtools.utils.BukkitUtils;
import com.bgsoftware.wildtools.utils.math.NumberUtils;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.EnumMap;
import java.util.Map;

public class WSellTool extends WTool implements SellTool {

    public WSellTool(Material type, String name) {
        super(type, name, ToolMode.SELL);
    }

    @Override
    public boolean onBlockInteract(PlayerInteractEvent e) {
        if (!plugin.getProviders().hasEconomyProvider()) {
            e.getPlayer().sendMessage(ChatColor.RED + "You tried to use a sell-wand, but the server doesn't have Vault installed. " +
                    "Please contact the server administrators if you believe that this is an error.");
            return false;
        }

        if (!BukkitUtils.canInteractBlock(e.getPlayer(), e.getClickedBlock(), e.getItem()))
            return false;

        BlockState blockState = e.getClickedBlock().getState();

        if (!plugin.getProviders().isContainer(blockState)) {
            Locale.INVALID_CONTAINER_SELL_WAND.send(e.getPlayer());
            return false;
        }

        Inventory inventory = blockState instanceof InventoryHolder ? ((InventoryHolder) blockState).getInventory() : null;

        SellInfo sellInfo = plugin.getProviders().sellContainer(blockState, inventory, e.getPlayer());

        Map<Integer, SoldItem> toSell = sellInfo.getSoldItems();
        double totalEarnings = sellInfo.getTotalEarnings();
        double multiplier = getMultiplier();

        String message = toSell.isEmpty() ? Locale.NO_SELL_ITEMS.getMessage() : Locale.SOLD_CHEST.getMessage();

        SellWandUseEvent sellWandUseEvent = new SellWandUseEvent(e.getPlayer(), blockState, totalEarnings,
                multiplier, message == null ? "" : message);
        Bukkit.getPluginManager().callEvent(sellWandUseEvent);

        if (sellWandUseEvent.isCancelled())
            return false;

        multiplier = sellWandUseEvent.getMultiplier();
        totalEarnings = sellWandUseEvent.getPrice() * multiplier;

        plugin.getProviders().getEconomyProvider().depositPlayer(e.getPlayer(), totalEarnings);

        plugin.getProviders().removeContainer(blockState, inventory, sellInfo);

        //noinspection all
        message = sellWandUseEvent.getMessage().replace("{0}", NumberUtils.format(totalEarnings))
                .replace("{1}", multiplier != 1 && Locale.MULTIPLIER.getMessage() != null ? Locale.MULTIPLIER.getMessage(multiplier) : "");

        if (!toSell.isEmpty())
            reduceDurablility(e.getPlayer(), 1, e.getItem());

        if (SellWandLogger.isEnabled())
            logSale(e.getPlayer().getName(), e.getClickedBlock(), toSell, multiplier);

        if (!message.isEmpty())
            e.getPlayer().sendMessage(message);

        return true;
    }

    private static void logSale(String playerName, Block soldContainer, Map<Integer, SoldItem> soldItems, double multiplier) {
        String from = " from " + soldContainer.getWorld().getName() + "," + soldContainer.getX() + "," +
                soldContainer.getY() + "," + soldContainer.getZ() + " for $";
        String end = " (Multiplier: " + multiplier + ")";

        if (!SellWandLogger.isGroupItems()) {
            for (SoldItem soldItem : soldItems.values()) {
                SellWandLogger.log(playerName + " sold x" + soldItem.getItem().getAmount() + " " +
                        soldItem.getItem().getType() + from + soldItem.getPrice() + end);
            }
            return;
        }

        // One line per item type: a big chest gives thousands of stacks of the same few items.
        Map<Material, double[]> totals = new EnumMap<>(Material.class);
        for (SoldItem soldItem : soldItems.values()) {
            double[] total = totals.computeIfAbsent(soldItem.getItem().getType(), type -> new double[2]);
            total[0] += soldItem.getItem().getAmount();
            total[1] += soldItem.getPrice();
        }

        for (Map.Entry<Material, double[]> entry : totals.entrySet()) {
            SellWandLogger.log(playerName + " sold x" + (long) entry.getValue()[0] + " " + entry.getKey() + from +
                    String.format(java.util.Locale.ROOT, "%.2f", entry.getValue()[1]) + end);
        }
    }

}
