package net.buildtheearth.buildteamtools.modules.navigation.components.warps.menu;

import com.cryptomorin.xseries.XMaterial;
import net.buildtheearth.buildteamtools.BuildTeamTools;
import net.buildtheearth.buildteamtools.i18n.MessageKeys;
import net.buildtheearth.buildteamtools.i18n.Messages;
import net.buildtheearth.buildteamtools.modules.navigation.components.warps.model.Warp;
import net.buildtheearth.buildteamtools.utils.ItemComponents;
import net.buildtheearth.buildteamtools.utils.MenuItems;
import net.buildtheearth.buildteamtools.utils.menus.AbstractMenu;
import net.buildtheearth.buildteamtools.utils.menus.BookMenu;
import net.kyori.adventure.text.Component;
import net.wesjd.anvilgui.AnvilGUI;
import org.bukkit.entity.Player;
import org.ipvp.canvas.mask.BinaryMask;
import org.ipvp.canvas.mask.Mask;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;

/** Extra warp information is stored on this server, not in the network API. */
public class WarpInfoEditMenu extends AbstractMenu {
    private static final int DESCRIPTION = 10;
    private static final int LABELS = 12;
    private static final int ORDER = 14;
    private static final int TRANSLATION = 16;
    private static final int EDUCATIONAL = 22;
    private static final int BACK = 27;

    private final Warp warp;
    private final boolean alreadyExists;

    public WarpInfoEditMenu(Player player, Warp warp, boolean alreadyExists) {
        super(4, Messages.component(MessageKeys.Warp.InfoEdit.TITLE), player, false);
        this.warp = warp;
        this.alreadyExists = alreadyExists;
        reloadMenuAsync();
    }

    @Override
    protected void setMenuItemsAsync() {
        Player player = getMenuPlayer();
        getMenu().getSlot(DESCRIPTION).setItem(ItemComponents.of(
                Objects.requireNonNull(XMaterial.BOOK.get()),
                Messages.render(player, MessageKeys.Warp.InfoEdit.DESCRIPTION),
                Messages.loreComponents(player, MessageKeys.Warp.InfoEdit.DESCRIPTION_LORE)));
        getMenu().getSlot(LABELS).setItem(ItemComponents.of(
                Objects.requireNonNull(XMaterial.NAME_TAG.get()),
                Messages.render(player, MessageKeys.Warp.InfoEdit.LABELS),
                Messages.loreComponents(player, MessageKeys.Warp.InfoEdit.LABELS_LORE,
                        Component.text(String.join(", ", warp.getLabels())))));
        String order = warp.getSortIndex() == Integer.MAX_VALUE ? "-1" : String.valueOf(warp.getSortIndex());
        getMenu().getSlot(ORDER).setItem(ItemComponents.of(
                Objects.requireNonNull(XMaterial.ITEM_FRAME.get()),
                Messages.render(player, MessageKeys.Warp.InfoEdit.ORDER),
                Messages.loreComponents(player, MessageKeys.Warp.InfoEdit.ORDER_LORE, Component.text(order))));
        getMenu().getSlot(TRANSLATION).setItem(ItemComponents.of(
                Objects.requireNonNull(XMaterial.PAPER.get()),
                Messages.render(player, MessageKeys.Warp.InfoEdit.TRANSLATION),
                Messages.loreComponents(player, MessageKeys.Warp.InfoEdit.TRANSLATION_LORE,
                        Component.text(String.join(", ", warp.getTranslations().keySet())))));
        getMenu().getSlot(EDUCATIONAL).setItem(ItemComponents.of(
                Objects.requireNonNull(XMaterial.KNOWLEDGE_BOOK.get()),
                Messages.render(player, warp.isEducational()
                        ? MessageKeys.Warp.InfoEdit.EDUCATIONAL_ON : MessageKeys.Warp.InfoEdit.EDUCATIONAL_OFF)));
        setBackItem(BACK, new WarpEditMenu(player, warp, alreadyExists, false));
    }

    @Override
    protected void setItemClickEventsAsync() {
        getMenu().getSlot(DESCRIPTION).setClickHandler((player, click) -> {
            List<String[]> pages = Collections.singletonList(
                    (warp.getDescription() == null ? "" : warp.getDescription()).split("<br>", -1));
            BookMenu book = new BookMenu(player, Messages.render(player, MessageKeys.Warp.InfoEdit.DESCRIPTION),
                    player.getName(), pages, 240);
            book.onComplete(text -> {
                if (text != null && !text.isEmpty()) {
                    String value = String.join("<br>", text.getFirst()).trim();
                    warp.setDescription(value.isEmpty() ? null : value.substring(0, Math.min(1024, value.length())));
                }
                new WarpInfoEditMenu(player, warp, alreadyExists);
            });
        });
        getMenu().getSlot(LABELS).setClickHandler((player, click) -> ask(player,
                MessageKeys.Warp.InfoEdit.LABELS, String.join(", ", warp.getLabels()), text -> {
                    List<String> labels = Arrays.stream(text.split(","))
                            .map(String::trim).filter(value -> !value.isEmpty()).distinct().toList();
                    if (labels.size() > 12 || labels.stream().anyMatch(value -> value.length() > 32)) {
                        player.sendMessage(Messages.component(MessageKeys.Warp.InfoEdit.INVALID_LABELS));
                    } else {
                        warp.setLabels(new ArrayList<>(labels));
                    }
                }));
        getMenu().getSlot(ORDER).setClickHandler((player, click) -> ask(player,
                MessageKeys.Warp.InfoEdit.ORDER, "-1", text -> {
                    try {
                        int order = Integer.parseInt(text.trim());
                        if (order < -1 || order > 9999) throw new NumberFormatException();
                        warp.setSortIndex(order == -1 ? Integer.MAX_VALUE : order);
                    } catch (NumberFormatException e) {
                        player.sendMessage(Messages.component(MessageKeys.Warp.InfoEdit.INVALID_ORDER));
                    }
                }));
        getMenu().getSlot(TRANSLATION).setClickHandler((player, click) -> ask(player,
                MessageKeys.Warp.InfoEdit.TRANSLATION, "fr:Name", text -> {
                    int colon = text.indexOf(':');
                    if (colon < 2 || colon > 6 || !text.substring(0, colon).matches("[a-zA-Z]{2,3}(-[a-zA-Z]{2})?")) {
                        player.sendMessage(Messages.component(MessageKeys.Warp.InfoEdit.INVALID_TRANSLATION));
                        return;
                    }
                    String language = text.substring(0, colon).toLowerCase(Locale.ROOT);
                    String name = text.substring(colon + 1).trim();
                    if (name.length() > 60) {
                        player.sendMessage(Messages.component(MessageKeys.Warp.InfoEdit.INVALID_TRANSLATION));
                        return;
                    }
                    var translations = new HashMap<>(warp.getTranslations());
                    if (name.isEmpty()) translations.remove(language);
                    else translations.put(language, name);
                    warp.setTranslations(translations);
                }));
        getMenu().getSlot(EDUCATIONAL).setClickHandler((player, click) -> {
            warp.setEducational(!warp.isEducational());
            new WarpInfoEditMenu(player, warp, alreadyExists);
        });
    }

    private void ask(Player player, String title, String initial, Consumer<String> save) {
        new AnvilGUI.Builder()
                .onClose(state -> new WarpInfoEditMenu(player, warp, alreadyExists))
                .onClick((slot, state) -> {
                    if (slot != AnvilGUI.Slot.OUTPUT) return Collections.emptyList();
                    return List.of(AnvilGUI.ResponseAction.close(), AnvilGUI.ResponseAction.run(() -> {
                        save.accept(state.getText());
                        new WarpInfoEditMenu(player, warp, alreadyExists);
                    }));
                })
                .text(initial.isEmpty() ? " " : initial.substring(0, Math.min(initial.length(), 30)))
                .itemLeft(ItemComponents.of(Objects.requireNonNull(XMaterial.PAPER.get()), Messages.render(player, title)))
                .title(Messages.legacy(player, title))
                .plugin(BuildTeamTools.getInstance())
                .open(player);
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
