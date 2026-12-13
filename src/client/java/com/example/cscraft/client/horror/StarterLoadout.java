package com.example.cscraft.client.horror;

import com.example.cscraft.ModItems;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import java.util.List;

public class StarterLoadout {


    private static final List<Item> LOADOUT = List.of(
            ModItems.CS_KNIFE,
            ModItems.CS_GLOCK,
            ModItems.CS_USP,
            ModItems.CS_MP5,
            ModItems.CS_M4A1,
            ModItems.CS_AK47,
            ModItems.CS_DEAGLE,
            ModItems.CS_AWP,
            ModItems.CS_GRENADE
    );

    public static void ensureLoadout(PlayerEntity player) {
        if (player == null || player.getWorld().isClient()) return;

        for (int slot = 0; slot < LOADOUT.size() && slot < 9; slot++) {
            Item item = LOADOUT.get(slot);
            if (item == null) continue;

            ItemStack current = player.getInventory().getStack(slot);
            if (!current.isOf(item)) {
                player.getInventory().setStack(slot, new ItemStack(item));
            }
        }
        player.getInventory().markDirty();
    }
}