package com.example.cscraft.client.horror;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ChainBlock;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.render.block.entity.BlockEntityRenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;

public class HorrorTitleScreen extends Screen {

    private static final String UNLOCK_CODE = "1904";

    private ChestBlockEntity dummyChest;
    private TextFieldWidget codeField;
    private ButtonWidget unlockButton;

    private boolean codePromptOpen = false;
    private boolean unlocked = false;
    private float lidProgress = 0.0f;
    private float shakeTicks = 0.0f;
    private float hoverGlow = 0.0f;
    private String statusMessage = "";
    private int statusColor = 0xFF888888;

    private int chestBoxX;
    private int chestBoxY;
    private int chestBoxW;
    private int chestBoxH;

    public HorrorTitleScreen() {
        super(Text.literal("CSCRAFT"));
    }

    @Override
    protected void init() {
        super.init();

        if (dummyChest == null) {
            dummyChest = new ChestBlockEntity(BlockPos.ORIGIN, Blocks.CHEST.getDefaultState());
        }

        int leftX = Math.max(36, this.width / 10);
        int startY = this.height / 2 - 44;
        int btnW = 140;
        int btnH = 22;
        int gap = 28;

        this.addDrawableChild(ButtonWidget.builder(Text.literal("PLAY"), b -> {
            if (this.client != null) {
                RunWorldManager.startNewHardcoreFlatRun(this.client);
            }
        }).dimensions(leftX, startY, btnW, btnH).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("OPTIONS"), b -> {
            if (this.client != null) {
                this.client.setScreen(new OptionsScreen(this, this.client.options));
            }
        }).dimensions(leftX, startY + gap, btnW, btnH).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("QUIT"), b -> {
            if (this.client != null) {
                this.client.scheduleStop();
            }
        }).dimensions(leftX, startY + gap * 2, btnW, btnH).build());

        this.chestBoxW = Math.min(240, this.width / 3);
        this.chestBoxH = Math.min(240, this.height / 2);
        this.chestBoxX = (int) (this.width * 0.68f) - this.chestBoxW / 2;
        this.chestBoxY = this.height / 2 - this.chestBoxH / 2;

        int inputW = 120;
        int inputX = (int) (this.width * 0.68f) - inputW / 2;
        int inputY = this.chestBoxY + this.chestBoxH + 10;

        this.codeField = new TextFieldWidget(this.textRenderer, inputX, inputY, 82, 20, Text.literal("CODE"));
        this.codeField.setMaxLength(16);
        this.codeField.setVisible(codePromptOpen && !unlocked);
        this.addDrawableChild(this.codeField);

        this.unlockButton = ButtonWidget.builder(Text.literal("OK"), b -> tryUnlock())
                .dimensions(inputX + 86, inputY, 34, 20)
                .build();
        this.unlockButton.visible = codePromptOpen && !unlocked;
        this.addDrawableChild(this.unlockButton);
    }

    @Override
    public void tick() {
        super.tick();
        if (shakeTicks > 0.0f) {
            shakeTicks = Math.max(0.0f, shakeTicks - 1.0f);
        }
        if (unlocked && lidProgress < 1.0f) {
            lidProgress = Math.min(1.0f, lidProgress + 0.045f);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && !unlocked && isOverChest(mouseX, mouseY)) {
            codePromptOpen = !codePromptOpen;
            codeField.setVisible(codePromptOpen);
            unlockButton.visible = codePromptOpen;
            if (codePromptOpen) {
                this.setFocused(codeField);
                codeField.setFocused(true);
            }
            if (this.client != null && this.client.player != null) {
                this.client.player.playSound(SoundEvents.BLOCK_CHAIN_STEP, 0.7f, 0.85f);
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (codePromptOpen && !unlocked && (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)) {
            tryUnlock();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void tryUnlock() {
        String entered = codeField.getText().trim();
        if (UNLOCK_CODE.equalsIgnoreCase(entered)) {
            unlocked = true;
            codePromptOpen = false;
            codeField.setVisible(false);
            unlockButton.visible = false;
            statusMessage = "UNLOCKED";
            statusColor = 0xFF9AD49A;
            if (this.client != null && this.client.getSoundManager() != null) {
                playMenuSound(SoundEvents.BLOCK_CHAIN_BREAK, 1.0f, 0.75f);
                playMenuSound(SoundEvents.BLOCK_CHEST_OPEN, 0.9f, 0.7f);
            }
        } else {
            shakeTicks = 12.0f;
            statusMessage = "LOCKED";
            statusColor = 0xFFB85C5C;
            codeField.setText("");
            playMenuSound(SoundEvents.BLOCK_CHAIN_HIT, 0.9f, 0.65f);
        }
    }

    private void playMenuSound(net.minecraft.sound.SoundEvent event, float volume, float pitch) {
        if (this.client != null) {
            this.client.getSoundManager().play(
                    net.minecraft.client.sound.PositionedSoundInstance.master(event, pitch, volume)
            );
        }
    }

    private boolean isOverChest(double mouseX, double mouseY) {
        return mouseX >= chestBoxX && mouseX <= chestBoxX + chestBoxW
                && mouseY >= chestBoxY && mouseY <= chestBoxY + chestBoxH;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, this.width, this.height, 0xFF000000);

        boolean hovered = !unlocked && isOverChest(mouseX, mouseY);
        hoverGlow += ((hovered ? 1.0f : 0.0f) - hoverGlow) * 0.15f;

        int leftX = Math.max(36, this.width / 10);
        int titleY = this.height / 2 - 84;
        context.drawText(this.textRenderer, "C O L D S O U R C E", leftX, titleY, 0xFFD8D8D8, false);
        context.fill(leftX, titleY + 13, leftX + 140, titleY + 14, 0xFF2A2A2A);

        renderChainedChest3D(mouseX, mouseY, delta);

        if (!unlocked && hovered && !codePromptOpen) {
            int hintW = this.textRenderer.getWidth("[LOCKED]");
            context.drawText(
                    this.textRenderer,
                    "[LOCKED]",
                    chestBoxX + chestBoxW / 2 - hintW / 2,
                    chestBoxY + chestBoxH - 8,
                    0xFF7A7A7A,
                    false
            );
        }

        if (!statusMessage.isEmpty()) {
            int msgW = this.textRenderer.getWidth(statusMessage);
            context.drawText(
                    this.textRenderer,
                    statusMessage,
                    (int) (this.width * 0.68f) - msgW / 2,
                    chestBoxY + chestBoxH + 36,
                    statusColor,
                    false
            );
        }

        super.render(context, mouseX, mouseY, delta);
    }

    private void renderChainedChest3D(int mouseX, int mouseY, float delta) {
        if (this.client == null || dummyChest == null) return;

        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);

        Matrix4f oldProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        MatrixStack mvStack = RenderSystem.getModelViewStack();
        mvStack.push();
        mvStack.loadIdentity();
        RenderSystem.applyModelViewMatrix();

        float aspect = (float) this.width / Math.max(1, this.height);
        Matrix4f persp = new Matrix4f().perspective((float) Math.toRadians(45.0), aspect, 0.05f, 40.0f);
        RenderSystem.setProjectionMatrix(persp, VertexSorter.BY_Z);

        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        DiffuseLighting.enableGuiDepthLighting();

        float normX = (mouseX / (float) Math.max(1, this.width)) - 0.5f;
        float normY = (mouseY / (float) Math.max(1, this.height)) - 0.5f;

        float shakeOffset = 0.0f;
        if (shakeTicks > 0.0f) {
            shakeOffset = (float) Math.sin((shakeTicks - delta) * 2.4f) * 0.04f * (shakeTicks / 12.0f);
        }

        MatrixStack matrices = new MatrixStack();
        matrices.push();
        matrices.translate(0.95f + shakeOffset, -0.35f, -3.4f);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(18.0f + normY * 6.0f));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-32.0f + normX * 10.0f));

        int light = unlocked ? 0x00F000F0 : (hoverGlow > 0.2f ? 0x00C000C0 : 0x00900090);
        VertexConsumerProvider.Immediate immediate = this.client.getBufferBuilders().getEntityVertexConsumers();

        matrices.push();
        matrices.translate(-0.5f, 0.0f, -0.5f);

        BlockEntityRenderDispatcher beDispatcher = this.client.getBlockEntityRenderDispatcher();
        var renderer = beDispatcher.get(dummyChest);
        if (renderer != null) {
            renderer.render(dummyChest, delta, matrices, immediate, light, OverlayTexture.DEFAULT_UV);
        }

        if (unlocked && lidProgress > 0.0f) {
            renderOpenLidOverlay(matrices, immediate, light, lidProgress);
        }

        if (!unlocked) {
            renderChainsAroundChest(matrices, immediate, light);
        }

        matrices.pop();
        immediate.draw();
        matrices.pop();

        DiffuseLighting.disableGuiDepthLighting();
        RenderSystem.setProjectionMatrix(oldProj, VertexSorter.BY_Z);
        mvStack.pop();
        RenderSystem.applyModelViewMatrix();
    }

    private void renderChainsAroundChest(MatrixStack matrices, VertexConsumerProvider immediate, int light) {
        if (this.client == null) return;
        BlockRenderManager blockRenderer = this.client.getBlockRenderManager();

        BlockState verticalChain = Blocks.CHAIN.getDefaultState().with(ChainBlock.AXIS, Direction.Axis.Y);
        BlockState horizontalChainX = Blocks.CHAIN.getDefaultState().with(ChainBlock.AXIS, Direction.Axis.X);
        BlockState horizontalChainZ = Blocks.CHAIN.getDefaultState().with(ChainBlock.AXIS, Direction.Axis.Z);

        matrices.push();
        matrices.translate(-0.02f, -0.02f, -0.46f);
        matrices.scale(1.04f, 0.92f, 1.04f);
        blockRenderer.renderBlockAsEntity(verticalChain, matrices, immediate, light, OverlayTexture.DEFAULT_UV);
        matrices.pop();

        matrices.push();
        matrices.translate(-0.02f, -0.02f, 0.46f);
        matrices.scale(1.04f, 0.92f, 1.04f);
        blockRenderer.renderBlockAsEntity(verticalChain, matrices, immediate, light, OverlayTexture.DEFAULT_UV);
        matrices.pop();

        matrices.push();
        matrices.translate(-0.46f, -0.02f, -0.02f);
        matrices.scale(1.04f, 0.92f, 1.04f);
        blockRenderer.renderBlockAsEntity(verticalChain, matrices, immediate, light, OverlayTexture.DEFAULT_UV);
        matrices.pop();

        matrices.push();
        matrices.translate(0.46f, -0.02f, -0.02f);
        matrices.scale(1.04f, 0.92f, 1.04f);
        blockRenderer.renderBlockAsEntity(verticalChain, matrices, immediate, light, OverlayTexture.DEFAULT_UV);
        matrices.pop();

        matrices.push();
        matrices.translate(0.0f, 0.44f, -0.46f);
        matrices.scale(0.96f, 1.0f, 1.0f);
        blockRenderer.renderBlockAsEntity(horizontalChainX, matrices, immediate, light, OverlayTexture.DEFAULT_UV);
        matrices.pop();

        matrices.push();
        matrices.translate(0.0f, 0.44f, 0.46f);
        matrices.scale(0.96f, 1.0f, 1.0f);
        blockRenderer.renderBlockAsEntity(horizontalChainX, matrices, immediate, light, OverlayTexture.DEFAULT_UV);
        matrices.pop();

        matrices.push();
        matrices.translate(-0.46f, 0.44f, 0.0f);
        matrices.scale(1.0f, 1.0f, 0.96f);
        blockRenderer.renderBlockAsEntity(horizontalChainZ, matrices, immediate, light, OverlayTexture.DEFAULT_UV);
        matrices.pop();

        matrices.push();
        matrices.translate(0.46f, 0.44f, 0.0f);
        matrices.scale(1.0f, 1.0f, 0.96f);
        blockRenderer.renderBlockAsEntity(horizontalChainZ, matrices, immediate, light, OverlayTexture.DEFAULT_UV);
        matrices.pop();

        matrices.push();
        matrices.translate(0.0f, 0.46f, 0.0f);
        matrices.scale(0.96f, 1.0f, 0.96f);
        blockRenderer.renderBlockAsEntity(horizontalChainZ, matrices, immediate, light, OverlayTexture.DEFAULT_UV);
        matrices.pop();
    }

    private void renderOpenLidOverlay(MatrixStack matrices, VertexConsumerProvider immediate, int light, float progress) {
        if (this.client == null) return;
        BlockRenderManager blockRenderer = this.client.getBlockRenderManager();
        BlockState chainX = Blocks.CHAIN.getDefaultState().with(ChainBlock.AXIS, Direction.Axis.X);

        matrices.push();
        matrices.translate(0.0f, 0.1f, 0.0f);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-progress * 35.0f));
        matrices.scale(0.92f, 0.92f, 0.92f);
        blockRenderer.renderBlockAsEntity(chainX, matrices, immediate, light, OverlayTexture.DEFAULT_UV);
        matrices.pop();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}