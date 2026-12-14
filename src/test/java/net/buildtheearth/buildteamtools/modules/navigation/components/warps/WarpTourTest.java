package net.buildtheearth.buildteamtools.modules.navigation.components.warps;

import net.buildtheearth.buildteamtools.modules.navigation.components.warps.model.Warp;
import net.buildtheearth.buildteamtools.modules.navigation.components.warps.model.WarpGroup;
import net.buildtheearth.buildteamtools.modules.network.model.BuildTeam;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WarpTourTest {
    @Test
    void usesSortIndexAcrossGroupsAndCanLimitTourToOneGroup() {
        BuildTeam team = new BuildTeam("team", null, "Team", "Team", null, false, false, false, "T");
        WarpGroup firstGroup = new WarpGroup(team, "First", "", -1, null);
        WarpGroup secondGroup = new WarpGroup(team, "Second", "", -1, null);
        team.getWarpGroups().addAll(List.of(firstGroup, secondGroup));
        Warp a = local(firstGroup, "A", 3);
        Warp b = local(secondGroup, "B", 1);
        Warp c = local(firstGroup, "C", 2);

        assertEquals(List.of(b, c, a), WarpTour.orderedWarps(team, ""));
        assertEquals(List.of(c, a), WarpTour.orderedWarps(team, firstGroup.getId().toString()));
        assertEquals(List.of(), WarpTour.orderedWarps(team, "missing"));
    }

    @Test
    void doesNotSendLocalWarpsToTheNetworkApi() {
        BuildTeam team = new BuildTeam("team", null, "Team", "Team", null, false, false, false, "T");
        WarpGroup group = new WarpGroup(team, "local", "", -1, null);
        Warp warp = local(group, "Workshop", 0);
        assertThrows(IllegalStateException.class, warp::toJSON);
    }

    private static Warp local(WarpGroup group, String name, int order) {
        Warp warp = new Warp(group, name, null, null, null, null, null, "creative", null, 64, 0, 0, false);
        warp.setMinecraftCoordinates(3, 4);
        warp.setSortIndex(order);
        group.getWarps().add(warp);
        return warp;
    }
}
