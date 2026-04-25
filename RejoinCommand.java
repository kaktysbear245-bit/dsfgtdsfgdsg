package ru.capturegame.kit;

import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

/**
 * Кит — набор предметов, выдаваемых игроку при старте игры/после смерти.
 * Хранит предметы как список KitItem (сериализуемый формат).
 */
public class Kit {

    private final String id;
    private String displayName;
    private String iconMaterial = "CHEST"; // иконка кита в GUI выбора
    // Слоты 0-8 = хотбар, 9-35 = основной инвентарь, 36=ботинки, 37=штаны, 38=нагрудник, 39=шлем, 40=оффхенд
    private final Map<Integer, KitItem> items = new LinkedHashMap<>();

    public Kit(String id, String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getIconMaterial() { return iconMaterial; }
    public void setIconMaterial(String iconMaterial) { this.iconMaterial = iconMaterial == null ? "CHEST" : iconMaterial; }
    public Map<Integer, KitItem> getItems() { return items; }

    public void setItem(int slot, ItemStack item) {
        if (item == null || item.getType() == Material.AIR) {
            items.remove(slot);
        } else {
            items.put(slot, KitItem.fromItemStack(item));
        }
    }

    public void removeItem(int slot) {
        items.remove(slot);
    }

    /**
     * Выдаёт кит игроку — очищает инвентарь и раскладывает предметы по слотам.
     */
    public void apply(org.bukkit.entity.Player player) {
        player.getInventory().clear();
        for (Map.Entry<Integer, KitItem> entry : items.entrySet()) {
            ItemStack item = entry.getValue().toItemStack();
            int slot = entry.getKey();
            if (slot == 36) player.getInventory().setBoots(item);
            else if (slot == 37) player.getInventory().setLeggings(item);
            else if (slot == 38) player.getInventory().setChestplate(item);
            else if (slot == 39) player.getInventory().setHelmet(item);
            else if (slot == 40) player.getInventory().setItemInOffHand(item);
            else player.getInventory().setItem(slot, item);
        }
        player.updateInventory();
    }

    // =================== Вложенный класс ===================

    public static class KitItem {
        private String material;
        private int amount;
        private String displayName;
        private List<String> lore;
        private Map<String, Integer> enchants;
        private String potionType;           // тип зелья (PotionType)
        private List<String> potionEffects;  // кастомные эффекты "type:duration:amplifier"

        public KitItem() {
            lore = new ArrayList<>();
            enchants = new LinkedHashMap<>();
            potionEffects = new ArrayList<>();
        }

        public static KitItem fromItemStack(ItemStack item) {
            KitItem ki = new KitItem();
            ki.material = item.getType().name();
            ki.amount = item.getAmount();
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                if (meta.hasDisplayName()) {
                    ki.displayName = net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
                            .legacyAmpersand().serialize(meta.displayName());
                }
                if (meta.hasLore() && meta.lore() != null) {
                    for (net.kyori.adventure.text.Component line : meta.lore()) {
                        ki.lore.add(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
                                .legacyAmpersand().serialize(line));
                    }
                }
                for (Map.Entry<Enchantment, Integer> e : meta.getEnchants().entrySet()) {
                    ki.enchants.put(e.getKey().getKey().getKey(), e.getValue());
                }
                // Сериализация зелий
                if (meta instanceof org.bukkit.inventory.meta.PotionMeta pm) {
                    org.bukkit.potion.PotionType pt = pm.getBasePotionType();
                    if (pt != null) ki.potionType = pt.name();
                    for (org.bukkit.potion.PotionEffect ef : pm.getCustomEffects()) {
                        ki.potionEffects.add(ef.getType().getKey().getKey()
                                + ":" + ef.getDuration() + ":" + ef.getAmplifier());
                    }
                }
            }
            return ki;
        }

        public ItemStack toItemStack() {
            Material mat = Material.matchMaterial(material);
            if (mat == null) mat = Material.STONE;
            ItemStack item = new ItemStack(mat, amount);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                if (displayName != null && !displayName.isEmpty()) {
                    meta.displayName(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
                            .legacyAmpersand().deserialize(displayName)
                            .decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
                }
                if (!lore.isEmpty()) {
                    List<net.kyori.adventure.text.Component> loreComp = new ArrayList<>();
                    for (String l : lore) {
                        loreComp.add(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
                                .legacyAmpersand().deserialize(l)
                                .decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
                    }
                    meta.lore(loreComp);
                }
                for (Map.Entry<String, Integer> e : enchants.entrySet()) {
                    Enchantment ench = Enchantment.getByKey(
                            org.bukkit.NamespacedKey.minecraft(e.getKey()));
                    if (ench != null) meta.addEnchant(ench, e.getValue(), true);
                }
                // Восстановление зелий
                if (meta instanceof org.bukkit.inventory.meta.PotionMeta pm) {
                    if (potionType != null && !potionType.isEmpty()) {
                        try {
                            org.bukkit.potion.PotionType pt = org.bukkit.potion.PotionType.valueOf(potionType);
                            pm.setBasePotionType(pt);
                        } catch (IllegalArgumentException ignored) {}
                    }
                    for (String ef : potionEffects) {
                        try {
                            String[] parts = ef.split(":");
                            if (parts.length >= 3) {
                                org.bukkit.potion.PotionEffectType pet =
                                        org.bukkit.potion.PotionEffectType.getByName(parts[0]);
                                if (pet == null) pet = org.bukkit.Registry.EFFECT.get(
                                        org.bukkit.NamespacedKey.minecraft(parts[0]));
                                if (pet != null) {
                                    pm.addCustomEffect(new org.bukkit.potion.PotionEffect(
                                            pet, Integer.parseInt(parts[1]), Integer.parseInt(parts[2])), true);
                                }
                            }
                        } catch (Exception ignored) {}
                    }
                }
                // Все предметы классового кита — нерушимые
                meta.setUnbreakable(true);
                meta.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_UNBREAKABLE);
                item.setItemMeta(meta);
            }
            return item;
        }

        public String getMaterial() { return material; }
        public int getAmount() { return amount; }
        public String getDisplayName() { return displayName; }
        public List<String> getLore() { return lore; }
        public Map<String, Integer> getEnchants() { return enchants; }
        public String getPotionType() { return potionType; }
        public List<String> getPotionEffects() { return potionEffects; }
    }
}
