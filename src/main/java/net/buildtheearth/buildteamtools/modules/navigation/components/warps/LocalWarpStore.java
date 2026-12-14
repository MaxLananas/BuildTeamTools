package net.buildtheearth.buildteamtools.modules.navigation.components.warps;

import net.buildtheearth.buildteamtools.modules.navigation.components.warps.model.Warp;
import net.buildtheearth.buildteamtools.modules.navigation.components.warps.model.WarpGroup;
import net.buildtheearth.buildteamtools.modules.network.model.BuildTeam;
import net.buildtheearth.model.GeographicalCoordinate;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Server-local warps and information that the network API cannot represent. The
 * team ID prevents data from a previous API key appearing on another team's server.
 */
public class LocalWarpStore {
    private final Path path;

    public LocalWarpStore(Path path) {
        this.path = path;
    }

    public synchronized void merge(BuildTeam team) throws IOException {
        if (!Files.exists(path)) return;

        JSONObject data;
        try {
            data = new JSONObject(Files.readString(path));
        } catch (JSONException e) {
            throw new IOException("Invalid local warp data in " + path, e);
        }
        if (!team.getID().equals(data.optString("teamId"))) return;

        Map<UUID, WarpGroup> redirectedGroups = new HashMap<>();
        JSONArray groups = data.optJSONArray("groups");
        if (groups != null) {
            for (Object entry : groups) {
                if (!(entry instanceof JSONObject json)) continue;
                try {
                    UUID id = UUID.fromString(json.getString("id"));
                    if (findGroup(team, id) != null) continue;
                    if ("Other".equalsIgnoreCase(json.optString("name"))) {
                        WarpGroup existing = team.getWarpGroups().stream()
                                .filter(group -> "Other".equalsIgnoreCase(group.getName())).findFirst().orElse(null);
                        if (existing != null) {
                            redirectedGroups.put(id, existing);
                            continue;
                        }
                    }
                    WarpGroup group = new WarpGroup(id, team, json.getString("name"),
                            json.optString("description", ""), json.optInt("slot", -1),
                            json.optString("material", null));
                    group.setLocal(true);
                    team.getWarpGroups().add(group);
                } catch (RuntimeException ignored) { /* Ignore a damaged entry, not the rest of the file. */ }
            }
        }

        JSONArray warps = data.optJSONArray("warps");
        if (warps != null) {
            for (Object entry : warps) {
                if (!(entry instanceof JSONObject json)) continue;
                try {
                    UUID id = UUID.fromString(json.getString("id"));
                    if (findWarp(team, id) != null) continue;
                    String groupKey = json.optString("groupId", null);
                    UUID groupId = groupKey == null ? null : UUID.fromString(groupKey);
                    WarpGroup group = groupId == null ? null : findGroup(team, groupId);
                    if (group == null) group = redirectedGroups.get(groupId);
                    if (group == null && "Other".equalsIgnoreCase(json.optString("groupName"))) {
                        group = team.getWarpGroups().stream()
                                .filter(g -> "Other".equalsIgnoreCase(g.getName())).findFirst().orElse(null);
                    }
                    if (group == null) group = getOrCreateOtherGroup(team);

                    GeographicalCoordinate coordinate = json.has("lat") && json.has("lon")
                            ? new GeographicalCoordinate(json.getDouble("lat"), json.getDouble("lon")) : null;
                    Warp warp = new Warp(id, group, json.getString("name"), json.optString("countryCode", null),
                            json.optString("countryCodeType", null), json.optString("address", null),
                            Warp.AddressType.fromValue(json.optString("addressType", "CITY")),
                            json.optString("material", null), json.getString("world"), coordinate,
                            json.getDouble("y"), (float) json.optDouble("yaw"), (float) json.optDouble("pitch"),
                            json.optBoolean("highlight"));
                    if (json.has("x") && json.has("z")) {
                        warp.setMinecraftCoordinates(json.getDouble("x"), json.getDouble("z"));
                    } else if (coordinate == null) {
                        continue;
                    }
                    warp.setLocal(true);
                    readMetadata(warp, json);
                    group.getWarps().add(warp);
                } catch (RuntimeException ignored) { /* Ignore a damaged entry, not the rest of the file. */ }
            }
        }

        JSONObject metadata = data.optJSONObject("metadata");
        if (metadata != null) {
            for (String id : metadata.keySet()) {
                try {
                    Warp warp = findWarp(team, UUID.fromString(id));
                    if (warp != null && !warp.isLocal()) readMetadata(warp, metadata.getJSONObject(id));
                } catch (RuntimeException ignored) { /* A removed or damaged warp needs no metadata. */ }
            }
        }
    }

    public synchronized void save(BuildTeam team) throws IOException {
        JSONObject data = new JSONObject();
        data.put("teamId", team.getID());
        JSONArray groups = new JSONArray();
        JSONArray warps = new JSONArray();
        JSONObject metadata = new JSONObject();

        for (WarpGroup group : team.getWarpGroups()) {
            if (group.isLocal()) {
                groups.put(new JSONObject()
                        .put("id", group.getId().toString())
                        .put("name", group.getName())
                        .put("description", group.getDescription())
                        .put("slot", group.getSlot())
                        .put("material", group.getMaterial()));
            }
            for (Warp warp : group.getWarps()) {
                if (warp.isLocal()) {
                    JSONObject json = writeMetadata(warp)
                            .put("id", warp.getId().toString())
                            .put("groupId", group.getId().toString())
                            .put("groupName", group.getName())
                            .put("name", warp.getName())
                            .put("world", warp.getWorldName())
                            .put("y", warp.getY())
                            .put("yaw", warp.getYaw())
                            .put("pitch", warp.getPitch())
                            .put("highlight", warp.isHighlight())
                            .put("countryCode", warp.getCountryCode())
                            .put("countryCodeType", warp.getCountryCodeType())
                            .put("address", warp.getAddress())
                            .put("addressType", warp.getAddressType() == null ? null : warp.getAddressType().name())
                            .put("material", warp.getMaterial());
                    if (warp.hasMinecraftCoordinates()) {
                        json.put("x", warp.getX()).put("z", warp.getZ());
                    } else if (warp.getCoordinate() != null) {
                        json.put("lat", warp.getCoordinate().latitude())
                                .put("lon", warp.getCoordinate().longitude());
                    }
                    warps.put(json);
                } else if (warp.hasExtraInformation()) {
                    metadata.put(warp.getId().toString(), writeMetadata(warp));
                }
            }
        }
        data.put("groups", groups).put("warps", warps).put("metadata", metadata);

        Files.createDirectories(path.getParent());
        Path temporary = path.resolveSibling(path.getFileName() + ".tmp");
        try {
            Files.writeString(temporary, data.toString(2));
            try {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static JSONObject writeMetadata(Warp warp) {
        return new JSONObject()
                .put("description", warp.getDescription())
                .put("labels", new JSONArray(warp.getLabels()))
                .put("translations", new JSONObject(warp.getTranslations()))
                .put("sortIndex", warp.getSortIndex())
                .put("educational", warp.isEducational());
    }

    private static void readMetadata(Warp warp, JSONObject json) {
        warp.setDescription(json.optString("description", null));
        JSONArray labels = json.optJSONArray("labels");
        if (labels != null) {
            warp.setLabels(labels.toList().stream().filter(String.class::isInstance)
                    .map(String.class::cast).toList());
        }
        JSONObject translations = json.optJSONObject("translations");
        if (translations != null) {
            Map<String, String> values = new HashMap<>();
            for (String language : translations.keySet()) {
                if (translations.opt(language) instanceof String value) values.put(language, value);
            }
            warp.setTranslations(values);
        }
        warp.setSortIndex(json.optInt("sortIndex", Integer.MAX_VALUE));
        warp.setEducational(json.optBoolean("educational"));
    }

    private static WarpGroup getOrCreateOtherGroup(BuildTeam team) {
        for (WarpGroup group : team.getWarpGroups()) {
            if ("Other".equalsIgnoreCase(group.getName())) return group;
        }
        WarpGroup other = new WarpGroup(team, "Other", "Other warps", -1, null);
        other.setLocal(true);
        team.getWarpGroups().add(other);
        return other;
    }

    private static WarpGroup findGroup(BuildTeam team, UUID id) {
        return team.getWarpGroups().stream().filter(group -> id.equals(group.getId())).findFirst().orElse(null);
    }

    private static Warp findWarp(BuildTeam team, UUID id) {
        return team.getWarpGroups().stream().flatMap(group -> group.getWarps().stream())
                .filter(warp -> id.equals(warp.getId())).findFirst().orElse(null);
    }
}
