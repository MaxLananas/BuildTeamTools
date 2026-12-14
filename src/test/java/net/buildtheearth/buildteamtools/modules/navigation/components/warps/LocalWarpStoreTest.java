package net.buildtheearth.buildteamtools.modules.navigation.components.warps;

import net.buildtheearth.buildteamtools.modules.navigation.components.warps.model.Warp;
import net.buildtheearth.buildteamtools.modules.navigation.components.warps.model.WarpGroup;
import net.buildtheearth.buildteamtools.modules.network.model.BuildTeam;
import net.buildtheearth.model.GeographicalCoordinate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalWarpStoreTest {
    @TempDir Path directory;

    @Test
    void roundTripsMinecraftWarpsGroupsAndAdditionalInformation() throws IOException {
        LocalWarpStore store = new LocalWarpStore(directory.resolve("modules/navigation/warps-local.json"));
        BuildTeam original = team("fr");
        WarpGroup networkGroup = group(original, "History", false);
        WarpGroup localGroup = group(original, "Other", true);
        Warp networkWarp = geo(networkGroup, "Bridge");
        networkWarp.setDescription("Built in 1889");
        networkWarp.setLabels(List.of("history", "engineering"));
        networkWarp.setTranslations(Map.of("fr", "Pont"));
        networkWarp.setSortIndex(2);
        networkWarp.setEducational(true);

        Warp localWarp = new Warp(localGroup, "Workshop", null, null, "Lesson", Warp.AddressType.CUSTOM,
                "BOOK", "creative", null, 72.5, 12, 30, true);
        localWarp.setMinecraftCoordinates(100.25, -20.75);
        localWarp.setDescription("Watch and try it yourself");
        localGroup.getWarps().add(localWarp);
        store.save(original);

        BuildTeam reloaded = team("fr");
        WarpGroup reloadedGroup = new WarpGroup(networkGroup.getId(), reloaded, "History", "", -1, null);
        reloaded.getWarpGroups().add(reloadedGroup);
        Warp reloadedNetwork = new Warp(networkWarp.getId(), reloadedGroup, "Bridge", "FR", "cca2",
                null, Warp.AddressType.CITY, null, "earth", new GeographicalCoordinate(48, 2), 70, 0, 0, false);
        reloadedGroup.getWarps().add(reloadedNetwork);

        store.merge(reloaded);
        store.merge(reloaded);

        assertEquals("Built in 1889", reloadedNetwork.getDescription());
        assertEquals(List.of("history", "engineering"), reloadedNetwork.getLabels());
        assertEquals("Pont", reloadedNetwork.getTranslations().get("fr"));
        assertEquals(2, reloadedNetwork.getSortIndex());
        assertTrue(reloadedNetwork.isEducational());
        assertEquals(2, reloaded.getWarpGroups().size());
        Warp restored = reloaded.getWarpGroups().get(1).getWarps().getFirst();
        assertEquals(localWarp.getId(), restored.getId());
        assertEquals("creative", restored.getWorldName());
        assertTrue(restored.isLocal());
        assertTrue(restored.isHighlight());
        assertTrue(restored.hasMinecraftCoordinates());
        assertEquals(Double.valueOf(100.25), restored.getX());
        assertEquals(Double.valueOf(-20.75), restored.getZ());
        assertEquals("Watch and try it yourself", restored.getDescription());
        assertFalse(reloadedNetwork.isLocal());
    }

    @Test
    void ignoresDataFromAnotherTeamAndHandlesDeletedWarpMetadata() throws IOException {
        Path file = directory.resolve("warps.json");
        LocalWarpStore store = new LocalWarpStore(file);
        BuildTeam original = team("original");
        WarpGroup group = group(original, "Old Town", true);
        Warp warp = geo(group, "One");
        warp.setLocal(true);
        store.save(original);

        BuildTeam unrelated = team("unrelated");
        store.merge(unrelated);
        assertTrue(unrelated.getWarpGroups().isEmpty());

        group.getWarps().clear();
        original.getWarpGroups().clear();
        store.save(original);
        BuildTeam reloaded = team("original");
        store.merge(reloaded);
        assertTrue(reloaded.getWarpGroups().isEmpty());
    }

    @Test
    void invalidFileDoesNotDestroyExistingData() throws IOException {
        Path file = directory.resolve("warps.json");
        Files.writeString(file, "not json");
        LocalWarpStore store = new LocalWarpStore(file);
        BuildTeam team = team("fr");
        assertThrows(IOException.class, () -> store.merge(team));
        assertEquals("not json", Files.readString(file));
    }

    private static BuildTeam team(String id) {
        return new BuildTeam(id, null, "France", "France", null, false, false, false, "FR");
    }

    private static WarpGroup group(BuildTeam team, String name, boolean local) {
        WarpGroup group = new WarpGroup(team, name, "", -1, null);
        group.setLocal(local);
        team.getWarpGroups().add(group);
        return group;
    }

    private static Warp geo(WarpGroup group, String name) {
        Warp warp = new Warp(group, name, "FR", "cca2", null, Warp.AddressType.CITY,
                null, "earth", new GeographicalCoordinate(48, 2), 70, 0, 0, false);
        group.getWarps().add(warp);
        return warp;
    }
}
