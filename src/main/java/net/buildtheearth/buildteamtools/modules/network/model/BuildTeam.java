package net.buildtheearth.buildteamtools.modules.network.model;

import lombok.Getter;
import lombok.Setter;
import net.buildtheearth.buildteamtools.BuildTeamTools;
import net.buildtheearth.buildteamtools.i18n.MessageKeys;
import net.buildtheearth.buildteamtools.i18n.Messages;
import net.buildtheearth.buildteamtools.modules.navigation.NavigationModule;
import net.buildtheearth.buildteamtools.modules.navigation.NavUtils;
import net.buildtheearth.buildteamtools.modules.navigation.components.warps.model.Warp;
import net.buildtheearth.buildteamtools.modules.navigation.components.warps.model.WarpGroup;
import net.buildtheearth.buildteamtools.modules.network.NetworkModule;
import net.buildtheearth.buildteamtools.modules.network.api.API;
import net.buildtheearth.buildteamtools.modules.network.api.NetworkAPI;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jspecify.annotations.NonNull;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class BuildTeam {

    @Getter
    private final String ID;
    @Getter
    private final String IP;
    @Getter
    private final String configuredMainServerIP;
    @Getter
    private final String name;
    @Getter
    private final String blankName;
    @Getter
    private final String serverName;
    @Getter
    @Setter
    private boolean isConnected;
    @Getter
    private final boolean hasBTToolsInstalled;
    @Getter
    private final List<Region> regions;
    @Getter
    private final List<WarpGroup> warpGroups;
    @Getter
    private final boolean allowsTransfers;
    @Getter
    private final String tag;
    @Getter
    private final boolean networkMappingMismatch;


    public BuildTeam(String ID, String serverIP, String name, String blankName, String serverName,
                     boolean isConnected, boolean hasBTToolsInstalled, boolean allowsTransfers, String tag) {
        this.ID = ID;
        this.name = name;
        this.blankName = blankName;
        this.serverName = serverName;
        this.configuredMainServerIP = serverIP;
        this.networkMappingMismatch = isConnected && serverIP != null && serverName == null;
        // We need to verify the Data manually, because NwApi is quite scuffed
        this.isConnected = isConnected && (serverName != null && !serverName.isEmpty());
        this.hasBTToolsInstalled = hasBTToolsInstalled;

        this.regions = new ArrayList<>();
        this.warpGroups = new ArrayList<>();
        this.allowsTransfers = allowsTransfers;
        this.tag = tag;

        if (isConnected && (NetworkModule.getInstance() == null ||
                (NetworkModule.getInstance().getBuildTeam() != null && NetworkModule.getInstance().getBuildTeam().isConnected())))
            this.IP = null;
        else
            this.IP = (!isConnected) ? serverIP : tag.toLowerCase() + ".buildtheearth.net";
    }

    public void createWarp(Player creator, @NonNull Warp warp) {
        createWarp(creator, warp, false);
    }

    public void createWarp(@NonNull Player creator, @NonNull Warp warp, boolean reducedMessages) {
        if (!warp.getWarpGroup().getBuildTeam().getID().equals(this.getID())) {
            creator.sendMessage(Messages.component(
                    MessageKeys.Network.WARP_CREATE_OWN_TEAM, Component.text(warp.getName())));
            return;
        }

        if (warp.getWarpGroup().isLocal()) warp.setLocal(true);
        if (!warpGroups.contains(warp.getWarpGroup())) {
            if (warp.isLocal()) warp.getWarpGroup().setLocal(true);
            warpGroups.add(warp.getWarpGroup());
        }
        warp.getWarpGroup().getWarps().add(warp);
        if (warp.isLocal()) {
            if (!saveLocalWarps(creator, MessageKeys.Network.WARP_CREATE_SYNC_FAILED, warp.getName())) {
                warp.getWarpGroup().getWarps().remove(warp);
                return;
            }
            if (!reducedMessages) creator.sendMessage(Messages.component(
                    MessageKeys.Network.WARP_CREATE_SUCCESS, Component.text(warp.getName())));
            refreshBluemapMarkers();
            return;
        }
        if (!reducedMessages) {
            creator.sendMessage(Messages.component(
                    MessageKeys.Network.WARP_CREATE_SUCCESS, Component.text(warp.getName())));
        }

        NetworkAPI.createWarp(warp, new API.ApiResponseCallback() {
            @Override
            public void onResponse(String response) {
                if (warp.hasExtraInformation()) saveLocalWarps(creator, MessageKeys.Network.WARP_CREATE_SYNC_FAILED, warp.getName());
                NetworkModule.getInstance().updateCache().thenRun(() -> refreshBluemapMarkers()).exceptionally(e -> {
                    BuildTeamTools.getInstance().getComponentLogger().warn("Failed to update cache after warp creation.", e);
                    return null;
                });
            }

            @Override
            public void onFailure(IOException e) {
                warp.getWarpGroup().getWarps().remove(warp);
                creator.sendMessage(Messages.component(
                        MessageKeys.Network.WARP_CREATE_SYNC_FAILED, Component.text(warp.getName())));
                BuildTeamTools.getInstance().getComponentLogger().error("Failed to create warp via API", e);
            }
        });
    }

    public void createWarpGroup(Player creator, WarpGroup warpGroup) {
        // Check if the team owns that warp group
        if (!warpGroup.getBuildTeam().getID().equals(this.getID())) {
            creator.sendMessage(Messages.component(MessageKeys.Network.WARP_GROUP_CREATE_OWN_TEAM));
            return;
        }

        this.warpGroups.add(warpGroup);
        if (warpGroup.isLocal()) {
            if (!saveLocalWarps(creator, MessageKeys.Network.WARP_GROUP_CREATE_SYNC_FAILED, warpGroup.getName())) {
                warpGroups.remove(warpGroup);
                return;
            }
            creator.sendMessage(Messages.component(
                    MessageKeys.Network.WARP_GROUP_CREATE_SUCCESS, Component.text(warpGroup.getName())));
            return;
        }
        creator.sendMessage(Messages.component(
                MessageKeys.Network.WARP_GROUP_CREATE_SUCCESS, Component.text(warpGroup.getName())));

        NetworkAPI.createWarpGroup(warpGroup, new API.ApiResponseCallback() {
            @Override
            public void onResponse(String response) {
                NetworkModule.getInstance().updateCache()
                        .thenRun(() -> refreshBluemapMarkers())
                        .exceptionally(e -> {
                            BuildTeamTools.getInstance().getComponentLogger()
                                    .warn("Failed to update cache after warp group creation.", e);
                    return null;
                });
            }

            @Override
            public void onFailure(IOException e) {
                warpGroups.remove(warpGroup);
                creator.sendMessage(Messages.component(
                        MessageKeys.Network.WARP_GROUP_CREATE_SYNC_FAILED, Component.text(warpGroup.getName())));
                BuildTeamTools.getInstance().getComponentLogger().error("Failed to create warp group via API", e);
            }
        });
    }


    public void updateWarp(Player updater, Warp warp) {
        // Check if the team owns that warp
        if (!warp.getWarpGroup().getBuildTeam().getID().equals(this.getID())) {
            updater.sendMessage(Messages.component(MessageKeys.Network.WARP_UPDATE_OWN_TEAM));
            return;
        }

        // The edit menu can change the group without moving the warp in its in-memory list.
        for (WarpGroup group : warpGroups) {
            if (group != warp.getWarpGroup()) group.getWarps().remove(warp);
        }
        if (!warp.getWarpGroup().getWarps().contains(warp)) warp.getWarpGroup().getWarps().add(warp);

        if (warp.isLocal()) {
            if (saveLocalWarps(updater, MessageKeys.Network.WARP_UPDATE_SYNC_FAILED, warp.getName())) {
                updater.sendMessage(Messages.component(
                        MessageKeys.Network.WARP_UPDATE_SUCCESS, Component.text(warp.getName())));
                refreshBluemapMarkers();
            }
            return;
        }
        updater.sendMessage(Messages.component(
                MessageKeys.Network.WARP_UPDATE_SUCCESS, Component.text(warp.getName())));

        NetworkAPI.updateWarp(warp, new API.ApiResponseCallback() {
            @Override
            public void onResponse(String response) {
                saveLocalWarps(updater, MessageKeys.Network.WARP_UPDATE_SYNC_FAILED, warp.getName());
                NetworkModule.getInstance().updateCache().thenRun(() -> refreshBluemapMarkers()).exceptionally(e -> {
                    BuildTeamTools.getInstance().getComponentLogger().warn("Failed to update cache after warp update.", e);
                    return null;
                });
            }

            @Override
            public void onFailure(IOException e) {
                updater.sendMessage(Messages.component(
                        MessageKeys.Network.WARP_UPDATE_SYNC_FAILED, Component.text(warp.getName())));
                BuildTeamTools.getInstance().getComponentLogger().error("Failed to update warp via API", e);
            }
        });
    }

    public void updateWarpGroup(Player updater, WarpGroup warpGroup) {
        // Check if the team owns that warp group
        if (!warpGroup.getBuildTeam().getID().equals(this.getID())) {
            updater.sendMessage(Messages.component(MessageKeys.Network.WARP_GROUP_UPDATE_OWN_TEAM));
            return;
        }

        if (warpGroup.isLocal()) {
            if (saveLocalWarps(updater, MessageKeys.Network.WARP_GROUP_UPDATE_SYNC_FAILED, warpGroup.getName())) {
                updater.sendMessage(Messages.component(
                        MessageKeys.Network.WARP_GROUP_UPDATE_SUCCESS, Component.text(warpGroup.getName())));
                refreshBluemapMarkers();
            }
            return;
        }
        updater.sendMessage(Messages.component(
                MessageKeys.Network.WARP_GROUP_UPDATE_SUCCESS, Component.text(warpGroup.getName())));

        NetworkAPI.updateWarpGroup(warpGroup, new API.ApiResponseCallback() {
            @Override
            public void onResponse(String response) {
                NetworkModule.getInstance().updateCache().thenRun(() -> refreshBluemapMarkers()).exceptionally(e -> {
                    BuildTeamTools.getInstance().getComponentLogger().warn("Failed to update cache after warp group update.", e);
                    return null;
                });
            }

            @Override
            public void onFailure(IOException e) {
                updater.sendMessage(Messages.component(
                        MessageKeys.Network.WARP_GROUP_UPDATE_SYNC_FAILED, Component.text(warpGroup.getName())));
                BuildTeamTools.getInstance().getComponentLogger().error("Failed to update warp group via API", e);
            }
        });
    }

    public void deleteWarp(Player deleter, Warp warp) {
        // Check if the team owns that warp
        if (!warp.getWarpGroup().getBuildTeam().getID().equals(this.getID())) {
            deleter.sendMessage(Messages.component(MessageKeys.Network.WARP_DELETE_OWN_TEAM));
            return;
        }

        warp.getWarpGroup().getWarps().remove(warp);
        if (warp.isLocal()) {
            if (!saveLocalWarps(deleter, MessageKeys.Network.WARP_DELETE_SYNC_FAILED, warp.getName())) {
                warp.getWarpGroup().getWarps().add(warp);
                return;
            }
            deleter.sendMessage(Messages.component(
                    MessageKeys.Network.WARP_DELETE_SUCCESS, Component.text(warp.getName())));
            refreshBluemapMarkers();
            return;
        }
        deleter.sendMessage(Messages.component(
                MessageKeys.Network.WARP_DELETE_SUCCESS, Component.text(warp.getName())));

        NetworkAPI.deleteWarp(warp, new API.ApiResponseCallback() {
            @Override
            public void onResponse(String response) {
                saveLocalWarps(deleter, MessageKeys.Network.WARP_DELETE_SYNC_FAILED, warp.getName());
                NetworkModule.getInstance().updateCache().thenRun(() -> refreshBluemapMarkers()).exceptionally(e -> {
                    BuildTeamTools.getInstance().getComponentLogger().warn("Failed to update cache after warp deletion.", e);
                    return null;
                });
            }

            @Override
            public void onFailure(IOException e) {
                warp.getWarpGroup().getWarps().add(warp);
                deleter.sendMessage(Messages.component(
                        MessageKeys.Network.WARP_DELETE_SYNC_FAILED, Component.text(warp.getName())));
                BuildTeamTools.getInstance().getComponentLogger().error("Failed to delete warp via API", e);
            }
        });
    }

    public void deleteWarpGroup(Player deleter, WarpGroup warpGroup, boolean deleteWarps) {
        if (!warpGroup.getBuildTeam().getID().equals(this.getID())) {
            deleter.sendMessage(Messages.component(MessageKeys.Network.WARP_GROUP_DELETE_OWN_TEAM));
            return;
        }

        if (warpGroup.isLocal()) {
            deleteLocalWarpGroup(deleter, warpGroup, deleteWarps);
            return;
        }

        if (deleteWarps) {
            for (Warp warp : new ArrayList<>(warpGroup.getWarps())) deleteWarp(deleter, warp);
        } else if (!warpGroup.getWarps().isEmpty()) {
            WarpGroup other = warpGroups.stream()
                    .filter(group -> group != warpGroup && "Other".equalsIgnoreCase(group.getName()))
                    .findFirst().orElse(null);
            if (other == null) {
                other = NavUtils.createOtherWarpGroup(this);
                other.setLocal(true);
                warpGroups.add(other);
            }
            for (Warp warp : new ArrayList<>(warpGroup.getWarps())) {
                if (warp.isLocal()) {
                    warpGroup.getWarps().remove(warp);
                    warp.setWarpGroup(other);
                    other.getWarps().add(warp);
                }
            }
        }

        this.warpGroups.remove(warpGroup);
        saveLocalWarps(deleter, MessageKeys.Network.WARP_GROUP_DELETE_SYNC_FAILED, warpGroup.getName());
        deleter.sendMessage(Messages.component(
                MessageKeys.Network.WARP_GROUP_DELETE_SUCCESS, Component.text(warpGroup.getName())));

        NetworkAPI.deleteWarpGroup(warpGroup, new API.ApiResponseCallback() {
            @Override
            public void onResponse(String response) {
                NetworkModule.getInstance().updateCache().thenRun(() -> refreshBluemapMarkers()).exceptionally(e -> {
                    BuildTeamTools.getInstance().getComponentLogger().warn("Failed to update cache after warp group deletion.",
                            e);
                    return null;
                });
            }

            @Override
            public void onFailure(IOException e) {
                warpGroups.add(warpGroup);
                deleter.sendMessage(Messages.component(
                        MessageKeys.Network.WARP_GROUP_DELETE_SYNC_FAILED, Component.text(warpGroup.getName())));
                BuildTeamTools.getInstance().getComponentLogger().error("Failed to delete warp group via API", e);
            }
        });
    }
    private void deleteLocalWarpGroup(Player deleter, WarpGroup group, boolean deleteWarps) {
        List<Warp> contents = new ArrayList<>(group.getWarps());
        WarpGroup other = null;
        boolean createdOther = false;
        if (!deleteWarps && !contents.isEmpty()) {
            other = warpGroups.stream()
                    .filter(candidate -> candidate != group && "Other".equalsIgnoreCase(candidate.getName()))
                    .findFirst().orElse(null);
            if (other == null) {
                other = NavUtils.createOtherWarpGroup(this);
                other.setLocal(true);
                warpGroups.add(other);
                createdOther = true;
            }
            for (Warp warp : contents) {
                group.getWarps().remove(warp);
                warp.setWarpGroup(other);
                other.getWarps().add(warp);
            }
        } else if (deleteWarps) {
            group.getWarps().clear();
        }
        warpGroups.remove(group);
        if (!saveLocalWarps(deleter, MessageKeys.Network.WARP_GROUP_DELETE_SYNC_FAILED, group.getName())) {
            warpGroups.add(group);
            if (deleteWarps) group.getWarps().addAll(contents);
            else if (other != null) {
                other.getWarps().removeAll(contents);
                group.getWarps().addAll(contents);
                for (Warp warp : contents) warp.setWarpGroup(group);
                if (createdOther) warpGroups.remove(other);
            }
            return;
        }
        deleter.sendMessage(Messages.component(
                MessageKeys.Network.WARP_GROUP_DELETE_SUCCESS, Component.text(group.getName())));
        refreshBluemapMarkers();
    }

    private boolean saveLocalWarps(Player sender, String errorKey, String name) {
        try {
            NetworkModule.getInstance().getLocalWarpStore().save(this);
            return true;
        } catch (IOException e) {
            if (Bukkit.isPrimaryThread()) {
                sender.sendMessage(Messages.component(errorKey, Component.text(name)));
            } else {
                Bukkit.getScheduler().runTask(BuildTeamTools.getInstance(), () ->
                        sender.sendMessage(Messages.component(errorKey, Component.text(name))));
            }
            BuildTeamTools.getInstance().getComponentLogger().error("Failed to save local warp data", e);
            return false;
        }
    }

    /**
     * Refreshes BlueMap markers for all warp groups.
     * <p>
     * This method is called after any warp or warp group is created, updated, or deleted
     * to ensure the BlueMap display stays in sync with the current state.
     * </p>
     */
    private void refreshBluemapMarkers() {
        if (NavigationModule.getInstance() == null
                || NavigationModule.getInstance().getBluemapComponent() == null
                || !NavigationModule.getInstance().getBluemapComponent().isEnabled()) return;
        if (!Bukkit.isPrimaryThread()) {
            Bukkit.getScheduler().runTask(BuildTeamTools.getInstance(), this::refreshBluemapMarkers);
            return;
        }
        NavigationModule.getInstance().getBluemapComponent().refreshAllMarkers();
    }

}
