package io.github.libfdx.tests.utils.assetdemo;

import io.github.libfdx.assets.AssetDescriptor;
import io.github.libfdx.assets.AssetLoadContext;
import io.github.libfdx.assets.AssetLoader;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.core.concurrent.FdxFuture;
import io.github.libfdx.graphics.GraphicsContext;
import io.github.libfdx.graphics.g2d.TextureRegion;
import io.github.libfdx.graphics.g2d.asset.BitmapFont;
import io.github.libfdx.graphics.texture.Texture;
import io.github.libfdx.graphics.texture.TextureDescriptor;

import java.nio.ByteBuffer;

/** Prepare pixels on a worker. Upload on the application thread once both dependencies are ready. */
public final class CardLoader implements AssetLoader<Card> {
    public static final String LOGO = "fdx_logo_dark.png";
    public static final String FONT = "deferred-image/runtime-font.fnt";
    private final GraphicsContext graphics;
    private final Thread applicationThread = Thread.currentThread();
    volatile boolean preparedOnWorker;
    int finalized;

    public CardLoader(GraphicsContext graphics) {
        this.graphics = graphics;
    }

    @Override
    public Class<Card> type() {
        return Card.class;
    }

    @Override
    public FdxFuture<Card> load(AssetLoadContext context, AssetDescriptor<Card> descriptor) {
        int index = Integer.parseInt(descriptor.path());
        String fontPath = descriptor.options().get("font") instanceof String path ? path : FONT;
        var logo = context.dependency(LOGO, TextureRegion.class);
        var font = context.dependency(fontPath, BitmapFont.class);

        FdxFuture<Card> result = FdxFuture.pending();
        context.async(() -> prepare(index)).onSuccess(pixels ->
                context.completeOnUpdate(() -> upload(index, logo.get(), font.get(), pixels))
                        .onSuccess(result::complete)
                        .onFailure(result::completeExceptionally))
                .onFailure(result::completeExceptionally);
        return result;
    }

    private ByteBuffer prepare(int index) {
        if (Thread.currentThread() != applicationThread) preparedOnWorker = true;
        ByteBuffer pixel = ByteBuffer.allocateDirect(4);
        pixel.put((byte)(30 + index * 5)).put((byte)(125 + index * 3)).put((byte)190).put((byte)255);
        return pixel.flip();
    }

    private Card upload(int index, TextureRegion logo, BitmapFont font, ByteBuffer pixels) {
        requireApplicationThread();
        if (!font.hasGlyph('A')) throw new FdxException("Deferred font has no glyph A");
        Texture tile = graphics.device().createTexture(TextureDescriptor.rgba8("Card " + index, 1, 1));
        try {
            graphics.device().writeTexture(tile, pixels);
            finalized++;
            return new Card(index, tile, logo);
        } catch (RuntimeException | Error failure) {
            tile.dispose();
            throw failure;
        }
    }

    void requireApplicationThread() {
        if (Thread.currentThread() != applicationThread) {
            throw new FdxException("GPU upload or assignment ran on a worker");
        }
    }

}
