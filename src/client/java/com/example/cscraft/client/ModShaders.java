package com.example.cscraft.client;

import com.example.cscraft.client.horror.HorrorWorldManager;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;

public class ModShaders {
    public static ShaderProgram csModelShader;
    public static ShaderProgram depthModelShader;

    public static void register() {
        CoreShaderRegistrationCallback.EVENT.register(context -> {
            context.register(
                    new Identifier("cscraft", "cs_model"),
                    VertexFormats.POSITION_TEXTURE_COLOR_NORMAL,
                    program -> csModelShader = program
            );
            context.register(
                    new Identifier("cscraft", "depth_model"),
                    VertexFormats.POSITION_TEXTURE_COLOR_NORMAL,
                    program -> depthModelShader = program
            );
        });
    }

    public static ShaderProgram getActiveModelShader() {
        if (HorrorWorldManager.isInDepthLevel && depthModelShader != null) {
            GlUniform uFlash = depthModelShader.getUniform("FlashlightOn");
            if (uFlash != null) uFlash.set(HorrorWorldManager.flashlightOn ? 1.0f : 0.0f);

            GlUniform uFog = depthModelShader.getUniform("FogEnd");
            if (uFog != null) uFog.set(36.0f);

            return depthModelShader;
        }

        if (csModelShader != null) {
            GlUniform uFlash = csModelShader.getUniform("FlashlightOn");
            if (uFlash != null) uFlash.set(HorrorWorldManager.flashlightOn ? 1.0f : 0.0f);

            GlUniform uFog = csModelShader.getUniform("FogEnd");
            if (uFog != null) uFog.set(HorrorWorldManager.isInsideBuilding ? 19.0f : 32.0f);

            GlUniform uAmb = csModelShader.getUniform("AmbientLevel");
            if (uAmb != null) uAmb.set(HorrorWorldManager.isInsideBuilding ? 0.015f : 0.025f);

            return csModelShader;
        }

        return GameRenderer.getPositionTexColorNormalProgram();
    }
}