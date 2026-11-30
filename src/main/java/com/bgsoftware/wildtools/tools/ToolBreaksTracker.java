package com.bgsoftware.wildtools.tools;

import org.bukkit.entity.Player;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Players whose tool is breaking or clicking blocks right now: the events the tool fires itself are not handled
 * again. A concurrent set instead of player metadata, whose store takes one lock for the whole server on every
 * block break and click of every player.
 */
public class ToolBreaksTracker {

    private static final Set<UUID> trackedPlayers = ConcurrentHashMap.newKeySet();

    private ToolBreaksTracker() {

    }

    public static void trackPlayer(Player player) {
        trackedPlayers.add(player.getUniqueId());
    }

    public static boolean containsPlayer(Player player) {
        return !trackedPlayers.isEmpty() && trackedPlayers.contains(player.getUniqueId());
    }

    public static void removePlayer(Player player) {
        trackedPlayers.remove(player.getUniqueId());
    }

}
