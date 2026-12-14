package net.buildtheearth.buildteamtools.modules.navigation.components.warps.menu;

import com.cryptomorin.xseries.XMaterial;
import net.buildtheearth.OutOfProjectionBoundsException;
import net.buildtheearth.Projection;
import net.buildtheearth.buildteamtools.BuildTeamTools;
import net.buildtheearth.buildteamtools.i18n.MessageKeys;
import net.buildtheearth.buildteamtools.i18n.Messages;
import net.buildtheearth.buildteamtools.modules.navigation.components.warps.WarpsComponent;
import net.buildtheearth.buildteamtools.modules.navigation.components.warps.model.Warp;
import net.buildtheearth.buildteamtools.modules.network.NetworkModule;
import net.buildtheearth.buildteamtools.modules.network.model.BuildTeam;
import net.buildtheearth.buildteamtools.modules.network.model.Permissions;
import net.buildtheearth.buildteamtools.modules.network.api.NominatimAPI;
import net.buildtheearth.buildteamtools.utils.ItemComponents;
import net.buildtheearth.buildteamtools.utils.MenuItems;
import net.buildtheearth.buildteamtools.utils.heads.HeadFactory;
import net.buildtheearth.buildteamtools.utils.heads.HeadTexture;
import net.buildtheearth.buildteamtools.utils.heads.LetterType;
import net.buildtheearth.buildteamtools.utils.menus.AbstractMenu;
import net.buildtheearth.model.GeographicalCoordinate;
import net.kyori.adventure.text.Component;
import net.wesjd.anvilgui.AnvilGUI;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.ipvp.canvas.mask.BinaryMask;
import org.ipvp.canvas.mask.Mask;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

public class WarpEditMenu extends AbstractMenu {

    public static final int WARP_SLOT = 4;
    public static final int LOCATION_SLOT = 19;
    public static final int INFO_SLOT = 10;
    public static final int DELETE_SLOT = 25;
    public static final int CONFIRM_SLOT = 35;

    private final int nameSlot;
    private final int groupSlot;
    private final int addressTypeSlot;
    private final int materialSlot;
    private final int highlightSlot;
    private final Warp warp;
    private final boolean alreadyExists;

    /**
     * In this menu the player can update a warp.
     * This can be used for example to change the name of a warp in the {@link WarpMenu}.
     *
     * @param player The player that is viewing the menu.
     * @param warp   The warp that is being updated.
     */
    public WarpEditMenu(Player player, Warp warp, boolean alreadyExists, boolean autoLoad) {
        super(4, Messages.component(MessageKeys.Warp.Edit.TITLE), player, autoLoad);

        this.warp = warp;
        this.alreadyExists = alreadyExists;

        nameSlot = alreadyExists ? 20 : 18;
        groupSlot = alreadyExists ? 21 : 20;
        highlightSlot = alreadyExists ? 24 : 22;
        addressTypeSlot = alreadyExists ? 22 : 24;
        materialSlot = alreadyExists ? 23 : 26;
    }


    @Override
    protected void setMenuItemsAsync() {
        Player player = getMenuPlayer();

        // Set the confirmation item
        getMenu().getSlot(CONFIRM_SLOT).setItem(HeadFactory.head(
                HeadTexture.CHECKMARK,
                Messages.render(player, alreadyExists ? MessageKeys.Warp.Edit.UPDATE : MessageKeys.Warp.Edit.CREATE)));

        // Set the warp item
        getMenu().getSlot(WARP_SLOT).setItem(warp.getMaterialItem(player));

        List<Component> locationLore = new ArrayList<>(warp.hasMinecraftCoordinates()
                ? Messages.loreComponents(player, MessageKeys.Warp.Edit.LOCAL_LOCATION_LORE,
                        Component.text(warp.getWorldName()), Component.text(String.valueOf(warp.getX())),
                        Component.text(String.valueOf(warp.getZ())), Component.text(String.valueOf(warp.getY())))
                : Messages.loreComponents(player, MessageKeys.Warp.Edit.LOCATION_LORE,
                        Component.text(warp.getWorldName()),
                        Component.text(String.valueOf(warp.getCoordinate().latitude())),
                        Component.text(String.valueOf(warp.getCoordinate().longitude())),
                        Component.text(String.valueOf(warp.getY()))));
        getMenu().getSlot(LOCATION_SLOT).setItem(ItemComponents.of(
                Objects.requireNonNull(XMaterial.COMPASS.get()),
                Messages.render(player, MessageKeys.Warp.Edit.CHANGE_LOCATION), locationLore));

        getMenu().getSlot(INFO_SLOT).setItem(ItemComponents.of(
                Objects.requireNonNull(XMaterial.BOOK.get()),
                Messages.render(player, MessageKeys.Warp.Edit.CHANGE_INFO),
                Messages.loreComponents(player, MessageKeys.Warp.Edit.INFO_LORE)));

        // Set the name item
        List<Component> nameLore = new ArrayList<>(Messages.loreComponents(
                player, MessageKeys.Warp.Edit.NAME_LORE, Component.text(warp.getName())));
        getMenu().getSlot(nameSlot).setItem(ItemComponents.of(
                Objects.requireNonNull(XMaterial.NAME_TAG.get()),
                Messages.render(player, MessageKeys.Warp.Edit.CHANGE_NAME),
                nameLore));

        // Set the group item
        List<Component> groupLore = new ArrayList<>(Messages.loreComponents(
                player, MessageKeys.Warp.Edit.GROUP_LORE, Component.text(warp.getWarpGroup().getName())));
        getMenu().getSlot(groupSlot).setItem(HeadFactory.letter(
                LetterType.WOODEN,
                warp.getWarpGroup().getName() == null || warp.getWarpGroup().getName().isBlank()
                        ? '?' : warp.getWarpGroup().getName().charAt(0),
                Messages.render(player, MessageKeys.Warp.Edit.CHANGE_GROUP),
                groupLore
        ));

        // Set the address type item
        String addressTypeName = warp.getAddressType() == null
                ? Messages.plain(player, MessageKeys.Warp.Edit.ADDRESS_TYPE_CITY_DEFAULT)
                : warp.getAddressType().getName();
        List<Component> addressTypeLore = new ArrayList<>(Messages.loreComponents(
                player, MessageKeys.Warp.Edit.ADDRESS_TYPE_LORE, Component.text(addressTypeName)));
        getMenu().getSlot(addressTypeSlot).setItem(ItemComponents.of(
                Objects.requireNonNull(XMaterial.PAPER.get()),
                Messages.render(player, MessageKeys.Warp.Edit.CHANGE_ADDRESS_TYPE),
                addressTypeLore));

        // Set the material item
        String materialName = warp.getMaterial() == null
                ? Messages.plain(player, MessageKeys.Warp.Edit.MATERIAL_DEFAULT)
                : warp.getMaterial();
        List<Component> materialLore = new ArrayList<>(Messages.loreComponents(
                player, MessageKeys.Warp.Edit.MATERIAL_LORE, Component.text(materialName)));
        getMenu().getSlot(materialSlot).setItem(ItemComponents.named(
                warp.getMaterialItem(player),
                Messages.render(player, MessageKeys.Warp.Edit.CHANGE_MATERIAL),
                materialLore));

        // Set the highlight item
        List<Component> highlightLore = new ArrayList<>(Messages.loreComponents(
                player, MessageKeys.Warp.Edit.HIGHLIGHT_LORE, Component.text(String.valueOf(warp.isHighlight()))));
        getMenu().getSlot(highlightSlot).setItem(ItemComponents.of(
                Objects.requireNonNull(XMaterial.NETHER_STAR.get()),
                Messages.render(player, warp.isHighlight()
                        ? MessageKeys.Warp.Edit.MAKE_NORMAL
                        : MessageKeys.Warp.Edit.MAKE_HIGHLIGHT),
                highlightLore));

        // Set the delete item
        if (alreadyExists)
            getMenu().getSlot(DELETE_SLOT).setItem(ItemComponents.of(
                    Objects.requireNonNull(XMaterial.BARRIER.get()),
                    Messages.render(player, MessageKeys.Warp.Edit.DELETE),
                    Messages.loreComponents(player, MessageKeys.Warp.Edit.DELETE_LORE)));
    }

    @Override
    protected void setItemClickEventsAsync() {
        // Set click event for the confirmation item
        getMenu().getSlot(CONFIRM_SLOT).setClickHandler((clickPlayer, clickInformation) -> {
            if (warp.getName() == null || warp.getName().isBlank()) {
                clickPlayer.sendMessage(Messages.component(MessageKeys.Warp.Edit.INVALID_NAME));
                return;
            }
            clickPlayer.closeInventory();
            clickPlayer.playSound(clickPlayer.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0F, 1.0F);

            BuildTeam buildTeam = NetworkModule.getInstance().getBuildTeam();
            if (buildTeam != null) {
                if (alreadyExists)
                    buildTeam.updateWarp(clickPlayer, warp);
                else
                    buildTeam.createWarp(clickPlayer, warp);
            }
        });

        getMenu().getSlot(INFO_SLOT).setClickHandler((clickPlayer, clickInformation) ->
                new WarpInfoEditMenu(clickPlayer, warp, alreadyExists));

        getMenu().getSlot(LOCATION_SLOT).setClickHandler((clickPlayer, clickInformation) -> {
            Location location = clickPlayer.getLocation();
            boolean localLocation = warp.hasMinecraftCoordinates()
                    || BuildTeamTools.getInstance().getEarthWorld() == null
                    || !location.getWorld().equals(BuildTeamTools.getInstance().getEarthWorld());
            if (localLocation) {
                if (alreadyExists && !warp.isLocal()) {
                    clickPlayer.sendMessage(Messages.component(MessageKeys.Warp.Edit.LOCATION_REQUIRES_LOCAL));
                    return;
                }
                warp.setMinecraftCoordinates(location.getX(), location.getZ());
                warp.setWorldName(location.getWorld().getName());
                warp.setY(location.getY());
                warp.setYaw(location.getYaw());
                warp.setPitch(location.getPitch());
                new WarpEditMenu(clickPlayer, warp, alreadyExists, true);
                return;
            }

            try {
                GeographicalCoordinate coordinate = Projection.toGeo(location.getX(), location.getZ());
                WarpsComponent.getOwnedRegionFromLocation(coordinate, clickPlayer)
                        .thenCompose(result -> NominatimAPI.getAddressFromCoordinatesAsync(coordinate, false)
                                .completeOnTimeout("", 5, TimeUnit.SECONDS)
                                .exceptionally(e -> "")
                                .thenApply(address -> new WarpLocationUpdate(result.countryCodeCCA2(), address)))
                        .thenAccept(update -> Bukkit.getScheduler().runTask(BuildTeamTools.getInstance(), () -> {
                            if (!clickPlayer.isOnline()) return;
                            warp.setCountryCode(update.countryCode());
                            warp.setWorldName(location.getWorld().getName());
                            warp.setY(location.getY());
                            warp.setCoordinate(coordinate);
                            warp.setYaw(location.getYaw());
                            warp.setPitch(location.getPitch());
                            warp.setAddress(update.address().isBlank() ? null : update.address());
                            warp.setAddressType(update.address().isBlank() ? Warp.AddressType.CITY : Warp.AddressType.CUSTOM);
                            new WarpEditMenu(clickPlayer, warp, alreadyExists, true);
                        }))
                        .exceptionally(e -> {
                            Throwable cause = e.getCause() != null ? e.getCause() : e;
                            Bukkit.getScheduler().runTask(BuildTeamTools.getInstance(), () ->
                                    clickPlayer.sendMessage(Messages.component(
                                            MessageKeys.Warp.Edit.LOCATION_CHANGE_FAILED,
                                            Component.text(String.valueOf(cause.getMessage())))));
                            return null;
                        });
            } catch (OutOfProjectionBoundsException e) {
                clickPlayer.sendMessage(Messages.component(MessageKeys.Warp.Edit.LOCATION_SET_HERE_FAILED,
                        Component.text(String.valueOf(e.getMessage()))));
            }
        });

        // Set click event for the name item
        getMenu().getSlot(nameSlot).setClickHandler((clickPlayer, clickInformation) -> {
            clickPlayer.playSound(clickPlayer.getLocation(), Sound.UI_BUTTON_CLICK, 1.0F, 1.0F);

            new AnvilGUI.Builder()
                    .onClose(player -> {
                        player.getPlayer().playSound(clickPlayer.getLocation(), Sound.ENTITY_ITEM_BREAK, 1.0F, 1.0F);

                        new WarpEditMenu(clickPlayer, warp, alreadyExists, true);
                    })
                    .onClick((slot, stateSnapshot) -> {
                        if (slot != AnvilGUI.Slot.OUTPUT)
                            return Collections.emptyList();

                        stateSnapshot.getPlayer().playSound(clickPlayer.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0F, 1.0F);
                        return Arrays.asList(
                                AnvilGUI.ResponseAction.close(),
                                AnvilGUI.ResponseAction.run(() -> {
                                    warp.setName(stateSnapshot.getText());
                                    new WarpEditMenu(clickPlayer, warp, alreadyExists, true);
                                })
                        );
                    })
                    .text(Messages.plain(clickPlayer, MessageKeys.Warp.Edit.ANVIL_TEXT))
                    .itemLeft(ItemComponents.of(
                            Objects.requireNonNull(XMaterial.NAME_TAG.get()),
                            Messages.render(clickPlayer, MessageKeys.Warp.Edit.CHANGE_NAME)))
                    .title(Messages.legacy(clickPlayer, MessageKeys.Warp.Edit.ANVIL_TITLE))
                    .plugin(BuildTeamTools.getInstance())
                    .open(clickPlayer);
        });

        // Set click event for the material item
        getMenu().getSlot(materialSlot).setClickHandler((clickPlayer, clickInformation) -> {
            clickPlayer.closeInventory();
            clickPlayer.playSound(clickPlayer.getLocation(), Sound.UI_BUTTON_CLICK, 1.0F, 1.0F);

            new MaterialSelectionMenu(clickPlayer, warp, alreadyExists);
        });

        // Set click event for the address type item
        getMenu().getSlot(addressTypeSlot).setClickHandler((clickPlayer, clickInformation) -> {
            clickPlayer.closeInventory();
            clickPlayer.playSound(clickPlayer.getLocation(), Sound.UI_BUTTON_CLICK, 1.0F, 1.0F);

            new AddressTypeSelectionMenu(clickPlayer, warp, alreadyExists);
        });

        // Set click event for the group item
        getMenu().getSlot(groupSlot).setClickHandler((clickPlayer, clickInformation) -> {
            clickPlayer.closeInventory();
            clickPlayer.playSound(clickPlayer.getLocation(), Sound.UI_BUTTON_CLICK, 1.0F, 1.0F);

            new WarpGroupSelectionMenu(clickPlayer, warp.getWarpGroup().getBuildTeam(), warp, alreadyExists, true);
        });

        // Set click event for the highlight item
        getMenu().getSlot(highlightSlot).setClickHandler((clickPlayer, clickInformation) -> {
            clickPlayer.playSound(clickPlayer.getLocation(), Sound.UI_BUTTON_CLICK, 1.0F, 1.0F);

            warp.setHighlight(!warp.isHighlight());
            new WarpEditMenu(clickPlayer, warp, alreadyExists, true);
        });

        // Set click event for the delete item
        if (alreadyExists)
            getMenu().getSlot(DELETE_SLOT).setClickHandler((clickPlayer, clickInformation) -> {
                clickPlayer.closeInventory();
                clickPlayer.playSound(clickPlayer.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0F, 1.0F);

                if (clickPlayer.hasPermission(Permissions.WARP_DELETE)) {
                    BuildTeam buildTeam = NetworkModule.getInstance().getBuildTeam();
                    if (buildTeam != null) {
                        buildTeam.deleteWarp(clickPlayer, warp);
                    }
                } else {
                    clickPlayer.sendMessage(Messages.component(MessageKeys.Warp.Edit.DELETE_NO_PERMISSION));
                }
            });
    }

    private record WarpLocationUpdate(String countryCode, String address) { }

    @Override
    protected Mask getMask() {
        return BinaryMask.builder(getMenu())
                .item(MenuItems.ITEM_BACKGROUND)
                .pattern(BinaryMask.EMPTY_PATTERN)
                .pattern(BinaryMask.EMPTY_PATTERN)
                .pattern(BinaryMask.EMPTY_PATTERN)
                .pattern("111111110")
                .build();
    }

}
