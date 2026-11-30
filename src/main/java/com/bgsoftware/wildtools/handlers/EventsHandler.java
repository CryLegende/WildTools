package com.bgsoftware.wildtools.handlers;

import com.bgsoftware.wildtools.WildToolsPlugin;
import com.bgsoftware.wildtools.api.objects.tools.Tool;
import com.bgsoftware.wildtools.utils.items.ToolItemStack;
import org.bukkit.event.Event;
import org.bukkit.event.EventException;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.plugin.RegisteredListener;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class EventsHandler {

    private static final List<String> PRE_DEFINED_CLAIMING_PLUGINS = Arrays.asList("AcidIsland", "ASkyBlock",
            "BentoBox", "FabledSkyBlock", "Factions", "FactionsX", "GriefPrevention", "IslandWorld", "Lands",
            "PlotSquared", "Residence", "SuperiorSkyblock2", "Villages", "WorldGuard");

    // Called by tools on every region thread and rebuilt by reloads (async): each list is replaced whole.
    private volatile List<RegisteredListener> claimingPluginsBreakMethods = Collections.emptyList();
    private volatile List<RegisteredListener> claimingPluginsPlaceMethods = Collections.emptyList();
    private volatile List<RegisteredListener> claimingPluginsInteractMethods = Collections.emptyList();
    private volatile List<RegisteredListener> globalNotifiedPluginsBreakMethods = Collections.emptyList();
    private volatile Map<Tool, List<RegisteredListener>> notifiedPluginsBreakMethodsTools = Collections.emptyMap();

    private static final WildToolsPlugin plugin = WildToolsPlugin.getPlugin();

    public EventsHandler() {

    }

    public void callBreakEvent(BlockBreakEvent blockBreakEvent, boolean claimingCheck) {
        if (claimingCheck) {
            callMethods(claimingPluginsBreakMethods, blockBreakEvent);
            return;
        }

        callMethods(globalNotifiedPluginsBreakMethods, blockBreakEvent);

        ToolItemStack toolItemStack = ToolItemStack.of(plugin.getNMSAdapter().getItemInHand(blockBreakEvent.getPlayer()));
        Tool tool = toolItemStack.getTool();
        List<RegisteredListener> getOtherPluginsMethods = notifiedPluginsBreakMethodsTools.get(tool);
        if (getOtherPluginsMethods != null)
            callMethods(getOtherPluginsMethods, blockBreakEvent);
    }

    public void callPlaceEvent(BlockPlaceEvent blockPlaceEvent) {
        callMethods(claimingPluginsPlaceMethods, blockPlaceEvent);
    }

    public void callInteractEvent(PlayerInteractEvent playerInteractEvent) {
        callMethods(claimingPluginsInteractMethods, playerInteractEvent);
    }

    private static List<RegisteredListener> getEventExecutors(HandlerList handlerList, EventPriority maxPriority,
                                                              Collection<String> whitelistedPlugins) {
        List<RegisteredListener> eventExecutors = new ArrayList<>();
        collectEventExecutors(handlerList, maxPriority, whitelistedPlugins, eventExecutors);
        eventExecutors.sort(COMPARATOR);
        return Collections.unmodifiableList(eventExecutors);
    }

    private static void collectEventExecutors(HandlerList handlerList, EventPriority maxPriority,
                                              Collection<String> whitelistedPlugins,
                                              Collection<RegisteredListener> cachedEventExecutors) {
        for (RegisteredListener registeredListener : handlerList.getRegisteredListeners()) {
            if (registeredListener.getPriority().ordinal() <= maxPriority.ordinal() &&
                    whitelistedPlugins.contains(registeredListener.getPlugin().getName())) {
                cachedEventExecutors.add(registeredListener);
            }
        }
    }

    private static final Comparator<RegisteredListener> COMPARATOR = Comparator.comparing(RegisteredListener::getPriority);

    public void loadClaimingPlugins(List<String> claimingPlugins) {
        // We want to initialize some well-known plugins for claims.
        claimingPlugins.addAll(PRE_DEFINED_CLAIMING_PLUGINS);

        claimingPluginsBreakMethods = getEventExecutors(BlockBreakEvent.getHandlerList(), EventPriority.NORMAL, claimingPlugins);
        claimingPluginsPlaceMethods = getEventExecutors(BlockPlaceEvent.getHandlerList(), EventPriority.NORMAL, claimingPlugins);
        claimingPluginsInteractMethods = getEventExecutors(PlayerInteractEvent.getHandlerList(), EventPriority.NORMAL, claimingPlugins);
    }

    public void loadNotifiedPlugins(List<String> otherPlugins) {
        globalNotifiedPluginsBreakMethods = getNotifiedPluginListeners(otherPlugins);
        loadNotifiedForTools();
    }

    public void loadNotifiedForTools() {
        Map<Tool, List<RegisteredListener>> notifiedPluginsBreakMethodsTools = new HashMap<>();
        plugin.getToolsManager().getTools().stream()
                .filter(tool -> !tool.getNotifiedPlugins().isEmpty())
                .forEach(tool -> {
                    List<RegisteredListener> notifiedPlugins = getNotifiedPluginListeners(tool.getNotifiedPlugins());
                    if (!notifiedPlugins.isEmpty())
                        notifiedPluginsBreakMethodsTools.put(tool, notifiedPlugins);
                });
        this.notifiedPluginsBreakMethodsTools = notifiedPluginsBreakMethodsTools;
    }

    private static List<RegisteredListener> getNotifiedPluginListeners(Collection<String> notifiedPlugins) {
        Set<RegisteredListener> cachedListenerMethodsSet = new LinkedHashSet<>();
        collectEventExecutors(BlockBreakEvent.getHandlerList(), EventPriority.MONITOR, notifiedPlugins, cachedListenerMethodsSet);

        List<RegisteredListener> cachedListenerMethods = new ArrayList<>(cachedListenerMethodsSet);
        cachedListenerMethods.sort(COMPARATOR);
        return Collections.unmodifiableList(cachedListenerMethods);
    }

    private static void callMethods(List<RegisteredListener> registeredListeners, Event event) {
        registeredListeners.forEach(registeredListener -> {
            try {
                registeredListener.callEvent(event);
            } catch (EventException error) {
                // TODO
            }
        });
    }

}
