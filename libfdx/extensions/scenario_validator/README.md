# Scenario Validator

The scenario validator drives complete application flows through normal input,
update, event, probe, and capture boundaries. It can validate UI behavior, game
state, tool workflows, and project-specific runtime conditions without adding a
service to `Fdx`.

The `core` module is UI-neutral. The optional `ui-kit` module adds selectors,
actions, waits, and assertions for [UI Kit](../../../docs/UI_KIT.md). Normal
runtime and UI modules do not depend on validation.

## Authoring A Scenario

A scenario is an ordered sequence of setup, actions, bounded waits, assertions,
captures, and narrowly scoped callbacks:

```java
Scenario scenario = Scenario.named("main-menu-to-play")
    .setup(MainMenuSetup::new)
    .content(MainMenuSetup::build)
    .action(UiScenarioActions.click("menu.playButton"))
    .waitFor(ScenarioWaits.event("game.started").timeoutMillis(5000))
    .action(ScenarioActions.key(Key.W).holdFrames(60))
    .expect(UiScenarioAssertions.visible("hud.healthBar"))
    .expect(ScenarioAssertions.probe(
        PlayerProbe.class,
        probe -> probe.position().x > 10));
```

Catalogs group stable scenario names for selection and reporting. Renaming a
scenario also changes its default report/capture identity.

Every wait has an explicit or configured timeout and advances with application
frames/validation time; waits never sleep or busy-loop on the render thread.
Provider and worker threads enqueue work rather than invoking scenario
callbacks directly.

Project probes are the preferred boundary for application-specific state. Use
a custom callback only when built-in operations, adapters, and probes cannot
express the behavior cleanly.

## UI Selection

The UI adapter primarily selects nodes by stable developer-facing validation
IDs:

```java
Ui.modifier().validationId("settings.applyButton")
```

Validation IDs do not affect layout, drawing, input, focus, or accessibility.
Semantic labels may be used as a fallback; text/type selectors are less stable.

## Modes And Captures

| Mode | Behavior |
| --- | --- |
| `behavior` | Runs selected scenarios without enforcing visual baselines. |
| `visual` | Runs baseline-bearing scenarios and requires their captures. |
| `mixed` | Runs all selected scenarios and enforces declared baselines. |

Capture policies are `all`, `failed`, `none`, and `scenario-listed`. A scenario
that requires a visual baseline fails when no capture or baseline is available,
regardless of capture policy. A generated capture is evidence only after it is
inspected or compared under the validation plan.

## Reusable frame comparisons

Use `io.github.libfdx:scenario_validator` at the same version as your other
libFDX modules. `io.github.libfdx.validation.scenario.capture.VisualRegression` compares
two decoded frames synchronously without a provider, UI, or image codec dependency.
Keep both pixel sources alive during the call. For a JVM test, load a reviewed
PNG as `expected` and a fresh capture as `actual` with `ImageIO.read`.

```java
var reference = new VisualRegression.Image(expected.getWidth(), expected.getHeight(), expected::getRGB);
var frame = new VisualRegression.Image(actual.getWidth(), actual.getHeight(), actual::getRGB);
var diff = new BufferedImage(frame.width(), frame.height(), BufferedImage.TYPE_INT_RGB);
var check = VisualRegression.compare(reference, frame, VisualRegression.Tolerance.EXACT, diff::setRGB);
ImageIO.write(diff, "png", new File(output, "scene-difference.png"));
if (!check.matched()) throw new AssertionError(check.summary());
```

For tightly packed libFDX framebuffer bytes use
`VisualRegression.Image.rgba8(width, height, buffer, true)` to convert bottom-first
rows. Top-first RGBA data uses `false`. The buffer is borrowed. Use a canvas
capture where synchronous readback is unavailable. Match dimensions, color space
and alpha convention. Fix the camera, time, seed and loading state before capture.
Keep references separate from test output and review changes before replacing them.

The default example requires exact equality. A tolerance such as
`new VisualRegression.Tolerance(2, 10, 0, false)` ignores alpha, allows up to
ten pixels to exceed two RGB levels, and still fails on any unexpected black.
Magenta highlights pixels whose brightest RGB channel fell from above 32 to 8
or less. Red marks other differences. These counts locate symptoms. They cannot
identify the underlying shader fault by themselves.

For scenario reports, return `capture.baseline(referencePath, check)` from your
capture driver and call `visualBaselineRequired()` on the scenario. Check
`report.passed()` in visual or mixed mode to fail the build.

### GitHub Actions for a consuming project

Define a named Gradle verification task that renders your fixture, checks the
active provider, compares against the reference, and fails on missing input or
mismatch. Write fresh `*-actual.png` captures under `build/visual-regression/`.
Keep expected and difference PNGs, logs and an optional `checklist.md` beside
them. The [reusable workflow](../../../.github/workflows/visual-regression.yml)
runs your wrapper, requires a capture on success, and retains evidence for five
days even on failure. The Gradle task owns the comparison and pass criteria.

```yaml
on: [pull_request]
permissions:
  contents: read
jobs:
  visuals:
    uses: libfdx/libfdx/.github/workflows/visual-regression.yml@master
    with:
      runner: ubuntu-24.04
      environment: linux-mesa
      task: ':game:verify_visuals'
      artifact: game-linux
```

Pin the workflow to a reviewed commit for reproducibility. Choose `standard`
to use an installed environment, `linux-mesa` for Xvfb with Mesa,
`linux-chrome-software` to select installed Chrome's SwiftShader Vulkan driver
for a software browser task, or `android-emulator` for an API 35 emulator.
Each matrix job needs a unique artifact name.
See the [libFDX matrix](../../../tests/README.md#visual-regression)
for platform-specific examples and limitations.

## Configuration

| System property | Meaning |
| --- | --- |
| `libfdx.validation.scenario` | One name, comma-separated names, or `all`. |
| `libfdx.validation.mode` | `behavior`, `visual`, or `mixed`. |
| `libfdx.validation.timeoutMs` | Default timeout for waits. |
| `libfdx.validation.events` | Include recent event history in results. |
| `libfdx.validation.capture` | `all`, `failed`, `none`, or `scenario-listed`. |
| `libfdx.validation.stepDelaySeconds` | Minimum elapsed time between steps. |

`ScenarioValidationConfig` owns these semantics. Hosts forward configuration
rather than maintaining another property model.

## Results And Performance

Failures identify the scenario/operation, expected and resolved state, elapsed
wait, recent events when enabled, and relevant capture/baseline paths. Platform
matrix cells use `PASS`, `BLOCKED`, or `NOT_RUN`, with a reason for every
non-pass result.

Scenario construction and failure reporting may allocate. Enabling validation
must not add steady-state allocation to normal input, update, layout,
rendering, networking, or game-loop paths.

Exact declarations remain in source/Javadocs, and executable behavior remains
in the scenario-validator tests.
