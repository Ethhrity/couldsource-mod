package com.example.cscraft.client;

import com.example.cscraft.ModItems;
import com.example.cscraft.client.gun.*;
import com.example.cscraft.client.horror.DoorTransitionRenderer;
import com.example.cscraft.client.horror.HorrorWorldManager;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.sound.SoundEvents;
public class CSHudOverlay implements HudRenderCallback {

    public static final Identifier VERDANA_FONT = new Identifier("cscraft", "verdana");

    private static final int CSS_AMBER = 0xFFFF9900;
    private static final int CSS_AMBER_LOW = 0xFFFF3300;
    private static final int CSS_BG = 0x66000000;

    public static float flashAlpha = 0.0f;

    private static int lastSelectedSlot = -1;
    private static long slotSwitchTimeMs = 0L;

    public static void triggerFlash() {
        flashAlpha = 1.0f;
    }

    @Override
    public void onHudRender(DrawContext context, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;

        if (player == null || client.options.hudHidden) return;

        int width = client.getWindow().getScaledWidth();
        int height = client.getWindow().getScaledHeight();
        TextRenderer textRenderer = client.textRenderer;

        if (DoorTransitionRenderer.isPlaying) {
            DoorTransitionRenderer.render(context, width, height, tickDelta);
            return;
        }

        if (flashAlpha > 0.0f) {
            int alpha = (int) (Math.min(1.0f, flashAlpha) * 255.0f);
            int flashColor = (alpha << 24) | 0x00FFFFFF;
            context.fill(0, 0, width, height, flashColor);
            flashAlpha = Math.max(0.0f, flashAlpha - (0.007f * tickDelta));
        }

        if (player.getMainHandStack().isOf(ModItems.CS_AWP) && AwpViewModel.isScoped) {
            renderAwpScope(context, width, height);
            return;
        }

        int hp = (int) Math.ceil(player.getHealth() * 5);
        int armor = player.getArmor() * 5;
        int hpColor = hp <= 20 ? CSS_AMBER_LOW : CSS_AMBER;

        int hpBoxX = 20;
        int hpBoxY = height - 38;
        context.fill(hpBoxX, hpBoxY, hpBoxX + 85, hpBoxY + 24, CSS_BG);
        drawHealthIcon(context, hpBoxX + 8, hpBoxY + 5, hpColor);
        drawVerdanaText(context, textRenderer, String.valueOf(hp), hpBoxX + 30, hpBoxY + 4, hpColor, 1.6f);

        if (armor > 0) {
            int armorBoxX = hpBoxX + 92;
            context.fill(armorBoxX, hpBoxY, armorBoxX + 85, hpBoxY + 24, CSS_BG);
            drawArmorIcon(context, armorBoxX + 8, hpBoxY + 5, CSS_AMBER);
            drawVerdanaText(context, textRenderer, String.valueOf(armor), armorBoxX + 30, hpBoxY + 4, CSS_AMBER, 1.6f);
        }

        int currentAmmo = -1;
        int reserveAmmo = -1;

        if (player.getMainHandStack().isOf(ModItems.CS_DEAGLE)) {
            currentAmmo = DeagleViewModel.ammo;
            reserveAmmo = DeagleViewModel.reserveAmmo;
        } else if (player.getMainHandStack().isOf(ModItems.CS_AWP)) {
            currentAmmo = AwpViewModel.ammo;
            reserveAmmo = AwpViewModel.reserveAmmo;
        } else if (player.getMainHandStack().isOf(ModItems.CS_AK47)) {
            currentAmmo = Ak47ViewModel.ammo;
            reserveAmmo = Ak47ViewModel.reserveAmmo;
        } else if (player.getMainHandStack().isOf(ModItems.CS_M4A1)) {
            currentAmmo = M4a1ViewModel.ammo;
            reserveAmmo = M4a1ViewModel.reserveAmmo;
        } else if (player.getMainHandStack().isOf(ModItems.CS_GLOCK)) {
            currentAmmo = GlockViewModel.ammo;
            reserveAmmo = GlockViewModel.reserveAmmo;
        } else if (player.getMainHandStack().isOf(ModItems.CS_USP)) {
            currentAmmo = UspViewModel.ammo;
            reserveAmmo = UspViewModel.reserveAmmo;
        } else if (player.getMainHandStack().isOf(ModItems.CS_MP5)) {
            currentAmmo = Mp5ViewModel.ammo;
            reserveAmmo = Mp5ViewModel.reserveAmmo;
        }

        if (currentAmmo != -1) {
            int ammoBoxX = width - 110;
            int ammoBoxY = height - 38;

            context.fill(ammoBoxX, ammoBoxY, ammoBoxX + 90, ammoBoxY + 24, CSS_BG);
            drawVerdanaText(context, textRenderer, String.valueOf(currentAmmo), ammoBoxX + 10, ammoBoxY + 4, CSS_AMBER, 1.6f);
            drawVerdanaText(context, textRenderer, "| " + reserveAmmo, ammoBoxX + 42, ammoBoxY + 7, CSS_AMBER, 1.1f);
        }

        renderWeaponSelector(context, textRenderer, player, width);

        if (HorrorWorldManager.hoveredDoor != null) {
            String keyName = CSCraftClient.interactKey.getBoundKeyLocalizedText().getString().toUpperCase();
            String hint = "[" + keyName + "] Interact";
            int textW = textRenderer.getWidth(hint);
            context.drawTextWithShadow(textRenderer, hint, (width - textW) / 2, height / 2 + 16, 0xFFE0E0E0);
        }

        float fade = HorrorWorldManager.fadeAlpha;
        if (fade > 0.0f) {
            int a = (int) (Math.min(1.0f, fade) * 255.0f);
            context.fill(0, 0, width, height, (a << 24));
        }
    }

    private void renderWeaponSelector(DrawContext context, TextRenderer textRenderer, ClientPlayerEntity player, int width) {
        int currentSlot = player.getInventory().selectedSlot;
        long now = System.currentTimeMillis();

        if (currentSlot != lastSelectedSlot) {
            if (lastSelectedSlot != -1) {
                ItemStack newStack = player.getInventory().getStack(currentSlot);
                if (!newStack.isEmpty()) {
                    player.playSound(SoundEvents.ITEM_ARMOR_EQUIP_GENERIC, 0.45f, 1.15f);
                }
            }
            lastSelectedSlot = currentSlot;
            slotSwitchTimeMs = now;
        }

        long elapsed = now - slotSwitchTimeMs;
        if (elapsed < 0 || elapsed > 1500L) return;

        ItemStack stack = player.getInventory().getStack(currentSlot);
        if (stack.isEmpty()) return;

        float fadeFactor = elapsed < 1100L ? 1.0f : Math.max(0.0f, 1.0f - (elapsed - 1100L) / 400.0f);
        int textAlpha = (int) (fadeFactor * 255.0f);
        int bgAlpha = (int) (fadeFactor * 0x66);
        if (textAlpha <= 8) return;

        String label = "[" + (currentSlot + 1) + "] " + stack.getName().getString().toUpperCase();
        Text customText = Text.literal(label).setStyle(Style.EMPTY.withFont(VERDANA_FONT));

        float scale = 1.05f;
        int textW = (int) (textRenderer.getWidth(customText) * scale);
        int boxW = textW + 18;
        int boxH = 20;
        int x = (width - boxW) / 2;
        int y = 16;

        context.fill(x, y, x + boxW, y + boxH, (bgAlpha << 24));
        drawVerdanaText(context, textRenderer, label, x + 9, y + 5, (textAlpha << 24) | 0x00FF9900, scale);
    }

    private void renderAwpScope(DrawContext context, int width, int height) {
        int cx = width / 2;
        int cy = height / 2;

        int radius = (int) (height * 0.48f);
        int blackColor = 0xFF000000;
        int crossColor = 0xFF111111;

        int leftLimit = cx - radius;
        int rightLimit = cx + radius;
        if (leftLimit > 0) {
            context.fill(0, 0, leftLimit, height, blackColor);
            context.fill(rightLimit, 0, width, height, blackColor);
        }

        int topLimit = cy - radius;
        int bottomLimit = cy + radius;
        if (topLimit > 0) {
            context.fill(leftLimit, 0, rightLimit, topLimit, blackColor);
            context.fill(leftLimit, bottomLimit, rightLimit, height, blackColor);
        }

        context.fill(0, cy, width, cy + 1, crossColor);
        context.fill(cx, 0, cx + 1, height, crossColor);
        context.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xCCFF0000);

        int step = (int) (radius * 0.18f);
        for (int i = 1; i <= 4; i++) {
            int d = i * step;
            int tickSize = (i % 2 == 0) ? 4 : 2;

            context.fill(cx + d, cy - tickSize, cx + d + 1, cy + tickSize + 1, crossColor);
            context.fill(cx - d, cy - tickSize, cx - d + 1, cy + tickSize + 1, crossColor);
            context.fill(cx - tickSize, cy + d, cx + tickSize + 1, cy + d + 1, crossColor);
            context.fill(cx - tickSize, cy - d, cx + tickSize + 1, cy - d + 1, crossColor);
        }
    }

    private void drawVerdanaText(DrawContext context, TextRenderer renderer, String content, int x, int y, int color, float scale) {
        Text customText = Text.literal(content).setStyle(Style.EMPTY.withFont(VERDANA_FONT));
        context.getMatrices().push();
        context.getMatrices().translate(x, y, 0);
        context.getMatrices().scale(scale, scale, 1.0f);
        context.drawText(renderer, customText, 0, 0, color, true);
        context.getMatrices().pop();
    }

    private void drawHealthIcon(DrawContext context, int x, int y, int color) {
        context.fill(x + 5, y + 2, x + 9, y + 12, color);
        context.fill(x + 1, y + 5, x + 13, y + 9, color);
    }

    private void drawArmorIcon(DrawContext context, int x, int y, int color) {
        context.fill(x + 2, y + 2, x + 12, y + 7, color);
        context.fill(x + 3, y + 7, x + 11, y + 10, color);
        context.fill(x + 5, y + 10, x + 9, y + 12, color);
        context.fill(x + 6, y + 12, x + 8, y + 13, color);
    }
}