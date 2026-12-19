package io.github.libfdx.samples.cedarinlet.ui;

import io.github.libfdx.Fdx;
import io.github.libfdx.files.DefaultFileSystem;
import io.github.libfdx.input.DefaultInput;
import io.github.libfdx.storage.DefaultStorage;
import io.github.libfdx.ui.Ui;
import io.github.libfdx.ui.UiToolkit;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

final class TouchControlsTest {
    @Test
    void menuPreferencesSurviveReopeningAndOnlyMirrorControlPositions(@TempDir Path home) {
        var storage = new DefaultStorage(new DefaultFileSystem(home.resolve("local").toFile(),
                home.resolve("external").toFile(), home.resolve("cache").toFile()));
        Fdx fdx = (Fdx) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {Fdx.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("storage")) return storage;
                    throw new AssertionError(method);
                });
        var input = new DefaultInput();
        var root = new UiToolkit(null).root(null, null).allowFontFallback(true).input(input);
        try {
            root.resize(320, 240);
            var original = new TouchControls(fdx, true);
            root.setContent(ui -> ui.stack(Ui.modifier().fill(), panel ->
                    original.options(panel, root, 10, 10, 140, 44, 20)));
            root.update(0);
            input.dispatchTouchDown(1, 80, 30, 1);
            input.dispatchTouchUp(1, 80, 30, 0);
            input.dispatchTouchDown(2, 240, 30, 1);
            input.dispatchTouchUp(2, 240, 30, 0);
            var restored = new TouchControls(fdx, true);
            assertEquals(20, restored.action(320, 252, 166, 48, false).offsetX());
            assertEquals(252, new TouchControls(fdx, false).action(320, 252, 166, 48, false).offsetX());
            root.setContent(ui -> ui.stack(Ui.modifier().fill(), panel -> {
                restored.stick(panel, 320, 240, "Move");
                panel.virtualButton("Walk", restored.action(320, 252, 166, 48, false), () -> {});
            }));
            root.update(0);
            assertTrue(root.handlesPointerAt(44, 190));
            assertFalse(root.handlesPointerAt(160, 190));
            input.dispatchTouchDown(3, 205, 120, 1);
            var move = restored.movement();
            assertTrue(move.down());
            assertEquals(0, move.x());
            input.dispatchTouchMoved(3, 267, 120, 1);
            assertEquals(1, move.x());
            assertEquals(-29, move.baseOffsetX());
            root.releaseHolds();
            assertFalse(move.down());
        } finally {
            root.dispose();
        }
    }

}
