package net.buildtheearth.buildteamtools.modules.navigation.components.warps.menu;

import com.cryptomorin.xseries.XMaterial;
import net.buildtheearth.buildteamtools.i18n.MessageKeys;
import net.buildtheearth.buildteamtools.i18n.Messages;
import net.buildtheearth.buildteamtools.modules.navigation.NavigationModule;
import net.buildtheearth.buildteamtools.modules.navigation.components.warps.model.Warp;
import net.buildtheearth.buildteamtools.utils.ItemComponents;
import net.buildtheearth.buildteamtools.utils.MenuItems;
import net.buildtheearth.buildteamtools.utils.heads.HeadFactory;
import net.buildtheearth.buildteamtools.utils.heads.HeadTexture;
import net.buildtheearth.buildteamtools.utils.menus.AbstractMenu;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.ipvp.canvas.mask.BinaryMask;
import org.ipvp.canvas.mask.Mask;

import java.util.Objects;

/** Read about an educational warp, visit it and progress through a tour. */
public class WarpDetailsMenu extends AbstractMenu {
    private static final int VISIT = 11;
    private static final int INFORMATION = 13;
    private static final int NEXT = 15;
    private static final int BACK = 27;
    private static final int STOP = 35;

    private final Warp warp;
    private final AbstractMenu backMenu;

    public WarpDetailsMenu(Player player, Warp warp, AbstractMenu backMenu) {
        super(4, Messages.component(MessageKeys.Warp.Details.TITLE), player, false);
        this.warp = warp;
        this.backMenu = backMenu;
        reloadMenuAsync();
    }

    @Override
    protected void setMenuItemsAsync() {
        Player player = getMenuPlayer();
        getMenu().getSlot(VISIT).setItem(HeadFactory.head(HeadTexture.CHECKMARK,
                Messages.render(player, MessageKeys.Warp.Details.VISIT)));
        getMenu().getSlot(INFORMATION).setItem(ItemComponents.named(warp.getMaterialItem(player),
                Messages.render(player, MessageKeys.Warp.Details.READ),
                Messages.loreComponents(player, MessageKeys.Warp.Details.GROUP,
                        Component.text(warp.getWarpGroup().getName()),
                        Component.text(warp.getWarpGroup().getBuildTeam().getBlankName()))));
        if (NavigationModule.getInstance().getWarpsComponent().getWarpTour().isCurrent(player, warp)) {
            getMenu().getSlot(NEXT).setItem(HeadFactory.head(HeadTexture.WHITE_ARROW_RIGHT,
                    Messages.render(player, MessageKeys.Warp.Details.NEXT)));
            getMenu().getSlot(STOP).setItem(ItemComponents.of(
                    Objects.requireNonNull(XMaterial.BARRIER.get()),
                    Messages.render(player, MessageKeys.Warp.Details.STOP)));
        }
        if (backMenu != null) setBackItem(BACK, backMenu);
    }

    @Override
    protected void setItemClickEventsAsync() {
        getMenu().getSlot(VISIT).setClickHandler((player, click) -> {
            player.closeInventory();
            NavigationModule.getInstance().getWarpsComponent().warpPlayer(player, warp);
            if (NavigationModule.getInstance().getWarpsComponent().getWarpTour().isCurrent(player, warp)) {
                player.sendMessage(Messages.component(MessageKeys.Warp.Tour.NEXT_HINT));
            }
        });
        getMenu().getSlot(INFORMATION).setClickHandler((player, click) -> {
            if (warp.getDescription() == null || warp.getDescription().isBlank()) {
                player.sendMessage(Messages.component(MessageKeys.Warp.Details.NO_INFO));
                return;
            }
            ItemStack book = new ItemStack(Objects.requireNonNull(XMaterial.WRITTEN_BOOK.get()));
            BookMeta meta = (BookMeta) book.getItemMeta();
            meta.title(Component.text(warp.getName()));
            meta.author(Component.text(warp.getWarpGroup().getBuildTeam().getBlankName()));
            String text = warp.getDescription().replace("<br>", "\n");
            for (int start = 0; start < text.length(); start += 220) {
                meta.addPages(Component.text(text.substring(start, Math.min(text.length(), start + 220))));
            }
            book.setItemMeta(meta);
            player.openBook(book);
        });
        getMenu().getSlot(NEXT).setClickHandler((player, click) -> {
            if (NavigationModule.getInstance().getWarpsComponent().getWarpTour().isCurrent(player, warp)) {
                NavigationModule.getInstance().getWarpsComponent().getWarpTour().next(player);
            }
        });
        getMenu().getSlot(STOP).setClickHandler((player, click) -> {
            if (NavigationModule.getInstance().getWarpsComponent().getWarpTour().isCurrent(player, warp)) {
                NavigationModule.getInstance().getWarpsComponent().getWarpTour().stop(player);
                player.closeInventory();
            }
        });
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
