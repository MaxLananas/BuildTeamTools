package net.buildtheearth.buildteamtools.modules.navigation.components.warps.search;

import net.buildtheearth.buildteamtools.modules.navigation.components.warps.model.Warp;
import net.buildtheearth.buildteamtools.modules.navigation.components.warps.model.WarpGroup;
import net.buildtheearth.buildteamtools.modules.network.model.BuildTeam;
import net.buildtheearth.model.GeographicalCoordinate;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WarpSearchTest {
    private final BuildTeam france = team("fr", "France", "FR");
    private final BuildTeam canada = team("ca", "Canada", "CA");
    private final WarpGroup history = group(france, "Old Town");
    private final WarpGroup parks = group(france, "Parks");
    private final WarpGroup cities = group(canada, "Cities");
    private final Warp cathedral = geo(history, "Cathédrale Notre-Dame", "FR", "Paris, France");
    private final Warp garden = local(parks, "Jardin du Port", "creative");
    private final Warp montreal = geo(cities, "Notre Dame", "CA", "Montreal, Canada");

    @Test
    void searchesAccentsAndTranslatedNamesWithoutLosingOriginalNames() {
        cathedral.setTranslations(Map.of("en", "Notre Dame Cathedral Museum", "fr", "Cathédrale Notre-Dame"));
        WarpSearch search = index();

        assertEquals(List.of(cathedral), search.search("cathedrale", WarpSearch.Options.all()));
        assertEquals(List.of(cathedral), search.search("museum lang:en team:France", WarpSearch.Options.all()));
        assertEquals(List.of(cathedral), search.search("cathedrle lang:fr", WarpSearch.Options.all()));
        assertEquals(List.of(), search.search("museum lang:fr", WarpSearch.Options.all()));
    }

    @Test
    void intersectsIndexesAndFiltersByGroupLabelGeodataAndWorld() {
        cathedral.setLabels(List.of("heritage", "gothic"));
        garden.setLabels(List.of("garden", "heritage"));
        WarpSearch search = index();

        assertEquals(List.of(cathedral), search.search("notre group:\"Old Town\" label:heritage geo:France",
                WarpSearch.Options.all()));
        assertEquals(List.of(garden), search.search("jardin label:garden world:creative type:minecraft",
                WarpSearch.Options.all()));
        assertEquals(List.of(), search.search("notre label:garden", WarpSearch.Options.all()));
        assertEquals(List.of(cathedral), search.search("notre team:FR",
                new WarpSearch.Options("fr", false, WarpSearch.GeoFilter.GEOCODED)));
    }

    @Test
    void honorsSortIndexAndHighlightFiltersAcrossTeams() {
        cathedral.setSortIndex(5);
        montreal.setSortIndex(1);
        garden.setHighlight(true);
        WarpSearch search = index();

        assertEquals(List.of(montreal, cathedral), search.search("notre", WarpSearch.Options.all()));
        assertEquals(List.of(garden), search.search("highlight:true", WarpSearch.Options.all()));
        assertEquals(List.of(garden), search.search("", new WarpSearch.Options("fr", true,
                WarpSearch.GeoFilter.MINECRAFT)));
        assertEquals(List.of(), search.search("", new WarpSearch.Options("ca", true,
                WarpSearch.GeoFilter.ANY)));
    }

    private WarpSearch index() {
        return new WarpSearch(List.of(france, canada));
    }

    private static BuildTeam team(String id, String name, String tag) {
        return new BuildTeam(id, null, name, name, null, false, false, false, tag);
    }

    private static WarpGroup group(BuildTeam team, String name) {
        WarpGroup group = new WarpGroup(team, name, "", -1, null);
        team.getWarpGroups().add(group);
        return group;
    }

    private static Warp geo(WarpGroup group, String name, String code, String address) {
        Warp warp = new Warp(group, name, code, "cca2", address, Warp.AddressType.CITY, null,
                "earth", new GeographicalCoordinate(48, 2), 65, 0, 0, false);
        group.getWarps().add(warp);
        return warp;
    }

    private static Warp local(WarpGroup group, String name, String world) {
        Warp warp = new Warp(group, name, null, null, null, null, null, world, null, 70, 0, 0, false);
        warp.setMinecraftCoordinates(100.5, -40.5);
        group.getWarps().add(warp);
        return warp;
    }
}
