package io.github.libfdx.graphics.camera.viewport;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.display.Display;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.camera.CameraProjection;
import io.github.libfdx.graphics.camera.controller.CameraPointerRegion;
import io.github.libfdx.graphics.pass.RenderPass;
import io.github.libfdx.math.ClipDepthRange;
import io.github.libfdx.math.Vector3;
import io.github.libfdx.math.spatial.Ray;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ViewportTest {
    private static final float EPSILON = .0005f;

    @Test
    void switchesStrategiesInPlaceAndKeepsTheLastDisplayAndTargetSizes() {
        var fit = new FitViewport(4, 3);
        var pixels = new ScreenViewport(.5f);
        var view = new Viewport(fit);
        CameraPointerRegion input = view;
        assertSame(view, view.strategy(pixels));
        assertEquals(0, view.framebufferWidth());
        view.update(800, 450, 1200, 675);
        assertEquals(400, view.worldWidth());
        assertTrue(input.contains(10, 80));
        assertSame(view, view.strategy(fit));
        assertSame(fit, view.strategy());
        assertBounds(view, 150, 0, 900, 675);
        assertFalse(input.contains(10, 80));
        assertTrue(input.contains(100, 80));

        assertSame(view, view.update(pixels, 450, 800, 675, 1200));
        assertEquals(225, view.worldWidth());
        assertEquals(400, view.worldHeight());
        assertBounds(view.strategy(fit), 0, 347, 675, 506);
        assertFalse(input.contains(100, 80));
        assertTrue(input.contains(100, 400));
    }

    @Test
    void customLayoutControlsPickingCenterAndPerspectiveWithoutAStyleBranch() {
        ViewportStrategy inset = (out, dw, dh, tw, th) ->
                out.set(dw / 2f, dh / 2f, tw / 4, th / 8, tw / 2, th / 2)
                        .center(-15, 10).perspectiveAspect(1.5f).referenceHeight(100);
        var view = new Viewport(inset).update(400, 300, 1000, 600);
        assertEquals(Viewport.Style.CUSTOM, view.style());
        assertBounds(view, 250, 75, 500, 300);
        assertEquals(450, view.perspectiveWidth());
        assertEquals(100, view.screenX());
        assertEquals(112.5f, view.screenY());
        assertFalse(view.contains(200, 112));
        assertTrue(view.contains(200, 113));
        assertFalse(view.contains(300, 187));
        var camera = new Camera().viewport(view, true).update();
        assertEquals(-15, camera.position().x());
        assertEquals(10, camera.position().y());
        var point = new Vector3(-15, 10, 0);
        view.project(camera, point, point);
        assertEquals(200, point.x(), EPSILON);
        assertEquals(187.5, point.y(), EPSILON);
        view.unproject(camera, point, point);
        assertEquals(-15, point.x(), EPSILON);
        assertEquals(10, point.y(), EPSILON);
        camera.projection(CameraProjection.PERSPECTIVE).viewport(view);
        assertEquals(450, camera.viewportWidth());
        assertEquals(300, camera.viewportHeight());
        assertEquals(Math.toDegrees(2 * Math.atan(1.5)), view.verticalFieldOfView(90), EPSILON);

        // All optional overrides must be reset even when the same output storage is reused.
        view.strategy(new ScreenViewport());
        camera.viewport(view);
        assertEquals(1000, view.perspectiveWidth());
        assertEquals(1000, camera.viewportWidth());
        assertEquals(600, camera.viewportHeight());
        assertEquals(200, view.centerX());
        assertEquals(150, view.centerY());
        assertEquals(90, view.verticalFieldOfView(90));
    }

    @Test
    void simultaneousSwitchAndResizeCallsTheStrategyOnceWithTheNewSize() {
        var view = Viewport.screen().update(200, 100);
        int[] calls = {0};
        ViewportStrategy panel = (out, dw, dh, tw, th) -> {
            calls[0]++;
            assertEquals(800, dw);
            assertEquals(600, dh);
            out.set(400, 600, tw / 2, 0, tw - tw / 2, th);
        };
        view.update(panel, 800, 600);
        view.strategy(panel);
        assertEquals(1, calls[0]);
        assertBounds(view, 400, 0, 400, 600);
        view.update(800, 600, 1601, 1200);
        assertEquals(2, calls[0]);
        assertBounds(view, 800, 0, 801, 1200);
        assertTrue(view.contains(400, 300));
    }

    @Test
    void failedCustomStrategiesPreserveTheLastValidStrategyAndAllItsDimensions() {
        var fit = new FitViewport(4, 3);
        var view = new Viewport(fit).update(400, 300, 800, 600);
        assertThrows(FdxException.class, () -> new Viewport(null));
        assertThrows(FdxException.class, () -> view.strategy(null));
        assertThrows(FdxException.class, () -> view.update(null, 1, 1));
        ViewportStrategy[] invalid = {
                (out, dw, dh, tw, th) -> {},
                (out, dw, dh, tw, th) -> out.set(1, 1, 0, 0, 0, th),
                (out, dw, dh, tw, th) -> out.set(1, 1, -1, 0, tw, th),
                (out, dw, dh, tw, th) -> out.set(1, 1, Integer.MAX_VALUE, 0, 10, th),
                (out, dw, dh, tw, th) -> out.set(1, 1, 0, 1, tw, th),
                (out, dw, dh, tw, th) -> out.set(Float.NaN, 1, 0, 0, tw, th),
                (out, dw, dh, tw, th) -> out.set(1, 1, 0, 0, tw, th).center(0, Float.POSITIVE_INFINITY),
                (out, dw, dh, tw, th) -> out.set(1, 1, 0, 0, tw, th).referenceHeight(0),
                (out, dw, dh, tw, th) -> out.set(1, 1, 0, 0, tw, th).perspectiveAspect(-1)
        };
        for (var bad : invalid) {
            assertThrows(FdxException.class, () -> view.strategy(bad));
            assertSame(fit, view.strategy());
            assertBounds(view, 0, 0, 800, 600);
        }
        assertThrows(IllegalStateException.class, () -> view.update((out, dw, dh, tw, th) -> {
            out.set(2, 2, 1, 1, 5, 5);
            throw new IllegalStateException("Failed after writing layout");
        }, 300, 900));
        assertSame(fit, view.strategy());
        assertEquals(4, view.worldWidth());
        assertEquals(400, view.screenWidth());
        assertBounds(view.strategy(new ScreenViewport()), 0, 0, 800, 600);
        assertEquals(400, view.worldWidth());
    }

    @Test
    void fitUsesTheSameRoundedEdgesForRenderingAndLogicalInput() {
        var view = Viewport.fit(16, 9);
        var display = (Display) Proxy.newProxyInstance(Display.class.getClassLoader(),
                new Class<?>[]{Display.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "width" -> 412;
                    case "height" -> 775;
                    case "framebufferWidth" -> 618;
                    case "framebufferHeight" -> 1163;
                    default -> throw new AssertionError(method);
                });
        assertSame(view, view.update(display));
        assertEquals(Viewport.Style.FIT, view.style());
        assertBounds(view, 0, 407, 618, 348);
        // The odd pixel belongs to the top bar, so flipping the Y origin matters.
        assertEquals(408f * 775 / 1163, view.screenY(), EPSILON);
        assertEquals(348f * 775 / 1163, view.screenHeight(), EPSILON);
        assertEquals(412, view.screenWidth());
        CameraPointerRegion region = view;
        assertFalse(region.contains(200, 271));
        assertTrue(region.contains(200, 272));
        assertFalse(region.contains(412, 400));
        assertTrue(view.contains(view.screenX(), view.screenY()));
        assertFalse(view.contains(10, view.screenY() + view.screenHeight()));
        var calls = new ArrayList<String>();
        var pass = (RenderPass) Proxy.newProxyInstance(RenderPass.class.getClassLoader(),
                new Class<?>[]{RenderPass.class}, (proxy, method, args) -> {
                    calls.add(method.getName() + Arrays.toString(args));
                    return null;
                });
        view.apply(pass);
        assertEquals(Arrays.asList("setViewport[0, 407, 618, 348]", "setScissor[0, 407, 618, 348]"), calls);
        view.update(775, 412, 1163, 618);
        assertBounds(view, 32, 0, 1099, 618);
        assertEquals(32f * 775 / 1163, view.screenX(), EPSILON);
        assertEquals(0, view.screenY());
        assertFalse(view.contains(2, 206));
    }

    @Test
    void fillCropsTheDesignWithoutADeviceViewportOutsideTheTarget() {
        var view = Viewport.fill(16, 9).update(900, 900);
        assertBounds(view, 0, 0, 900, 900);
        assertEquals(9, view.worldWidth());
        assertEquals(9, view.worldHeight());
        var camera = new Camera().position(50, 60, 10).viewport(view, true).update();
        assertEquals(8, camera.position().x());
        assertEquals(4.5f, camera.position().y());
        assertEquals(10, camera.position().z());
        var point = new Vector3(3.5f, 9, 0);
        assertSame(point, view.project(camera, point, point));
        assertEquals(0, point.x(), EPSILON);
        assertEquals(0, point.y(), EPSILON);
        view.unproject(camera, point, point);
        assertEquals(3.5f, point.x(), EPSILON);
        assertEquals(9, point.y(), EPSILON);
        view.update(3200, 900);
        assertEquals(4.5f, view.worldHeight());
        assertEquals(53.1301f, view.verticalFieldOfView(90), EPSILON);
    }

    @Test
    void extendShowsMoreWorldUntilAnAxisHitsItsLimit() {
        var view = Viewport.extend(320, 240, 480, 360).update(800, 400);
        assertBounds(view, 0, 0, 800, 400);
        assertEquals(480, view.worldWidth());
        assertEquals(240, view.worldHeight());
        assertEquals(90, view.verticalFieldOfView(90));
        view.update(320, 640);
        assertBounds(view, 0, 140, 320, 360);
        assertEquals(112.61986f, view.verticalFieldOfView(90), EPSILON);
        view.update(1600, 1000);
        assertBounds(view, 0, 0, 1600, 1000);
        assertEquals(384, view.worldWidth());
        assertEquals(240, view.worldHeight());
        var tall = Viewport.extend(320, 240, 480, 0).update(320, 2000);
        assertEquals(2000, tall.worldHeight());
        assertBounds(tall, 0, 0, 320, 2000);
        assertEquals(.75f, Viewport.extend(320, 240).update(240, 320).scaleX(), EPSILON);
    }

    @Test
    void screenAndStretchHandleDensityAndKeepThePoseUnlessCentered() {
        var camera = new Camera().position(12, 34, 7).zoom(2);
        var screen = Viewport.screen(.5f).update(300, 600, 900, 1800);
        assertSame(camera, camera.viewport(screen));
        assertEquals(150, camera.viewportWidth());
        assertEquals(300, camera.viewportHeight());
        assertEquals(12, camera.position().x());
        assertEquals(34, camera.position().y());
        assertEquals(2, camera.zoom());
        assertEquals(60, screen.verticalFieldOfView(60));
        assertEquals(600, Viewport.screen().update(300, 600, 900, 1800).worldHeight());
        var stretch = Viewport.stretch(100, 100).update(400, 200, 800, 400);
        assertBounds(stretch, 0, 0, 800, 400);
        assertEquals(4, stretch.scaleX());
        assertEquals(2, stretch.scaleY());
        camera.projection(CameraProjection.PERSPECTIVE).viewport(stretch, true);
        assertEquals(400, camera.viewportWidth());
        assertEquals(400, camera.viewportHeight());
        assertEquals(12, camera.position().x());
    }

    @Test
    void highDpiPickingAndProjectionRoundTripAcrossDepthConventions() {
        var view = Viewport.fit(4, 3).update(1600, 900, 2400, 1350);
        assertBounds(view, 300, 0, 1800, 1350);
        var camera = new Camera().projection(CameraProjection.PERSPECTIVE)
                .position(0, 0, 0).fieldOfView(90).nearFar(1, 100).viewport(view);
        assertEquals(1350, camera.viewportHeight());
        for (var depth : ClipDepthRange.values()) {
            camera.clipDepthRange(depth);
            var point = new Vector3(1, 1, -2);
            view.project(camera, point, point);
            assertEquals(1025, point.x(), EPSILON);
            assertEquals(225, point.y(), EPSILON);
            var ray = new Ray();
            assertSame(ray, view.getPickRay(camera, point.x(), point.y(), ray));
            assertEquals(.5f, ray.origin().x(), EPSILON);
            assertEquals(.5f, ray.origin().y(), EPSILON);
            assertEquals(-1, ray.origin().z(), EPSILON);
            assertSame(point, view.unproject(camera, point, point));
            assertEquals(1, point.x(), EPSILON);
            assertEquals(1, point.y(), EPSILON);
            assertEquals(-2, point.z(), EPSILON);
        }
    }

    @Test
    void extensionKeepsTheMinimumHorizontalAndVerticalPerspectiveFraming() {
        var view = Viewport.extend(6, 5);
        for (int[] size : new int[][]{{1920, 1080}, {618, 1163}, {1, 1}, {777, 333}, {740, 268}}) {
            int w = size[0], h = size[1];
            view.update(w, h);
            assertBounds(view, 0, 0, w, h);
            for (int degrees : new int[]{44, 64, 68}) {
                double reference = Math.tan(Math.toRadians(degrees * .5)) * Math.max(1, 1.2 * h / w);
                assertEquals(Math.toDegrees(2 * Math.atan(reference)), view.verticalFieldOfView(degrees), EPSILON);
            }
        }
    }

    @Test
    void repeatedResizesKeepPassBoundsAndPointerRoundTripsValid() {
        int[] widths = {168, 240, 320, 360, 375, 390, 412, 540, 640, 740, 812, 1024, 1280, 1920, 2560, 3440, 3840};
        int[] heights = {149, 240, 268, 320, 388, 512, 600, 667, 720, 775, 844, 900, 1024, 1080, 1440, 1920, 2160};
        float[] densities = {.5f, 1, 1.25f, 1.5f, 2, 2.625f, 3};
        Viewport[] views = {Viewport.fit(16, 9), Viewport.fill(16, 9), Viewport.stretch(16, 9),
                Viewport.extend(16, 9), Viewport.extend(16, 9, 23, 15), Viewport.screen(.25f)};
        var camera = new Camera().nearFar(.1f, 20);
        var point = new Vector3();
        for (int w : widths) for (int h : heights) for (float density : densities) {
            int fw = Math.round(w * density), fh = Math.round(h * density);
            for (var view : views) {
                view.update(w, h, fw, fh);
                Supplier<String> context = () -> view.style() + " " + w + "x" + h + " at " + density;
                assertTrue(view.framebufferX() >= 0 && view.framebufferWidth() > 0
                        && view.framebufferX() + view.framebufferWidth() <= fw, context);
                assertTrue(view.framebufferY() >= 0 && view.framebufferHeight() > 0
                        && view.framebufferY() + view.framebufferHeight() <= fh, context);
                assertTrue(view.contains(w * .5f, h * .5f), context);
                assertFalse(view.contains(w, h), context);
                assertFalse(view.contains(-1, -1), context);
                camera.viewport(view, true);
                float x = view.screenX() + .24f * view.screenWidth();
                float y = view.screenY() + .65f * view.screenHeight();
                point.set(x, y, .4f);
                view.unproject(camera, point, point);
                view.project(camera, point, point);
                assertEquals(x, point.x(), .002f, context);
                assertEquals(y, point.y(), .002f, context);
            }
        }
    }

    @Test
    void rejectsInvalidLayoutsAndRetainsTheLastValidLayout() {
        assertThrows(FdxException.class, () -> Viewport.fit(0, 100));
        assertThrows(FdxException.class, () -> Viewport.fill(Float.NaN, 1));
        assertThrows(FdxException.class, () -> Viewport.extend(10, 12, 0, 11));
        assertThrows(FdxException.class, () -> Viewport.extend(10, 12, Float.POSITIVE_INFINITY, 0));
        assertThrows(FdxException.class, () -> Viewport.screen(-1));
        var view = Viewport.fit(4, 3);
        assertFalse(view.contains(0, 0));
        assertEquals(0, view.scaleX());
        assertEquals(0, view.scaleY());
        assertThrows(FdxException.class, () -> view.update(null));
        assertThrows(FdxException.class, () -> new Camera().viewport(view));
        view.update(100, 100);
        assertThrows(FdxException.class, () -> view.verticalFieldOfView(180));
        assertThrows(FdxException.class, () -> view.update(0, 20));
        assertThrows(FdxException.class, () -> view.update(50, 60, 100, -1));
        assertBounds(view, 0, 12, 100, 75);
        assertBounds(view.update(1, 100), 0, 49, 1, 1);
    }

    private static void assertBounds(Viewport view, int x, int y, int width, int height) {
        assertEquals(x, view.framebufferX());
        assertEquals(y, view.framebufferY());
        assertEquals(width, view.framebufferWidth());
        assertEquals(height, view.framebufferHeight());
    }

}
