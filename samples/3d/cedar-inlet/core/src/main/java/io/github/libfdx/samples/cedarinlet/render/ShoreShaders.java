package io.github.libfdx.samples.cedarinlet.render;

import io.github.libfdx.graphics.effects.DepthEffects;
import io.github.libfdx.graphics.effects.VolumeIntegration;
import io.github.libfdx.graphics.g3d.DiffuseProbeGrid;
import io.github.libfdx.graphics.g3d.HeightMapping3D;
import io.github.libfdx.graphics.g3d.PbrLighting;
import io.github.libfdx.graphics.shader.ShaderBundleArchive;
import io.github.libfdx.graphics.shader.target.ShaderTarget;
import io.github.libfdx.samples.cedarinlet.boating.LakeWaves;
import io.github.libfdx.samples.cedarinlet.world.FirCrown;
import io.github.libfdx.samples.cedarinlet.world.LakeFootprint;
import io.github.libfdx.samples.cedarinlet.world.LakeTerrain;
import io.github.libfdx.samples.cedarinlet.world.PebbleRidge;
import io.github.libfdx.samples.cedarinlet.world.VegetationWind;
import io.github.libfdx.samples.cedarinlet.world.Warehouse;
import java.io.IOException;

/** Offline Tint stage outputs shared by the shoreline passes. Drivers still link their own pipelines. */
public final class ShoreShaders {
    public static final String ASSET = "shaders/shore-stages.bin";

    private ShoreShaders() {
    }

    public static String source(String clouds, String waves, String timber, String scenery, String relief, String warehouse) {
        return (PbrLighting.WGSL + DiffuseProbeGrid.WGSL + HeightMapping3D.WGSL
                + DepthEffects.CONTACT_WGSL + DepthEffects.DISPLACEMENT_WGSL + VolumeIntegration.WGSL + clouds
                + LakeSurface.PATCHES.wgsl() + LakeWaves.shaderConstants() + waves + timber + FirCrown.shaderConstants()
                + VegetationWind.shaderSource() + LakeTerrain.ROOT_CHART + LakeFootprint.SHADER_GRID + PebbleRidge.SHADER_BOUNDS
                + "const ROOM_PATHS=" + Warehouse.SUN_PATHS.wgslDimensions() + ";\n"
                + WaterOptics.WGSL + scenery + relief + warehouse).replace("\r\n", "\n");
    }

    public static String cloudSource(String volume, String passes) {
        return VolumeIntegration.WGSL + volume + passes;
    }

    public static ShaderBundleArchive read(byte[] bytes, String source, boolean webGpu) throws IOException {
        return ShaderBundleArchive.read(bytes, source, webGpu ? ShaderTarget.WGPU_WGSL : ShaderTarget.WEBGL_GLSL_ES);
    }

}
