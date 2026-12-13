package com.example.cscraft;

import com.example.cscraft.item.GrenadeItem;
import com.example.cscraft.item.KnifeItem;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

public class ModItems {

    public static final Item CS_KNIFE = new KnifeItem(new Item.Settings().maxCount(1));
    public static final Item CS_DEAGLE = new Item(new Item.Settings().maxCount(1));
    public static final Item CS_AWP = new Item(new Item.Settings().maxCount(1));
    public static final Item CS_AK47 = new Item(new Item.Settings().maxCount(1));

    // Новое оружие
    public static final Item CS_M4A1 = new Item(new Item.Settings().maxCount(1));
    public static final Item CS_GLOCK = new Item(new Item.Settings().maxCount(1));
    public static final Item CS_USP = new Item(new Item.Settings().maxCount(1));
    public static final Item CS_MP5 = new Item(new Item.Settings().maxCount(1));

    public static final Item CS_GRENADE = new GrenadeItem(new Item.Settings().maxCount(1));
    public static final Item CS_FLASHBANG = new GrenadeItem(new Item.Settings().maxCount(2));
    public static final Item CS_SMOKE = new GrenadeItem(new Item.Settings().maxCount(1));

    public static void register() {
        Registry.register(Registries.ITEM, new Identifier("cscraft", "knife"), CS_KNIFE);
        Registry.register(Registries.ITEM, new Identifier("cscraft", "deagle"), CS_DEAGLE);
        Registry.register(Registries.ITEM, new Identifier("cscraft", "awp"), CS_AWP);
        Registry.register(Registries.ITEM, new Identifier("cscraft", "ak47"), CS_AK47);

        Registry.register(Registries.ITEM, new Identifier("cscraft", "m4a1"), CS_M4A1);
        Registry.register(Registries.ITEM, new Identifier("cscraft", "glock"), CS_GLOCK);
        Registry.register(Registries.ITEM, new Identifier("cscraft", "usp"), CS_USP);
        Registry.register(Registries.ITEM, new Identifier("cscraft", "mp5"), CS_MP5);

        Registry.register(Registries.ITEM, new Identifier("cscraft", "he_grenade"), CS_GRENADE);
        Registry.register(Registries.ITEM, new Identifier("cscraft", "flashbang"), CS_FLASHBANG);
        Registry.register(Registries.ITEM, new Identifier("cscraft", "smoke_grenade"), CS_SMOKE);

        ItemGroupEvents.modifyEntriesEvent(ItemGroups.COMBAT).register(entries -> {
            entries.add(CS_KNIFE);
            entries.add(CS_GLOCK);
            entries.add(CS_USP);
            entries.add(CS_DEAGLE);
            entries.add(CS_MP5);
            entries.add(CS_AK47);
            entries.add(CS_M4A1);
            entries.add(CS_AWP);
            entries.add(CS_GRENADE);
            entries.add(CS_FLASHBANG);
            entries.add(CS_SMOKE);
        });
    }
}