package net.buildtheearth.buildteamtools.modules.navigation.components.warps;

import com.alpsbte.alpslib.utils.ChatHelper;
import com.google.common.io.ByteArrayDataInput;
import com.google.common.io.ByteArrayDataOutput;
import com.google.common.io.ByteStreams;
import net.buildtheearth.OutOfProjectionBoundsException;
import net.buildtheearth.Projection;
import net.buildtheearth.buildteamtools.BuildTeamTools;
import net.buildtheearth.buildteamtools.i18n.MessageKeys;
import net.buildtheearth.buildteamtools.i18n.Messages;
import net.buildtheearth.buildteamtools.modules.ModuleComponent;
import net.buildtheearth.buildteamtools.modules.common.metrics.FeatureUsage;
import net.buildtheearth.buildteamtools.modules.common.metrics.UsageDetail;
import net.buildtheearth.buildteamtools.modules.navigation.NavUtils;
import net.buildtheearth.buildteamtools.modules.navigation.components.warps.menu.WarpEditMenu;
import net.buildtheearth.buildteamtools.modules.navigation.components.warps.menu.WarpGroupEditMenu;
import net.buildtheearth.buildteamtools.modules.navigation.components.warps.menu.WarpGroupMenu;
import net.buildtheearth.buildteamtools.modules.navigation.components.warps.menu.WarpMenu;
import net.buildtheearth.buildteamtools.modules.navigation.components.warps.model.Warp;
import net.buildtheearth.buildteamtools.modules.navigation.components.warps.model.WarpGroup;
import net.buildtheearth.buildteamtools.modules.network.NetworkModule;
import net.buildtheearth.buildteamtools.modules.network.api.NominatimAPI;
import net.buildtheearth.buildteamtools.modules.network.api.OpenStreetMapAPI;
import net.buildtheearth.buildteamtools.modules.network.api.RegionLookupResult;
import net.buildtheearth.buildteamtools.modules.network.model.BuildTeam;
import net.buildtheearth.buildteamtools.modules.network.model.Permissions;
import net.buildtheearth.buildteamtools.utils.menus.AbstractMenu;
import net.buildtheearth.model.GeographicalCoordinate;
import net.buildtheearth.model.MinecraftCoordinate;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jspecify.annotations.NonNull;

import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;

public class WarpsComponent extends ModuleComponent {

    public static final NamespacedKey WARP_COOKIE_KEY = NamespacedKey.minecraft("btt_warp");

    public WarpsComponent() {
        super("Warps");
    }

    private final WarpTour warpTour = new WarpTour();

    public WarpTour getWarpTour() {
        return warpTour;
    }

    /**
     * Stores a List of the warp operations that need to happen on join
     */
    private final HashMap<UUID, Location> warpQueue = new HashMap<>();

    /**
     * Adds a warp operation to the queue
     *
     * @param in     The ByteArray received through the PluginMessageChannel
     * @param player The player to whom the warp operation belongs
     */
    public void addWarpToQueue(@NotNull ByteArrayDataInput in, Player player) {
        if (!Permissions.checkPermission(player, Permissions.WARP_USE)) return;
        // Extracts the warp key from the plugin message
        String warpKey = in.readUTF();
        Warp warp = getWarpByKey(warpKey);

        if (warp == null) {
            player.sendMessage(Messages.component(MessageKeys.Warp.GONE));
            return;
        }

        Location targetWarpLocation = getWarpLocation(warp);
        if (targetWarpLocation == null) {
            player.sendMessage(Messages.component(MessageKeys.Warp.WORLD_MISSING, Component.text(warp.getWorldName())));
            return;
        }
        warpQueue.put(player.getUniqueId(), targetWarpLocation);
    }

    /**
     * Checks if there is a warp in the queue of the current server and teleports the player if this is the case
     *
     * @param player the player to check the queue for
     */
    public void processQueueForPlayer(Player player) {
        Location targetWarpLocation = warpQueue.remove(player.getUniqueId());
        if (!player.hasPermission(Permissions.WARP_USE)) return;
        if (targetWarpLocation == null) return;
        teleportPlayer(player, targetWarpLocation, null);
    }


    /**
     * Sends a plugin message to add the warp to the queue of the target server
     * Then switches the player to that server
     *
     * @param player The player to warp
     * @param warp   The warp to teleport the player to
     */
    public void warpPlayer(Player player, @NotNull Warp warp) {
        if (!Permissions.checkPermission(player, Permissions.WARP_USE)) return;
        // If the warp is in the same team, just teleport the player
        BuildTeam currentTeam = NetworkModule.getInstance().getBuildTeam();
        if (currentTeam != null && warp.getWarpGroup().getBuildTeam().getID().equals(currentTeam.getID())) {
            ChatHelper.logDebug("Warping player %s to warp %s", player.getName(), warp.getName());
            Location loc = getWarpLocation(warp);
            if (loc == null) {
                player.sendMessage(Messages.component(MessageKeys.Warp.WORLD_MISSING, Component.text(warp.getWorldName())));
                return;
            }
            FeatureUsage.record(UsageDetail.WARPS_TELEPORT);
            teleportPlayer(player, loc, warp.getName());
            return;
        }

        ChatHelper.logDebug("Determining switch possibility for warp %s, because it's the wrong server...", warp.getName());

        var type = NavUtils.determineSwitchPossibilityOrMsgPlayerIfNone(player, warp.getWarpGroup().getBuildTeam());

        if (type == NavUtils.NavSwitchType.NETWORK) {
            FeatureUsage.record(UsageDetail.WARPS_TELEPORT);
            // Send a plugin message to that server which adds the warp to the queue
            ByteArrayDataOutput out = ByteStreams.newDataOutput();
            out.writeUTF("UniversalWarps");
            out.writeUTF(warp.getId().toString());

            player.sendPluginMessage(BuildTeamTools.getInstance(), "btt:buildteam", out.toByteArray());

            // Switch the player to the target server
            NetworkModule.getInstance().switchServer(player, warp.getWarpGroup().getBuildTeam().getServerName());
        } else if (type == NavUtils.NavSwitchType.TRANSFER) {
            FeatureUsage.record(UsageDetail.WARPS_TELEPORT);
            ByteArrayDataOutput out = ByteStreams.newDataOutput();
            out.writeUTF(String.valueOf(warp.getId()));
            player.storeCookie(WARP_COOKIE_KEY, out.toByteArray());
            NavUtils.transferPlayer(player, warp.getWarpGroup().getBuildTeam().getIP());
        }
    }

    /** Resolves both projected and server-local warps in their actual world. */
    public static @Nullable Location getWarpLocation(@NotNull Warp warp) {
        World world = Bukkit.getWorld(warp.getWorldName());
        if (world == null) return null;
        if (warp.hasMinecraftCoordinates()) {
            return new Location(world, warp.getX(), warp.getY(), warp.getZ(), warp.getYaw(), warp.getPitch());
        }
        if (warp.getCoordinate() == null) return null;
        try {
            MinecraftCoordinate position = Projection.toMinecraft(warp.getCoordinate());
            return new Location(world, position.x(), warp.getY(), position.z(), warp.getYaw(), warp.getPitch());
        } catch (OutOfProjectionBoundsException e) {
            return null;
        }
    }

    private static void teleportPlayer(Player player, Location location, @Nullable String name) {
        player.teleportAsync(location).whenComplete((success, error) ->
                Bukkit.getScheduler().runTask(BuildTeamTools.getInstance(), () -> {
                    if (!player.isOnline()) return;
                    if (error != null || !Boolean.TRUE.equals(success)) {
                        player.sendMessage(Messages.component(MessageKeys.Warp.TELEPORT_FAILED));
                    } else if (name == null) {
                        player.sendMessage(Messages.component(MessageKeys.Warp.TELEPORT_SUCCESS));
                    } else {
                        player.sendMessage(Messages.component(MessageKeys.Warp.TELEPORT_SUCCESS_NAMED, Component.text(name)));
                    }
                }));
    }

    public static WarpGroup getOtherWarpGroup(@NonNull List<WarpGroup> groups) {
        return groups.stream().filter(warpGroup -> warpGroup.getName().equalsIgnoreCase("Other")).findFirst().orElse(null);
    }

    public static void createWarp(Player creator) {
        BuildTeam buildTeam = NetworkModule.getInstance().getBuildTeam();
        if (buildTeam == null) return;

        WarpGroup group = getOtherWarpGroup(buildTeam.getWarpGroups());
        if (group == null) group = NavUtils.createOtherWarpGroup(buildTeam);
        createWarp(creator, group, false);
    }

    public static void createLocalWarp(Player creator) {
        BuildTeam team = NetworkModule.getInstance().getBuildTeam();
        if (team == null) return;
        WarpGroup group = getOtherWarpGroup(team.getWarpGroups());
        if (group == null) group = NavUtils.createOtherWarpGroup(team);
        createWarp(creator, group, true);
    }

    /** Creates a projected warp, or a local warp in another world. */
    public static void createWarp(@NonNull Player creator, WarpGroup group) {
        createWarp(creator, group, false);
    }

    public static void createWarp(@NonNull Player creator, WarpGroup group, boolean local) {
        FeatureUsage.record(UsageDetail.WARPS_CREATE);
        Location location = creator.getLocation();
        String name = Messages.plain(creator, MessageKeys.Warp.DEFAULT_NAME, Component.text(creator.getName()));

        if (local || BuildTeamTools.getInstance().getEarthWorld() == null
                || !location.getWorld().equals(BuildTeamTools.getInstance().getEarthWorld())) {
            Warp warp = createLocalWarp(location, name, group);
            new WarpEditMenu(creator, warp, false, true);
            return;
        }

        try {
            GeographicalCoordinate coordinate = Projection.toGeo(location.getX(), location.getZ());
            newGeocodedWarp(location, name, group, coordinate, creator)
                    .thenAccept(warp -> Bukkit.getScheduler().runTask(BuildTeamTools.getInstance(), () -> {
                        if (creator.isOnline()) new WarpEditMenu(creator, warp, false, true);
                    }))
                    .exceptionally(e -> {
                        reportCreationFailure(creator, name, e);
                        return null;
                    });
        } catch (OutOfProjectionBoundsException e) {
            creator.sendMessage(Messages.component(MessageKeys.Warp.CREATE_HERE_FAILED,
                    Component.text(String.valueOf(e.getMessage()))));
        }
    }

    /** Creates a warp during migration from another warp provider. */
    public static void createWarp(@NonNull Location location, String name, WarpGroup group, Player creator)
            throws OutOfProjectionBoundsException {
        if (BuildTeamTools.getInstance().getEarthWorld() == null
                || !location.getWorld().equals(BuildTeamTools.getInstance().getEarthWorld())) {
            Warp warp = createLocalWarp(location, name, group);
            Bukkit.getScheduler().runTask(BuildTeamTools.getInstance(), () ->
                    NetworkModule.getInstance().getBuildTeam().createWarp(creator, warp, true));
            return;
        }

        GeographicalCoordinate coordinate;
        try {
            coordinate = Projection.toGeo(location.getX(), location.getZ());
        } catch (OutOfProjectionBoundsException e) {
            Warp warp = createLocalWarp(location, name, group);
            Bukkit.getScheduler().runTask(BuildTeamTools.getInstance(), () ->
                    NetworkModule.getInstance().getBuildTeam().createWarp(creator, warp, true));
            return;
        }

        newGeocodedWarp(location, name, group, coordinate, creator)
                .thenAccept(warp -> Bukkit.getScheduler().runTask(BuildTeamTools.getInstance(), () ->
                        NetworkModule.getInstance().getBuildTeam().createWarp(creator, warp, true)))
                .exceptionally(e -> {
                    reportCreationFailure(creator, name, e);
                    return null;
                });
    }

    private static Warp createLocalWarp(Location location, String name, WarpGroup group) {
        if (!group.getBuildTeam().getWarpGroups().contains(group)) {
            group.setLocal(true);
            group.getBuildTeam().getWarpGroups().add(group);
        }
        Warp warp = new Warp(group, name, null, null, null, null, null,
                location.getWorld().getName(), null, location.getY(), location.getYaw(), location.getPitch(), false);
        warp.setMinecraftCoordinates(location.getX(), location.getZ());
        return warp;
    }

    private static CompletableFuture<Warp> newGeocodedWarp(Location location, String name, WarpGroup group,
                                                            GeographicalCoordinate coordinate, Player creator) {
        return getOwnedRegionFromLocation(coordinate, creator).thenCompose(result ->
                NominatimAPI.getAddressFromCoordinatesAsync(coordinate, false)
                        .completeOnTimeout("", 5, TimeUnit.SECONDS)
                        .exceptionally(e -> "")
                        .thenApply(address -> {
                            String resolvedAddress = address == null || address.isBlank() ? null : address;
                            return new Warp(group, name, result.countryCodeCCA2(), "cca2", resolvedAddress,
                                    resolvedAddress == null ? Warp.AddressType.CITY : Warp.AddressType.CUSTOM, null,
                                    location.getWorld().getName(), coordinate, location.getY(), location.getYaw(),
                                    location.getPitch(), false);
                        }));
    }

    private static void reportCreationFailure(Player creator, String name, Throwable e) {
        Throwable cause = e.getCause() != null ? e.getCause() : e;
        Bukkit.getScheduler().runTask(BuildTeamTools.getInstance(), () ->
                creator.sendMessage(Messages.component(MessageKeys.Warp.CREATE_NAMED_FAILED,
                        Component.text(name), Component.text(String.valueOf(cause.getMessage())))));
        BuildTeamTools.getInstance().getComponentLogger().error("An error occurred while creating the warp!", e);
    }

    public void createWarpGroup(@NotNull Player creator) {
        createWarpGroup(creator, false);
    }

    public void createWarpGroup(@NotNull Player creator, boolean local) {
        // Create a default name for the warp
        String name = Messages.plain(creator, MessageKeys.Warp.DEFAULT_GROUP_NAME, Component.text(creator.getName()));
        String description = Messages.plain(creator, MessageKeys.Warp.DEFAULT_GROUP_DESCRIPTION);
        int slot = -1;

        WarpGroup warpGroup = new WarpGroup(NetworkModule.getInstance().getBuildTeam(), name, description, slot, null);
        warpGroup.setLocal(local);

        new WarpGroupEditMenu(creator, warpGroup, false, true);
    }


    // ------------------------- //
    //          GETTER           //
    // ------------------------- //

    public Warp getWarpByName(String name) {
        BuildTeam buildTeam = NetworkModule.getInstance().getBuildTeam();
        if (buildTeam == null) return null;
        return getWarpByName(buildTeam, name);
    }

    public Warp getWarpByName(@NotNull BuildTeam buildTeam, String name) {
        if (buildTeam.getWarpGroups() == null) return null;
        return buildTeam.getWarpGroups().stream().flatMap(warpGroup -> warpGroup.getWarps().stream())
                .filter(warp1 -> warp1.getName() != null && warp1.getName().equalsIgnoreCase(name)).findFirst().orElse(null);
    }

    public void processCookie(@NotNull Player player, byte[] cookie) {
        if (cookie == null || cookie.length == 0) return;
        try {
            ByteArrayDataInput in = ByteStreams.newDataInput(cookie);
            Warp warp = getWarpByKey(in.readUTF());
            if (warp == null) {
                player.sendMessage(Messages.component(MessageKeys.Warp.GONE));
                return;
            }
            ChatHelper.logDebug("Processing cookie for warp %s", warp.getName());
            warpPlayer(player, warp);
        } catch (IllegalArgumentException | IllegalStateException e) {
            player.sendMessage(Messages.component(MessageKeys.Warp.GONE));
        }
    }

    public Warp getWarpByKey(String key) {
        ChatHelper.logDebug("Retrieving warp with key %s", key);
        BuildTeam buildTeam = NetworkModule.getInstance().getBuildTeam();
        if (buildTeam == null || buildTeam.getWarpGroups() == null) return null;
        return buildTeam.getWarpGroups().stream().flatMap(warpGroup -> warpGroup.getWarps().stream())
                .filter(warp1 -> warp1.getId() != null && warp1.getId().toString().equals(key))
                .findFirst().orElse(null);
    }

    public static void openWarpMenu(@NotNull Player player) {
        BuildTeam buildTeam = NetworkModule.getInstance().getBuildTeam();
        if (buildTeam == null) return;
        openWarpMenu(player, buildTeam, null);
    }

    public static void openWarpMenu(@NotNull Player player, @NotNull BuildTeam buildTeam, @Nullable AbstractMenu menu) {
        if (buildTeam.getWarpGroups() == null) return;
        FeatureUsage.record(UsageDetail.WARPS_MENU);
        int warpGroupCount = buildTeam.getWarpGroups().size();

        switch (warpGroupCount) {
            case 0 -> {
                if (player.hasPermission(Permissions.WARP_GROUP_CREATE)
                        && buildTeam == NetworkModule.getInstance().getBuildTeam()) {
                    new WarpGroupMenu(player, buildTeam, menu != null, true, menu);
                } else {
                    player.sendMessage(Messages.component(MessageKeys.Warp.NO_WARPS_YET));
                }
            }
            case 1 -> new WarpMenu(player, buildTeam.getWarpGroups().getFirst(), null, true);
            default -> new WarpGroupMenu(player, buildTeam, menu != null, true, menu);
        }
    }

    public static @NotNull CompletableFuture<RegionLookupResult> getOwnedRegionFromLocation(
            GeographicalCoordinate coordinate,
            Player player
    ) {
        return getRegionLookupResult(coordinate, false)
                .thenCompose(result -> {
                    if (ownsRegion(result)) {
                        return CompletableFuture.completedFuture(result);
                    }

                    return getRegionLookupResult(coordinate, true)
                            .thenApply(fallbackResult -> {
                                if (!ownsRegion(fallbackResult)) {
                                    throw new CompletionException(new IllegalStateException(
                                            Messages.plain(player, MessageKeys.Warp.TEAM_DOES_NOT_OWN_COUNTRY,
                                                    Component.text(fallbackResult.regionName()))
                                    ));
                                }

                                return fallbackResult;
                            });
                });
    }

    private static @NotNull CompletableFuture<RegionLookupResult> getRegionLookupResult(
            GeographicalCoordinate coordinate,
            boolean fallbackLookup
    ) {
        return OpenStreetMapAPI.getCountryFromLocationAsync(coordinate, fallbackLookup)
                .thenApply(result -> {
                    String countryCode = result.countryCodeCCA2();
                    if (countryCode == null || countryCode.isBlank()) {
                        return new RegionLookupResult(
                                result.regionName(),
                                NavUtils.getCCA2FromCountryName(result.regionName()));
                    }
                    return result;
                });
    }

    private static boolean ownsRegion(@NonNull RegionLookupResult result) {
        return NetworkModule.getInstance().ownsRegion(
                result.regionName(),
                result.countryCodeCCA2()
        );
    }
}
