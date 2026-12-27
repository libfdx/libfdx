package io.github.libfdx.assets;

import io.github.libfdx.Fdx;
import io.github.libfdx.assets.loaders.image.ImageData;
import io.github.libfdx.audio.Audio;
import io.github.libfdx.audio.Sound;
import io.github.libfdx.audio.music.Music;
import io.github.libfdx.audio.music.MusicBuffering;
import io.github.libfdx.audio.pcm.PcmData;
import io.github.libfdx.audio.pcm.PcmStream;
import io.github.libfdx.core.FdxException;
import io.github.libfdx.core.ProviderId;
import io.github.libfdx.core.concurrent.FdxFuture;
import io.github.libfdx.files.FileDataSource;
import io.github.libfdx.files.FileHandle;
import io.github.libfdx.files.FileSystem;
import io.github.libfdx.graphics.Graphics;
import io.github.libfdx.graphics.GraphicsContext;
import io.github.libfdx.graphics.GraphicsDevice;
import io.github.libfdx.graphics.g2d.TextureRegion;
import io.github.libfdx.graphics.g2d.asset.BitmapFont;
import io.github.libfdx.graphics.g2d.atlas.SpriteAtlas;
import io.github.libfdx.graphics.g3d.asset.G3DAssetLoaders;
import io.github.libfdx.graphics.g3d.lighting.ImageBasedLighting3D;
import io.github.libfdx.graphics.g3d.model.Model;
import io.github.libfdx.graphics.texture.Texture;
import io.github.libfdx.json.JsonValue;
import io.github.libfdx.tiled.TiledMap;
import io.github.libfdx.tiled.TiledMapLoader;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.*;

final class AssetsTest {
    private final Map<String, byte[]> files = new HashMap<>();
    private int reads;
    private int uploads;
    private int disposals;
    private int submissions;
    private int closedStreams;

    @Test
    void defaultLoadersShareAnImageAndScopedGpuResultsAcrossBatches() throws Exception {
        var png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB), "png", png);
        files.put("page.png", png.toByteArray());
        files.put("icon.json", """
                {"version":1,"alpha":"straight","pages":[{"image":"page.png","width":1,"height":1}],
                "sprites":[{"name":"logo","page":0,"x":0,"y":0,"width":1,"height":1,
                "originalWidth":1,"originalHeight":1,"trimX":0,"trimY":0,"pivotX":0.5,"pivotY":0.5}]}
                """.getBytes(StandardCharsets.UTF_8));
        files.put("font.fnt", """
                info face=Test size=8
                common lineHeight=8 base=8
                page id=0 file=page.png
                char id=65 x=0 y=0 width=1 height=1 xoffset=0 yoffset=0 xadvance=5 page=0
                """.getBytes(StandardCharsets.UTF_8));

        Fdx fdx = services(null);
        AssetManager assets = Assets.create(fdx);
        assertEquals(0, reads);
        var level = assets.createScope();
        var hud = level.createBatch();
        var scene = level.createBatch();
        hud.load("page.png", TextureRegion.class);
        hud.load("icon.json", SpriteAtlas.class);
        scene.load("page.png", Texture.class);
        scene.load("page.png", ImageData.class);
        hud.whenReady(() -> assertNotNull(level.get("icon.json", SpriteAtlas.class).find("logo")));
        scene.whenReady(() -> assertNotNull(level.get("page.png", Texture.class)));
        assertTrue(assets.update());
        assertTrue(hud.isReady() && scene.isReady());
        assertSame(level.get("page.png", TextureRegion.class).texture(),
                level.get("icon.json", SpriteAtlas.class).find("logo").region().texture());
        assertEquals(2, reads);
        assertEquals(1, uploads);
        level.dispose();
        assertEquals(1, disposals);

        assets.load("font.fnt", BitmapFont.class);
        assets.load("icon.json", JsonValue.class);
        assets.load("icon.json", byte[].class);
        assets.whenReady(() -> assertTrue(assets.get("font.fnt", BitmapFont.class).hasGlyph('A')));
        assertTrue(assets.update());
        assertNotNull(assets.get("icon.json", JsonValue.class));
        assertArrayEquals(files.get("icon.json"), assets.get("icon.json", byte[].class));
        assets.dispose();
        assertEquals(2, disposals);
    }

    @Test
    void absentAudioLeavesAllAudioTypesUnregisteredAndLowLevelManagerStaysEmpty() {
        Fdx fdx = services(null);
        AssetManager assets = Assets.create(fdx);
        missing(assets, Sound.class);
        missing(assets, PcmData.class);
        missing(assets, Music.class);
        assets.dispose();
        AssetManager bare = new DefaultAssetManager(fdx.files());
        missing(bare, Texture.class);
        missing(bare, byte[].class);
        bare.dispose();
        assertEquals(0, reads);
    }

    @Test
    void extensionsRequireExplicitRegistrationAndCanBeOverriddenBeforeLoading() {
        Fdx fdx = services(null);
        AssetManager basic = Assets.create(fdx);
        AssetManager extended = Assets.create(fdx);
        TiledMapLoader.register(extended);
        G3DAssetLoaders.register(extended, fdx.graphics().main());
        missing(basic, TiledMap.class);
        missing(basic, Model.class);
        missing(basic, ImageBasedLighting3D.class);

        var override = new byte[] { 7 };
        extended.registerLoader(byte[].class, new AssetLoader<byte[]>() {
            @Override
            public Class<byte[]> type() {
                return byte[].class;
            }

            @Override
            public FdxFuture<byte[]> load(AssetLoadContext context, AssetDescriptor<byte[]> descriptor) {
                return FdxFuture.completed(override);
            }

        });
        assertSame(override, extended.load("data", byte[].class).asset());
        assertFalse(extended.load("level.tmj", TiledMap.class).future().isDone());
        assertFalse(extended.load("ship.gltf", Model.class).future().isDone());
        assertFalse(extended.load("sky.fdxibl", ImageBasedLighting3D.class).future().isDone());
        extended.dispose();
        assertFalse(basic.isDisposed());
        basic.dispose();
    }

    @Test
    void noStreamsStillAllowsSoundAndPcm() {
        AssetManager assets = Assets.create(services(audio(0)));
        missing(assets, Music.class);
        assets.load("effect.wav", PcmData.class);
        assets.load("effect.wav", Sound.class);
        assets.whenReady(() -> assertNotNull(assets.get("effect.wav", Sound.class)));
        assertTrue(assets.update());
        assertEquals(1, reads);
        assets.dispose();
    }

    @Test
    void musicUsesDefaultBufferingAndBorrowsTheExecutorAndAudio() {
        AssetExecutor executor = proxy(AssetExecutor.class, (method, args) -> {
            assertEquals("submit", method);
            submissions++;
            ((Runnable) args[0]).run();
            return true;
        });
        AssetManager assets = Assets.create(services(audio(1)), executor);
        assets.load("effect.wav", Music.class);
        assets.whenReady(() -> assertNotNull(assets.get("effect.wav", Music.class)));
        assertTrue(assets.update());
        assertTrue(submissions > 0);
        assertEquals(0, closedStreams);
        assets.dispose();
        assertEquals(1, closedStreams);
    }

    private void missing(AssetManager assets, Class<?> type) {
        var handle = assets.load("missing", type);
        var error = assertThrows(FdxException.class, handle.future()::get);
        assertTrue(error.getMessage().contains("No asset loader registered"));
        assets.unload("missing");
    }

    private Fdx services(Audio audio) {
        GraphicsDevice device = proxy(GraphicsDevice.class, (method, args) -> switch (method) {
            case "createTexture" -> proxy(Texture.class, (operation, params) -> switch (operation) {
                case "width", "height" -> 1;
                case "dispose" -> { disposals++; yield null; }
                case "isDisposed" -> false;
                default -> throw new AssertionError(operation);
            });
            case "writeTexture" -> { uploads++; yield null; }
            default -> throw new AssertionError(method);
        });
        GraphicsContext context = proxy(GraphicsContext.class, (method, args) -> switch (method) {
            case "device" -> device;
            case "providerId" -> ProviderId.of("gl");
            default -> throw new AssertionError(method);
        });
        Graphics graphics = proxy(Graphics.class, (method, args) -> context);
        FileSystem system = proxy(FileSystem.class, (method, args) -> {
            String name = (String) args[0];
            return proxy(FileHandle.class, (operation, params) -> switch (operation) {
                case "readBytes" -> { reads++; yield FdxFuture.completed(files.get(name)); }
                case "openRead" -> FdxFuture.completed(stream(files.get(name)));
                default -> throw new AssertionError(operation);
            });
        });
        return proxy(Fdx.class, (method, args) -> switch (method) {
            case "files" -> system;
            case "graphics" -> graphics;
            case "audio" -> audio;
            default -> throw new AssertionError(method);
        });
    }

    private Audio audio(int streams) {
        files.put("effect.wav", ByteBuffer.allocate(48).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(0x46464952).putInt(40).putInt(0x45564157).putInt(0x20746d66).putInt(16)
                .putShort((short) 1).putShort((short) 1).putInt(48000).putInt(96000)
                .putShort((short) 2).putShort((short) 16).putInt(0x61746164).putInt(4).putInt(0).array());
        return proxy(Audio.class, (method, args) -> switch (method) {
            case "isDisposed" -> false;
            case "maxMusicStreams" -> streams;
            case "createSound" -> proxy(Sound.class, (operation, params) -> null);
            case "createMusic" -> {
                assertSame(MusicBuffering.DEFAULT, args[1]);
                PcmStream stream = (PcmStream) args[0];
                yield proxy(Music.class, (operation, params) -> {
                    assertEquals("dispose", operation);
                    stream.dispose();
                    return null;
                });
            }
            default -> throw new AssertionError(method);
        });
    }

    private FileDataSource stream(byte[] bytes) {
        return proxy(FileDataSource.class, (method, args) -> switch (method) {
            case "isDisposed" -> closedStreams != 0;
            case "dispose" -> { closedStreams++; yield null; }
            case "isSeekable" -> true;
            case "maxReadBytes" -> 4096;
            case "length" -> (long) bytes.length;
            case "read" -> {
                int offset = Math.toIntExact((Long) args[0]);
                int count = Math.min((Integer) args[3], bytes.length - offset);
                System.arraycopy(bytes, offset, args[1], (Integer) args[2], count);
                yield FdxFuture.completed(count == 0 ? -1 : count);
            }
            default -> throw new AssertionError(method);
        });
    }

    private static <T> T proxy(Class<T> type, BiFunction<String, Object[], Object> call) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
                (proxy, method, args) -> call.apply(method.getName(), args)));
    }

}
