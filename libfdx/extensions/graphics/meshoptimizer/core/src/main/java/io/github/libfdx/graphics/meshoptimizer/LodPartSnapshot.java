package io.github.libfdx.graphics.meshoptimizer;

import io.github.libfdx.graphics.g3d.material.Material;
import io.github.libfdx.graphics.g3d.model.MorphTarget;
import io.github.libfdx.graphics.g3d.skinning.Skin;

record LodPartSnapshot(String id, int geometry, Material material, Skin skin, MorphTarget[] morphTargets) {}
