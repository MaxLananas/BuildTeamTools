package net.buildtheearth.buildteamtools.modules.navigation.components.warps;

import com.google.common.io.ByteArrayDataInput;
import com.google.common.io.ByteArrayDataOutput;
import com.google.common.io.ByteStreams;
import net.buildtheearth.buildteamtools.i18n.MessageKeys;
import net.buildtheearth.buildteamtools.i18n.Messages;
import net.buildtheearth.buildteamtools.modules.common.metrics.FeatureUsage;
import net.buildtheearth.buildteamtools.modules.common.metrics.UsageDetail;
import net.buildtheearth.buildteamtools.modules.navigation.components.warps.menu.WarpDetailsMenu;
import net.buildtheearth.buildteamtools.modules.navigation.components.warps.model.Warp;
import net.buildtheearth.buildteamtools.modules.navigation.components.warps.model.WarpGroup;
import net.buildtheearth.buildteamtools.modules.network.NetworkModule;
import net.buildtheearth.buildteamtools.modules.network.model.BuildTeam;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A tour follows the team's sort index; its cursor survives a server transfer. */
public class WarpTour {
    public static final NamespacedKey COOKIE_KEY = NamespacedKey.minecraft("btt_warp_tour");
    private final Map<UUID, State> sessions = new HashMap<>();

    private record State(String teamId, String groupId, int index) { }

    public void start(Player player, BuildTeam team, WarpGroup group) {
        State state = new State(team.getID(), group == null ? "" : group.getId().toString(), 0);
        if (orderedWarps(team, state.groupId()).isEmpty()) {
            player.sendMessage(Messages.component(MessageKeys.Warp.NO_WARP_AVAILABLE));
            return;
        }
        sessions.put(player.getUniqueId(), state);
        store(player, state);
        FeatureUsage.record(UsageDetail.WARPS_TOUR);
        showCurrent(player, state);
    }

    public void next(Player player) {
        State state = sessions.get(player.getUniqueId());
        if (state == null) {
            player.sendMessage(Messages.component(MessageKeys.Warp.Tour.NOT_STARTED));
            return;
        }
        BuildTeam team = NetworkModule.getInstance().getBuildTeamByID(state.teamId());
        if (team == null) {
            stop(player);
            return;
        }
        State next = new State(state.teamId(), state.groupId(), state.index() + 1);
        if (next.index() >= orderedWarps(team, state.groupId()).size()) {
            stop(player);
            player.sendMessage(Messages.component(MessageKeys.Warp.Tour.COMPLETE));
            return;
        }
        sessions.put(player.getUniqueId(), next);
        store(player, next);
        showCurrent(player, next);
    }

    public boolean isCurrent(Player player, Warp warp) {
        State state = sessions.get(player.getUniqueId());
        if (state == null) return false;
        BuildTeam team = NetworkModule.getInstance().getBuildTeamByID(state.teamId());
        List<Warp> ordered = team == null ? List.of() : orderedWarps(team, state.groupId());
        return state.index() < ordered.size() && ordered.get(state.index()).getId().equals(warp.getId());
    }

    public void stop(Player player) {
        sessions.remove(player.getUniqueId());
        player.storeCookie(COOKIE_KEY, new byte[0]);
    }

    public void restore(Player player, byte[] cookie) {
        if (cookie == null || cookie.length == 0) return;
        try {
            ByteArrayDataInput input = ByteStreams.newDataInput(cookie);
            State state = new State(input.readUTF(), input.readUTF(), input.readInt());
            BuildTeam team = NetworkModule.getInstance().getBuildTeamByID(state.teamId());
            if (team == null || state.index() < 0 || state.index() >= orderedWarps(team, state.groupId()).size()) {
                stop(player);
                return;
            }
            sessions.put(player.getUniqueId(), state);
            player.sendMessage(Messages.component(MessageKeys.Warp.Tour.RESUMED));
        } catch (IllegalArgumentException | IllegalStateException e) {
            stop(player);
        }
    }

    public void forget(Player player) {
        sessions.remove(player.getUniqueId());
    }

    private void showCurrent(Player player, State state) {
        BuildTeam team = NetworkModule.getInstance().getBuildTeamByID(state.teamId());
        if (team != null) new WarpDetailsMenu(player, orderedWarps(team, state.groupId()).get(state.index()), null);
    }

    private void store(Player player, State state) {
        ByteArrayDataOutput out = ByteStreams.newDataOutput();
        out.writeUTF(state.teamId());
        out.writeUTF(state.groupId());
        out.writeInt(state.index());
        player.storeCookie(COOKIE_KEY, out.toByteArray());
    }

    static List<Warp> orderedWarps(BuildTeam team, String groupId) {
        return team.getWarpGroups().stream()
                .filter(group -> groupId.isEmpty() || group.getId().toString().equals(groupId))
                .flatMap(group -> group.getWarps().stream())
                .sorted(Comparator.comparingInt(Warp::getSortIndex)
                        .thenComparing(Warp::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }
}
