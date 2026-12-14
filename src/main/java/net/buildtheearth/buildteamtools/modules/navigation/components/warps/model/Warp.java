package net.buildtheearth.buildteamtools.modules.navigation.components.warps.model;

import lombok.Getter;
import lombok.Setter;
import net.buildtheearth.buildteamtools.i18n.MessageKeys;
import net.buildtheearth.buildteamtools.i18n.Messages;
import net.buildtheearth.buildteamtools.utils.ListUtil;
import net.buildtheearth.buildteamtools.utils.Utils;
import net.buildtheearth.buildteamtools.utils.heads.LetterType;
import net.buildtheearth.model.GeographicalCoordinate;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;


public class Warp {

    @Getter
    private final UUID id;

    @Getter
    @Setter
    private WarpGroup warpGroup;

    @Getter
    @Setter
    private String name;

    @Getter
    @Setter
    private String countryCode;

    @Getter
    private String countryCodeType;

    @Getter
    @Setter
    private String address;

    @Getter
    @Setter
    private AddressType addressType;

    @Getter
    @Setter
    private String material;

    @Getter
    @Setter
    private String worldName;

    @Getter
    @Setter
    private GeographicalCoordinate coordinate;

    @Getter
    @Setter
    private double y;

    @Getter
    @Setter
    private float yaw;

    @Getter
    @Setter
    private float pitch;

    @Getter
    @Setter
    private boolean isHighlight;

    // The network API does not store these fields. Local warps and extra information
    // for network warps live in modules/navigation/warps-local.json.
    @Getter
    @Setter
    private boolean local;

    @Getter
    private Double x;

    @Getter
    private Double z;

    @Getter
    @Setter
    private String description;

    @Getter
    @Setter
    private List<String> labels = new ArrayList<>();

    @Getter
    @Setter
    private Map<String, String> translations = new HashMap<>();

    @Getter
    @Setter
    private int sortIndex = Integer.MAX_VALUE;

    @Getter
    @Setter
    private boolean educational;

    public Warp(UUID id, WarpGroup warpGroup, String name, String countryCode, String countryCodeType,
                String address, AddressType addressType, String material, String worldName,
                GeographicalCoordinate coordinate, double y, float yaw, float pitch, boolean isHighlight) {
        this.id = id;
        this.warpGroup = warpGroup;
        this.name = name;
        this.countryCode = countryCode;
        this.countryCodeType = countryCodeType;
        this.address = address;
        this.addressType = addressType;
        this.material = material;
        this.worldName = worldName;
        this.coordinate = coordinate;
        this.y = y;
        this.yaw = yaw;
        this.pitch = pitch;
        this.isHighlight = isHighlight;
    }

    public boolean hasMinecraftCoordinates() {
        return x != null && z != null;
    }

    public void setMinecraftCoordinates(double x, double z) {
        if (!Double.isFinite(x) || !Double.isFinite(z)) {
            throw new IllegalArgumentException("Warp coordinates must be finite");
        }
        this.x = x;
        this.z = z;
        this.coordinate = null;
        this.local = true;
        this.countryCode = null;
        this.countryCodeType = null;
    }

    public void setCoordinate(GeographicalCoordinate coordinate) {
        this.coordinate = coordinate;
        this.x = null;
        this.z = null;
    }

    public boolean hasExtraInformation() {
        return (description != null && !description.isBlank()) || !labels.isEmpty()
                || !translations.isEmpty() || sortIndex != Integer.MAX_VALUE || educational;
    }

    /**
     * Create a warp with a random warp ID.
     */
    public Warp(WarpGroup warpGroup, String name, String countryCode, String countryCodeType, String address,
                AddressType addressType, String material, String worldName, GeographicalCoordinate coordinate, double y,
                float yaw,
                float pitch, boolean isHighlight) {
        this(UUID.randomUUID(), warpGroup, name, countryCode, countryCodeType, address, addressType, material, worldName,
                coordinate,
                y, yaw, pitch, isHighlight);
    }

    public ItemStack getMaterialItem() {
        return getMaterialItem(null);
    }

    public ItemStack getMaterialItem(Player player) {
        Component itemName = player == null
                ? Messages.render((Audience) null, Messages.component(MessageKeys.Warp.Menu.ITEM_NAME, Component.text(getName())))
                : Messages.render(player, MessageKeys.Warp.Menu.ITEM_NAME, Component.text(getName()));
        List<Component> lore = new ArrayList<>();

        if (isHighlight) {
            lore.addAll(player == null ? Messages.loreComponents(MessageKeys.Warp.Menu.HIGHLIGHT)
                    : Messages.loreComponents(player, MessageKeys.Warp.Menu.HIGHLIGHT));
        }
        if (educational) {
            lore.addAll(player == null ? Messages.loreComponents(MessageKeys.Warp.Menu.EDUCATIONAL)
                    : Messages.loreComponents(player, MessageKeys.Warp.Menu.EDUCATIONAL));
        }
        if (address != null && !address.isBlank()) {
            lore.addAll(player == null ? Messages.loreComponents(MessageKeys.Warp.Menu.ADDRESS_LABEL)
                    : Messages.loreComponents(player, MessageKeys.Warp.Menu.ADDRESS_LABEL));
            lore.addAll(ListUtil.grayComponents(Utils.splitStringByLineLength(address, 30, ", ")));
        }
        if (description != null && !description.isBlank()) {
            lore.addAll(player == null ? Messages.loreComponents(MessageKeys.Warp.Menu.INFO_LABEL)
                    : Messages.loreComponents(player, MessageKeys.Warp.Menu.INFO_LABEL));
            lore.addAll(ListUtil.grayComponents(description.split("<br>")));
        }
        if (!labels.isEmpty()) {
            lore.addAll(player == null
                    ? Messages.loreComponents(MessageKeys.Warp.Menu.LABELS, Component.text(String.join(", ", labels)))
                    : Messages.loreComponents(player, MessageKeys.Warp.Menu.LABELS, Component.text(String.join(", ", labels))));
        }

        return WarpMaterialItems.create(material, name, itemName, lore, LetterType.STONE);
    }

    public JSONObject toJSON() {
        if (coordinate == null || local) {
            throw new IllegalStateException("Local warps cannot be sent to the network API");
        }
        JSONObject json = new JSONObject();

        json.put("id", id.toString());
        json.put("warpGroupID", warpGroup.getId().toString());
        json.put("name", name);
        json.put("countryCode", countryCode);
        json.put("countryCodeType", countryCodeType);
        json.put("worldName", worldName);
        json.put("lat", coordinate.latitude());
        json.put("lon", coordinate.longitude());
        json.put("y", y);
        json.put("yaw", yaw);
        json.put("pitch", pitch);
        json.put("isHighlight", isHighlight);

        if (address != null)
            json.put("address", address);

        if (addressType != null)
            json.put("addressType", addressType.toString());

        if (material != null)
            json.put("material", material);

        return json;
    }

    public enum AddressType {
        BUILDING("Building", "Empire State Building, 350, 5th Avenue, Midtown South, Manhattan, New York County, City of New " +
                "York, New York, 10118, United States"),
        STREET("Street", "West 33rd Street, Midtown South, Manhattan, New York County, City of New York, New York, 10001, " +
                "United States"),
        CITY("City", "Manhattan, New York County, City of New York, New York, United States"),
        STATE("State", "New York, United States"),
        COUNTRY("Country", "United States"),
        CUSTOM("Custom", "Custom Address");

        @Getter
        private final String name;
        @Getter
        private final String example;

        AddressType(String name, String example) {
            this.name = name;
            this.example = example;
        }

        public static AddressType fromValue(String value) {
            for (AddressType type : values())
                if (type.toString().equalsIgnoreCase(value))
                    return type;

            return AddressType.CITY;
        }
    }

    public static boolean isMinecraftTextureUrl(String value) {
        return value.startsWith("https://textures.minecraft.net/texture/")
                || value.startsWith("http://textures.minecraft.net/texture/");
    }
}
