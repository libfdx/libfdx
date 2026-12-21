package io.github.libfdx.tests;

import io.github.libfdx.Fdx;
import io.github.libfdx.graphics.camera.Camera;
import io.github.libfdx.graphics.camera.controller.CameraController2D;
import io.github.libfdx.input.Input;
import io.github.libfdx.input.InputAdapter;
import io.github.libfdx.input.Key;
import io.github.libfdx.input.MouseButton;
import io.github.libfdx.input.event.KeyEvent;
import io.github.libfdx.input.event.PointerEvent;
import io.github.libfdx.input.event.TouchEvent;
import io.github.libfdx.input.event.TouchPoint;
import io.github.libfdx.tests.utils.fog.FogCourtyard2D;
import io.github.libfdx.tests.utils.fog.FogExploration;
import io.github.libfdx.tests.utils.fog.FogMovement;
import io.github.libfdx.tests.utils.fog.FogSceneLayout;
import io.github.libfdx.tests.utils.shared.GraphicsParityTest;
import io.github.libfdx.ui.Ui;
import io.github.libfdx.ui.UiBooleanState;
import io.github.libfdx.ui.UiRoot;
import io.github.libfdx.ui.UiToolkit;
import io.github.libfdx.ui.style.UiColor;
import io.github.libfdx.ui.style.UiStyle;
import io.github.libfdx.ui.style.UiTextStyle;
import io.github.libfdx.ui.text.UiFont;

/**
 * Top-down counterpart of the 3D courtyard. Both scenes use the same map,
 * solid obstacle bounds, walking route and continuous, persistent exploration.
 * Scenery stays opaque beneath the fog; only the covering darkness changes.
 */
public class FogOfWar2DTest extends GraphicsParityTest {
    private static final float[][] ROUTE = FogSceneLayout.ROUTE;
    private final FogExploration explored = new FogExploration();
    private final UiBooleanState dimExplored = Ui.state(true);
    private final FogMovement movement = new FogMovement();
    private final Camera camera = new Camera().nearFar(.1f, 10);
    private FogCourtyard2D scene;
    private CameraController2D cameraInput;
    private Input input;
    private InputAdapter controls;
    private UiRoot hud;
    private int waypoint = 1, movementTaps, touchId = -1, viewHeight;
    private float targetX, targetZ;
    private boolean demo, walkingToTarget, following = true;

    public FogOfWar2DTest(long frames) { super(frames); }

    @Override
    public void create(Fdx fdx) {
        initialize(fdx, "FogOfWar2DTest");
        input = fdx.input();
        demo = exitAfterFrames != 0;
        scene = new FogCourtyard2D(graphics);
        FogSceneLayout.populate((model, x, y, z, scale, halfWidth, halfDepth, radius) ->
                movement.obstacle(x, z, halfWidth, halfDepth));
        cameraInput = new CameraController2D(input, camera).touchEnabled(false)
                .pointerRegion(this::insideScene).activationListener(() -> following = false);
        controls = new InputAdapter() {
            @Override
            public boolean keyDown(KeyEvent event) {
                if (event.key() == Key.SPACE) { following = true; return true; }
                int bit = movementBit(event.key());
                movementTaps |= bit;
                return bit != 0;
            }
            @Override
            public boolean pointerDown(PointerEvent event) {
                if (event.button() != MouseButton.LEFT || !insideScene(event.x(), event.y())) return false;
                destination(event.x(), event.y());
                return true;
            }
            @Override
            public boolean touchDown(TouchEvent event) {
                TouchPoint point = event.point();
                if (point == null || touchId != -1 || !insideScene(point.x(), point.y())) return false;
                touchId = point.id();
                destination(point.x(), point.y());
                return true;
            }
            @Override
            public boolean touchMoved(TouchEvent event) {
                TouchPoint point = event.point();
                if (point == null || point.id() != touchId) return false;
                destination(point.x(), point.y());
                return true;
            }
            @Override
            public boolean touchUp(TouchEvent event) {
                if (event.point() == null || event.point().id() != touchId) return false;
                touchId = -1;
                return true;
            }
        };
        input.addProcessor(controls);
        UiTextStyle text = UiTextStyle.text().font(UiFont.freeType("font/freetype/lsans.ttf", 18))
                .size(18).lineHeight(24).color(UiColor.rgba8888(0xe4edf5ff));
        hud = new UiToolkit(fdx.files()).theme(Ui.darkTheme().text(UiStyle.style().text(text)))
                .root(display, graphics).input(input);
        hud.setContent(ui -> ui.column(Ui.modifier().fill().padding(22).gap(5), page -> {
            page.text("THE HIDDEN COURTYARD  /  2D", Ui.modifier().fillWidth().height(28));
            page.text(dimExplored.get() ? "Nearby: clear  ·  Explored: dim  ·  Unexplored: hidden"
                    : "Explore the forest. Cleared ground stays visible.", Ui.modifier().fillWidth().minHeight(26));
            page.text("WASD / arrows or click / tap to walk  ·  Right-drag to pan  ·  Wheel to zoom",
                    Ui.modifier().fillWidth().minHeight(32));
            page.spacer(Ui.modifier().weight(1));
            page.row(Ui.modifier().fillWidth().gap(10).height(32), row -> {
                row.checkbox(Ui.modifier().semanticLabel("Dim explored areas"), dimExplored);
                row.text("Dim explored areas (50%)", Ui.modifier().fillWidth());
            });
            page.row(Ui.modifier().gap(12).height(42), row -> {
                row.button("Auto walk / pause", Ui.modifier().width(180), () -> {
                    demo = !demo; walkingToTarget = false;
                    if (demo) following = true;
                });
                row.button("Restart", Ui.modifier().width(110), this::restart);
                row.button("Follow player", Ui.modifier().width(145), () -> following = true);
                row.button("Zoom +", Ui.modifier().width(100), () -> zoom(.8f));
                row.button("Zoom -", Ui.modifier().width(100), () -> zoom(1.25f));
            });
        }));
        updateViewport();
        restart();
        markCreated();
        logger.info("FogOfWar2DTest: 48x40 courtyard, solid obstacles and persistent exploration; provider="
                + graphics.providerId().value());
    }

    private boolean insideScene(int x, int y) {
        return x >= 0 && x < display.width() && y > 120 && y < display.height() - 112;
    }

    private void destination(int x, int y) {
        targetX = camera.position().x() + (x - display.width() * .5f) * camera.zoom();
        targetZ = -camera.position().y() + (y - display.height() * .5f) * camera.zoom();
        walkingToTarget = true;
        demo = false;
    }

    private static int movementBit(Key key) {
        return switch (key) {
            case D, RIGHT -> 1; case A, LEFT -> 2; case W, UP -> 4; case S, DOWN -> 8; default -> 0;
        };
    }

    private void restart() {
        movement.x = ROUTE[0][0]; movement.z = ROUTE[0][1]; waypoint = 1;
        movementTaps = 0; walkingToTarget = false; following = true;
        explored.dimExplored(dimExplored.get());
        explored.reset(); explored.reveal(movement.x, movement.z); explored.settle();
        camera.position(movement.x, -movement.z + 1.6f, 1).update();
    }

    private void zoom(float factor) {
        float height = Math.max(1, display.height());
        camera.zoom(Math.max(12 / height, Math.min(38 / height, camera.zoom() * factor))).update();
    }

    private void updateViewport() {
        int width = Math.max(1, display.width()), height = Math.max(1, display.height());
        float worldHeight = viewHeight == 0 ? 20 : camera.zoom() * viewHeight;
        if (height != viewHeight) camera.zoom(worldHeight / height);
        viewHeight = height;
        camera.viewport(width, height);
        cameraInput.zoomRange(12f / height, 38f / height);
    }

    private boolean walkToward(float x, float z, float speed, float delta) {
        float dx = x - movement.x, dz = z - movement.z;
        float distance = (float)Math.sqrt(dx * dx + dz * dz);
        if (distance < .08f) return true;
        float step = Math.min(distance, speed * delta);
        movement.move(dx / distance * step, dz / distance * step);
        return false;
    }

    @Override
    public void render() {
        float delta = Math.min(application.deltaTime(), .05f);
        float sideways = (input.isKeyPressed(Key.D) || input.isKeyPressed(Key.RIGHT) || (movementTaps & 1) != 0 ? 1 : 0)
                - (input.isKeyPressed(Key.A) || input.isKeyPressed(Key.LEFT) || (movementTaps & 2) != 0 ? 1 : 0);
        float forward = (input.isKeyPressed(Key.W) || input.isKeyPressed(Key.UP) || (movementTaps & 4) != 0 ? 1 : 0)
                - (input.isKeyPressed(Key.S) || input.isKeyPressed(Key.DOWN) || (movementTaps & 8) != 0 ? 1 : 0);
        movementTaps = 0;
        if (sideways != 0 || forward != 0) {
            demo = false; walkingToTarget = false; following = true;
            float distance = 3.6f * delta / Math.max(1, (float)Math.sqrt(sideways * sideways + forward * forward));
            movement.move(sideways * distance, -forward * distance);
        } else if (walkingToTarget) {
            float previousX = movement.x, previousZ = movement.z;
            if (walkToward(targetX, targetZ, 3.6f, delta)
                    || (delta > 0 && previousX == movement.x && previousZ == movement.z)) walkingToTarget = false;
        } else if (demo && walkToward(ROUTE[waypoint][0], ROUTE[waypoint][1], 2.7f, delta)) {
            logger.info("FogOfWar2DTest patrol reached waypoint " + waypoint);
            waypoint = (waypoint + 1) % ROUTE.length;
        }
        explored.dimExplored(dimExplored.get());
        explored.reveal(movement.x, movement.z); explored.update(delta);
        updateViewport();
        if (following) {
            float blend = 1 - (float)Math.exp(-delta * 9);
            camera.position(camera.position().x() + (movement.x - camera.position().x()) * blend,
                    camera.position().y() + (-movement.z + 1.6f - camera.position().y()) * blend, 1);
        }
        cameraInput.update(delta);
        scene.render(camera, explored, movement.x, movement.z, walkingToTarget, targetX, targetZ);
        hud.update(delta); hud.render(); finishFrame();
    }

    @Override
    public void resize(int width, int height) { if (hud != null) hud.resize(width, height); }

    @Override
    public void dispose() {
        if (input != null && controls != null) input.removeProcessor(controls);
        dispose(hud); dispose(cameraInput); dispose(scene);
        verifyDisposed();
    }
}
