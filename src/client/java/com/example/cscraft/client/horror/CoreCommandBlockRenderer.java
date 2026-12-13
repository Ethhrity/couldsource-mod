package com.example.cscraft.client.horror;

import net.minecraft.block.Blocks;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

public class CoreCommandBlockRenderer {

    public static void renderAt(
            BlockRenderManager blockMgr,
            CoreCommandBlockEntity state,
            Vec3d pos,
            Vec3d camPos,
            float tickDelta,
            MatrixStack ms,
            VertexConsumerProvider consumers
    ) {
        if (blockMgr == null || state == null || ms == null || consumers == null) return;
        state.step(tickDelta);

        ms.push();
        double lift = Math.sin(state.bob) * 0.14;
        ms.translate(pos.x - camPos.x, pos.y + lift - camPos.y, pos.z - camPos.z);
        ms.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(state.spin));
        ms.multiply(RotationAxis.POSITIVE_X.rotationDegrees(18.0f));
        ms.translate(-0.5, -0.5, -0.5);

        blockMgr.renderBlockAsEntity(
                Blocks.COMMAND_BLOCK.getDefaultState(),
                ms,
                consumers,
                0x00F000F0,
                OverlayTexture.DEFAULT_UV
        );
        ms.pop();
    }
}