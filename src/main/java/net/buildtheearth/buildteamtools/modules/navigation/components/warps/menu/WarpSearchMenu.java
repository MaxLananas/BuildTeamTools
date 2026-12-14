package net.buildtheearth.buildteamtools.modules.navigation.components.warps.menu;

import com.cryptomorin.xseries.XMaterial;
import net.buildtheearth.buildteamtools.BuildTeamTools;
import net.buildtheearth.buildteamtools.i18n.MessageKeys;
import net.buildtheearth.buildteamtools.i18n.Messages;
import net.buildtheearth.buildteamtools.modules.common.metrics.FeatureUsage;
import net.buildtheearth.buildteamtools.modules.common.metrics.UsageDetail;
import net.buildtheearth.buildteamtools.modules.navigation.NavigationModule;
import net.buildtheearth.buildteamtools.modules.navigation.components.warps.model.Warp;
import net.buildtheearth.buildteamtools.modules.navigation.components.warps.search.WarpSearch;
import net.buildtheearth.buildteamtools.modules.network.NetworkModule;
import net.buildtheearth.buildteamtools.modules.network.model.BuildTeam;
import net.buildtheearth.buildteamtools.modules.network.model.Permissions;
import net.buildtheearth.buildteamtools.utils.ItemComponents;
import net.buildtheearth.buildteamtools.utils.MenuItems;
import net.buildtheearth.buildteamtools.utils.menus.AbstractMenu;
import net.buildtheearth.buildteamtools.utils.menus.AbstractPaginatedMenu;
import net.kyori.adventure.text.Component;
import net.wesjd.anvilgui.AnvilGUI;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.ipvp.canvas.mask.BinaryMask;
import org.ipvp.canvas.mask.Mask;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** Search across teams, with inline filters and the existing grouped display. */
public class WarpSearchMenu extends AbstractPaginatedMenu {
    private static final int BACK = 27;
    private static final int QUERY = 28;
    private static final int GROUPS = 29;
    private static final int HIGHLIGHTS = 30;
    private static final int GEO = 31;
    private static final int SCOPE = 32;
    private static final int PAGE = 34;

    private final AbstractMenu backMenu;
    private final WarpSearch search;
    private final String query;
    private final boolean ownTeamOnly;
    private final boolean highlightsOnly;
    private final WarpSearch.GeoFilter geoFilter;

    public WarpSearchMenu(Player player, String query, AbstractMenu backMenu) {
        this(player, query, backMenu, true, false, WarpSearch.GeoFilter.ANY);
        FeatureUsage.record(UsageDetail.WARPS_SEARCH);
    }

    private WarpSearchMenu(Player player, String query, AbstractMenu backMenu, boolean ownTeamOnly,
                           boolean highlightsOnly, WarpSearch.GeoFilter geoFilter) {
        super(4, 3, Messages.component(MessageKeys.Warp.Search.TITLE), player, true);
        this.backMenu = backMenu;
        this.query = query.length() > 256 ? query.substring(0, 256) : query;
        this.ownTeamOnly = ownTeamOnly;
        this.highlightsOnly = highlightsOnly;
        this.geoFilter = geoFilter;
        this.search = new WarpSearch(List.copyOf(NetworkModule.getInstance().getBuildTeams()));
    }

    @Override
    protected List<?> getSource() {
        BuildTeam team = NetworkModule.getInstance().getBuildTeam();
        String teamId = ownTeamOnly && team != null ? team.getID() : null;
        return search.search(query, new WarpSearch.Options(teamId, highlightsOnly, geoFilter));
    }

    @Override
    protected void setPaginatedPreviewItems(@NotNull List<?> source) {
        Player player = getMenuPlayer();
        if (source.isEmpty() && getPage() == 1) {
            getMenu().getSlot(13).setItem(ItemComponents.of(
                    Objects.requireNonNull(XMaterial.BARRIER.get()),
                    Messages.render(player, MessageKeys.Warp.Search.NO_RESULTS)));
        }
        int slot = 0;
        for (Object entry : source) {
            Warp warp = (Warp) entry;
            ItemStack item = warp.getMaterialItem(player);
            List<Component> lore = new ArrayList<>();
            if (item.getItemMeta().lore() != null) lore.addAll(item.getItemMeta().lore());
            lore.addAll(Messages.loreComponents(player, MessageKeys.Warp.Search.RESULT_GROUP,
                    Component.text(warp.getWarpGroup().getName()),
                    Component.text(warp.getWarpGroup().getBuildTeam().getBlankName())));
            getMenu().getSlot(slot++).setItem(ItemComponents.lore(item, lore));
        }
    }

    @Override
    protected void setMenuItemsAsync() {
        Player player = getMenuPlayer();
        if (backMenu != null) setBackItem(BACK, backMenu);
        getMenu().getSlot(QUERY).setItem(ItemComponents.of(
                Objects.requireNonNull(XMaterial.NAME_TAG.get()),
                Messages.render(player, MessageKeys.Warp.Search.QUERY),
                Messages.loreComponents(player, MessageKeys.Warp.Search.QUERY_LORE,
                        Component.text(query.isBlank() ? "-" : query))));
        getMenu().getSlot(GROUPS).setItem(ItemComponents.of(
                Objects.requireNonNull(XMaterial.CHEST.get()),
                Messages.render(player, MessageKeys.Warp.Search.GROUPS)));
        getMenu().getSlot(HIGHLIGHTS).setItem(ItemComponents.of(
                Objects.requireNonNull(XMaterial.NETHER_STAR.get()),
                Messages.render(player, highlightsOnly
                        ? MessageKeys.Warp.Search.HIGHLIGHTS_ONLY : MessageKeys.Warp.Search.HIGHLIGHTS_ALL)));
        String geoKey = switch (geoFilter) {
            case ANY -> MessageKeys.Warp.Search.GEO_ALL;
            case GEOCODED -> MessageKeys.Warp.Search.GEO_GEOCODED;
            case MINECRAFT -> MessageKeys.Warp.Search.GEO_MINECRAFT;
        };
        getMenu().getSlot(GEO).setItem(ItemComponents.of(
                Objects.requireNonNull(XMaterial.COMPASS.get()), Messages.render(player, geoKey)));
        getMenu().getSlot(SCOPE).setItem(ItemComponents.of(
                Objects.requireNonNull(XMaterial.MAP.get()),
                Messages.render(player, ownTeamOnly
                        ? MessageKeys.Warp.Search.OWN_TEAM : MessageKeys.Warp.Search.ALL_TEAMS)));
        setSwitchPageItems(PAGE);
    }

    @Override
    protected void setItemClickEventsAsync() {
        getMenu().getSlot(QUERY).setClickHandler((player, click) -> new AnvilGUI.Builder()
                .onClose(state -> reopen(player, query, ownTeamOnly, highlightsOnly, geoFilter))
                .onClick((slot, state) -> {
                    if (slot != AnvilGUI.Slot.OUTPUT) return Collections.emptyList();
                    return List.of(AnvilGUI.ResponseAction.close(), AnvilGUI.ResponseAction.run(() ->
                            reopen(player, state.getText().equals("Search") ? "" : state.getText().trim(),
                                    ownTeamOnly, highlightsOnly, geoFilter)));
                })
                .text(query.isBlank() ? "Search" : query.substring(0, Math.min(query.length(), 30)))
                .itemLeft(ItemComponents.of(Objects.requireNonNull(XMaterial.NAME_TAG.get()),
                        Messages.render(player, MessageKeys.Warp.Search.QUERY)))
                .title(Messages.legacy(player, MessageKeys.Warp.Search.TITLE))
                .plugin(BuildTeamTools.getInstance())
                .open(player));
        getMenu().getSlot(GROUPS).setClickHandler((player, click) -> {
            BuildTeam team = NetworkModule.getInstance().getBuildTeam();
            if (team != null) new WarpGroupMenu(player, team, true, true, this);
        });
        getMenu().getSlot(HIGHLIGHTS).setClickHandler((player, click) ->
                reopen(player, query, ownTeamOnly, !highlightsOnly, geoFilter));
        getMenu().getSlot(GEO).setClickHandler((player, click) -> {
            WarpSearch.GeoFilter next = switch (geoFilter) {
                case ANY -> WarpSearch.GeoFilter.GEOCODED;
                case GEOCODED -> WarpSearch.GeoFilter.MINECRAFT;
                case MINECRAFT -> WarpSearch.GeoFilter.ANY;
            };
            reopen(player, query, ownTeamOnly, highlightsOnly, next);
        });
        getMenu().getSlot(SCOPE).setClickHandler((player, click) ->
                reopen(player, query, !ownTeamOnly, highlightsOnly, geoFilter));
        setSwitchPageItemClickEvents(PAGE);
    }

    @Override
    protected void setPaginatedMenuItemsAsync(List<?> source) { }

    @Override
    protected void setPaginatedItemClickEventsAsync(List<?> source) {
        int slot = 0;
        for (Object entry : source) {
            Warp warp = (Warp) entry;
            getMenu().getSlot(slot++).setClickHandler((player, click) -> {
                player.closeInventory();
                if (click.getClickType().isRightClick()) {
                    if (click.getClickType().isShiftClick() && player.hasPermission(Permissions.WARP_EDIT)
                            && warp.getWarpGroup().getBuildTeam() == NetworkModule.getInstance().getBuildTeam()) {
                        new WarpEditMenu(player, warp, true, true);
                    } else {
                        new WarpDetailsMenu(player, warp, this);
                    }
                } else {
                    NavigationModule.getInstance().getWarpsComponent().warpPlayer(player, warp);
                }
            });
        }
    }

    private void reopen(Player player, String text, boolean ownTeam, boolean highlights, WarpSearch.GeoFilter type) {
        new WarpSearchMenu(player, text, backMenu, ownTeam, highlights, type);
    }

    @Override
    protected Mask getMask() {
        return BinaryMask.builder(getMenu())
                .item(MenuItems.ITEM_BACKGROUND)
                .pattern(BinaryMask.EMPTY_PATTERN)
                .pattern(BinaryMask.EMPTY_PATTERN)
                .pattern(BinaryMask.EMPTY_PATTERN)
                .pattern("011111111")
                .build();
    }
}
