package io.github.libfdx.samples.g2d.spritemovement.render;

import io.github.libfdx.assets.AssetManager;
import io.github.libfdx.graphics.g2d.TextureRegion;
import io.github.libfdx.graphics.g2d.atlas.SpriteAtlas;
import io.github.libfdx.graphics.texture.Texture;

/** The harbor and named regions borrow their textures from the application's asset manager. */
public final class SpriteMovementTextures {
    public static final String CHART = "harbor.jpg";
    public static final String ATLAS = "sprites/post.atlas.json";

    public final Texture harbor;
    public final TextureRegion launch, wake, ripple, mail, bearing;

    public SpriteMovementTextures(AssetManager assets) {
        harbor = assets.get(CHART, Texture.class);
        SpriteAtlas atlas = assets.get(ATLAS, SpriteAtlas.class);
        launch = atlas.find("launch").region();
        wake = atlas.find("wake").region();
        ripple = atlas.find("ripple").region();
        mail = atlas.find("mail").region();
        bearing = atlas.find("bearing").region();
    }

}
