# Cedar Inlet

Walk through the lakeside freight house, follow the dirt track to the dock or paddle a five-metre canoe to the forested point. Choose **Walk** to start facing the open freight doors. Hold **W** to follow the rails. Turn right at **01 Dispatch** and walk through the office, pump room and service bay. The side doors lead back to the rails. Turn towards the entrance for afternoon light through the arched windows.

Choose **Sand beach** or **Snowy inlet** in the main or pause menu to start on foot across the lake. Follow the strand to the rocky headland, or walk along the snowy channel. Press **F** for free flight. Over the lake, hold **Q** to dive and **E** to surface. Press **F** again to return or **X** to land. Both destinations share the lake with the dock. **Snowy inlet** sets winter across the basin, including the route back to the dock. **Sand beach** restores summer. Moving between the two locations keeps your chosen light. You can also paddle into the channel.

A direct start at either shore opens a break in the morning clouds. Choose a time or adjust the sky first to keep your own lighting. Changing destinations during play preserves the current sky.

For the windowless room, go straight through **01 Dispatch** to the **04 Switchgear** sign on the far wall. Switch on the flashlight and turn right at the yellow arrow. Turn left around the end of the partition and take a few steps toward the meters to clear the storage rack. The room stays dark even in the afternoon.

Follow the trail to the dock and turn inland at the foot of the gangway. Climb the four steps to the keeper’s cabin. Press **Q** close to the green door, or tap **Door** on the touchscreen. Stand clear of the inward swing. You can close the door from inside. The table, bed, stove and cabinets have solid footprints.

Select **Morning**, **Afternoon** or **Night** in the main or pause menu. These set the starting sun or moon position, sky lighting and local reflections. The first morning selection loads a second panorama and probe.

Press **G** and open **Sun & clouds** to move the light. Azimuth turns clockwise from north and elevation sets its height above the horizon. The same controls move the moon at night. **Cloud cover** thins the whole cloud layer. Set it to zero for clear skies. **Clear around sun** opens a feathered gap with the chosen angular radius and lets direct light through. Leave cloud cover high to keep clouds elsewhere in the sky. **Reset** restores the current preset direction, full cloud cover and no gap.

These adjustments last for the session. Choosing a time of day restores its light direction and preserves the cloud controls. With shadows and indirect lighting enabled, sunlight bouncing off surfaces inside both buildings follows the sliders. While dragging, direct light, building shadows and their diffuse bounce update immediately. The terrain shadow maps and cloud lighting refresh after the angle holds steady for 75 ms. Diffuse skylight, fixed fixtures and local reflection captures stay tied to the selected time of day.

[Play Cedar Inlet in your browser](https://libfdx.github.io/samples/3d/cedar-inlet/).

| Control | Action |
| --- | --- |
| E | Leave the canoe view for the freight house entrance or return to the canoe. |
| W / S or Up / Down | Walk or paddle forward and back. Release to coast in the canoe. |
| A / D or Left / Right | Step sideways on foot or steer the canoe. |
| Shift | Run on foot or paddle faster while moving forward. |
| B | Toggle the flashlight on foot. On touchscreens use **Lamp**. |
| C | Cycle through the chase camera, the bow view and orbit. On foot, return to the canoe. |
| V | Cycle through Current (original), Screen-space displacement, Material parallax and Silhouette POM (pebble bank). |
| I | Toggle wireframe and the triangle counters. H hides the legend. |
| Q on foot | Open or close the cabin door when in reach. |
| F | Detach the camera or return to the previous view. In flight, left-drag to look, use W/A/S/D to fly, E/Q to rise or descend, Shift to fly faster, and the wheel to adjust speed. |
| X in flight | Land and walk on the ground below. Over water or a blocked spot, start at the freight entrance. |
| Left-drag / mouse wheel | Look around and zoom. In chase view the camera orbits the moving canoe. In bow view the wheel changes the field of view. |
| R | Return the canoe and camera to the dock. |
| T / L | Cycle through afternoon, morning and night / trigger distant lightning. |
| Space | Pause or resume the simulation. |
| H | Hide or restore the entire interface, including menus, FPS, wireframe counters and the benchmark timeline. |
| Escape | Open the main menu, return from Settings, or resume play. |

The lake stays animated while the scene loads. The cabin and dock appear together once the roof, walls and door are ready. Progress appears near the bottom of the window. Travel and settings become available when the full scene is ready.

Desktop uses a bounded worker pool for loading and mesh preparation. The browser requests scene assets asynchronously and builds geometry in short slices that yield to the event loop. Both paths limit the number of pending images and upload geometry a page at a time on the graphics thread. The time budget applies between operations. An individual upload or driver shader compilation can take longer. Optional parallax, silhouette and wireframe pipelines start when selected.

Choose **Play**, then press a movement key to take the helm. The FPS counter beside the top-right menu button shows the average over the last second. Both stay visible when the controls hint is hidden. The simulation continues behind the menu.

On foot, left-drag to look around. Walking follows the terrain, gangway, dock and freight floor. Water, trunks, rocks, cargo and walls block the route.

On touch-first browsers the first tap requests fullscreen. If the browser declines or you exit fullscreen, the game continues in the visible viewport. Use the stick to walk or paddle and steer. Drag outside the controls with another finger to look around. Hold **Fast** to paddle harder or **Run** to sprint. Tap **Walk** or **Canoe** to change travel mode. **View** changes cameras and **Dock** resets the canoe. On foot, **Lamp** toggles the flashlight and **Door** replaces **Dock** near a door.

The bottom row of the touch menu shows the current control layout. Tap **Stick on left** to swap the stick and action buttons. Tap **Fixed stick** to cycle through **Floating** and **Dynamic** and back to **Fixed**. A floating stick starts where you touch the movement area. A dynamic stick also follows your finger when you drag beyond its normal reach. Touch-first browsers remember both choices locally when storage is available.

## Freight house

The project generator includes the finished models and textures in `assets/`.
For links to files under `art/` and the Blender tasks below, use the
[Cedar Inlet source checkout](https://github.com/libfdx/libfdx/tree/master/samples/3d/cedar-inlet).

The [warehouse scene](art/models/warehouse/warehouse.blend) contains the 17.5 × 30.8 m hall, a 12 m wide west wing and an 8 × 10.3 m electrical room. It links the furnished interior from the [cabin scene](art/models/cabin/cabin.blend) for the combined lighting bake. Edit the cabin in its own file. The front sill is at (0, −20, 0) with Blender +Y pointing indoors. The importer aligns the interior with the separately exported cabin shell. Materials carry a `cedar_surface` value. Codes 40–42 rotate around the hinged jamb. Give each solid obstacle its own object with the `cedar_obstacle` property. The exporter uses its horizontal bounds for collision. Keep doorways and the aisle open when moving cargo.

The glass pass fits the sash openings after opaque geometry has drawn. The cabin has intact panes. On the freight house, the side windows, arched fanlights, office windows and roof lantern carry weathered glass. From inside, the glass reflects the room. Outside, the reflection combines the moving sky and a shared mountain skyline. The porch ceiling and posts shelter the front window. The side windows of the cabin, the office facing the yard and the tall arched windows also pick up reflections of nearby trees. Dust gathers near the putty and the sill. Some industrial panes have hairline cracks or missing sections with chipped edges. When moving a frame in Blender, adjust the corresponding opening in `Warehouse.glazing` or `Boathouse.glazing`. Torn sheets of roofing remain open to the sky.

Open the Blender collections prefixed with `I 01` through `I 08` to edit the galley, pantry, living area, dispatch desks, maintenance benches and freight loading stations. The last collection includes the suspended bay signs, wiring, folded canvas, mooring gear and clock. The original groups marked `cedar_archive` stay hidden and excluded from the export. Keep the fitted bases and their collision properties in place when moving props.

The embedded `Bake freight house` exporter snaps geometry to millimetres and removes coplanar overlap before packing charts. Rectangular panels share a lightmap grid across both triangles. A single quad for each uninterrupted flat wall section keeps its lighting continuous.

The freight crates use bevelled planks, two timber grain directions and fitted strap hardware. On each upright oil drum, surface codes 23 and 24 identify the painted shell and rolled steel. Keep the drum's square obstacle footprint centred on its axis. The loader uses it to reconstruct smooth radial normals and wrap the material continuously across the curved sides.

To regenerate the shared interior mesh, collision footprints, lightmaps and probes after editing either building, run the following task. For shell changes, follow the [model export guide](art/README.md). It uses `BLENDER_PATH` if set, then checks the current user's Steam installation on Windows, then tries `blender` on the system path. The scene was authored with Blender 5.3.1. Playing the sample uses the bundled assets and requires no Blender installation.

    ./gradlew :samples:3d:cedar-inlet:art:bakeWarehouse

`bakeWarehouse` also regenerates `finish.png`. To rebuild just this seamless half-metre material sample after editing [FinishBaker](art/src/main/java/io/github/libfdx/samples/cedarinlet/art/FinishBaker.java), run

    ./gradlew :samples:3d:cedar-inlet:art:bakeSurfaceWear

Red and green encode surface slopes, blue stores patina and alpha records the remaining coating. The two buildings use the same texture with different responses for timber, enamel, metal and plaster.

`bakeWarehouse` also rebuilds the [glass atlas](art/src/main/java/io/github/libfdx/samples/cedarinlet/art/WindowGlassBaker.java). To regenerate the 16 pane patterns and rain marks separately from the lighting bake, run

    ./gradlew :samples:3d:cedar-inlet:art:bakeWindowGlass

The red, green and blue channels of `window-glass.png` store coverage of the remaining glass, bright facets and dark cut edges in linear space. Each pane gets a fixed pattern at mesh creation. Alpha carries dried rain marks across the full image. Keep the channels independent when generating mipmaps. The shader projects the back edge of a 4 mm sheet at close range and accounts for internal reflections and absorption along the refracted light path. The damage is visual and does not change collision or baked light transport.

The [window view baker](art/src/main/java/io/github/libfdx/samples/cedarinlet/world/WindowViewBaker.java) projects individual branches and needle cutouts onto two or three depth planes per wall. The glass shader samples these layers along the reflection ray, using the current wind, snow and lighting. The layers approximate parallax over a limited range. They do not capture moving objects. After moving the building fronts, changing the planted forest or altering the basin skyline, rebuild the views with

    ./gradlew :samples:3d:cedar-inlet:art:bakeWindowViews

`exportWarehouse` runs just the Blender export. `bakeWarehouse` also runs [WarehouseLightBaker](art/src/main/java/io/github/libfdx/samples/cedarinlet/art/WarehouseLightBaker.java). It traces three diffuse bounces for sky and fixture light. The final diffuse pass leaves direct lighting to the shader, which accounts for the door openings between the three side rooms. Reflections and diffuse probes retain the emitters. Give surfaces on opposite sides of a light barrier separate charts, including at the loft. Each 2048² lightmap stores the square root of linear irradiance divided by 4π in RGB and local visibility in alpha.

The afternoon and night charts occupy the upper and lower halves of `warehouse-light.png`. Morning has its own chart. During sunset the renderer blends irradiance, local reflections and probe lighting in linear space using the same daylight curve as the sky. The combined texture keeps both charts available through one sampler. Outdoor exposure increases under moonlight and fades back to the indoor setting across each doorway.

`warehouse-contact.png` stores contact shadows and lamp visibility. The upper square covers the freight slab in red and green and the cabin floor and rug in blue and alpha. In the strip below, red and green cover the counter. Blue and alpha cover the two small tables, pantry shelves and hearth.

Loose paper and the upper faces of low rubble share the freight slab’s lamp shadows. Green estimates the fraction of light reaching these receivers from the nearby ceiling and work lamps. Both pendants contribute in the main hall. The red channel tracks contact with the concrete independently. Rebuild with `bakeWarehouse` after moving furniture or changing the lights. Keep the lamp positions, power and receiver bounds in `WarehouseLightBaker` and `warehouse.wgsl` aligned with the models.

Surface codes 28–38, 58 and 59 identify small fittings. They use world-space materials, the diffuse probe volume and shared corner samples of ambient and lamp visibility. The baker writes those samples to `fitting-light.bin` in mesh order. Regenerate it together with `warehouse.glb` after any mesh edits. The loader stores both values in the UV pair for unprinted surfaces and in the red and green tint channels for printed pieces. Two-metre cells let small items switch to reduced geometry independently of the building shell.

For covers (58), labels, the clock dial and the woven rug (59), author a `Print` UV layer with the origin at the top left. The exporter keeps these coordinates in `TEXCOORD_1` so repacking lightmaps preserves the print. Split the vertices at print seams and keep coincident printed corners in the same material at the same UV. The renderer uses RGB from `print.png` for pigment and reads foil coverage from alpha on the bindings. The rightmost 512 pixels of the 1536 × 768 sheet hold the dial above a quarter of the rug. Map the dial at one texel per millimetre around pixel (1280, 256) to align the moving hands and the brass spindle. Mirror the four rug quarters across the centre. Keep the channels independent during mip generation. `bakeWarehouse` regenerates this atlas. To rebuild only the [printed artwork](art/src/main/java/io/github/libfdx/samples/cedarinlet/art/PrintBaker.java), run

    ./gradlew :samples:3d:cedar-inlet:art:bakePrintedFittings

Surface code 39 wraps worn steel around the pump room receivers. Keep each shell, its bands and the circular base concentric in Blender with equal horizontal scale. The loader uses the centre of the base footprint for the radial normals and texture coordinates. Keep the projecting gauges and valves in separate obstacle objects so they cannot shift that centre.

For the sun, the baker records the endpoints of one- and two-bounce paths at 15,360 probes in the freight house and 2,048 in the cabin. The renderer checks the endpoint normals and visibility against the current sun and shadow map. It caches the result in a 480 × 48 texture. Walking reuses that texture. Cloud attenuation and current solar intensity scale the sampled response. Performance evaluates 24 paths per probe, Balanced and Full evaluate 48. The paths assume static geometry and a closed cabin door. The moving door affects direct visibility and the shadow tests on existing paths. Moving the flashlight adds direct light only.

The reusable [DiffuseProbeGrid](../../../libfdx/framework/g3d/src/main/java/io/github/libfdx/graphics/g3d/DiffuseProbeGrid.java) in libFDX g3d provides the grid layout, path encoding and WGSL decoding and sampling functions. Cedar Inlet also uses the grid for the sky lighting on small curved parts and fabric. The baker captures five 512² octahedral views per sky for reflections inside the hall, west wing and cabin.

Full and Balanced use a reduced planar reflection on isolated damp patches inside the freight house, at one fifth and one sixth of each scene dimension respectively. Dry concrete stays rough. Performance uses only the room captures. Full and Balanced add screen-space ambient occlusion near buildings when the scene supports floating-point HDR. Full also resolves contacts around rocks and driftwood on the northern shore. It tests opposite pairs of depth samples and blends the visibility, keeping the opacity of the advancing wash separate from solid surfaces.

The renderer adds live shadows and filtered highlights. It integrates sunlit dust along each visible ray inside the rail hall. Exposure adjusts as the camera crosses the doors. The flashlight illuminates nearby surfaces. Freight house geometry casts shadows in its beam when shadows are enabled. The renderer reuses the depth map until the flashlight moves or changes direction. Performance mode uses a 512² map and the other presets use 1024².

After moving the walls or ceiling lights, check the ground and exposure bounds in [Warehouse](core/src/main/java/io/github/libfdx/samples/cedarinlet/world/Warehouse.java), the lamp and probe positions in the baker, projection boxes and lights in [warehouse.wgsl](assets/shaders/warehouse.wgsl), and the dust volume in [shore.wgsl](assets/shaders/shore.wgsl).

## Sample layout

`CedarInletApplication` connects the scene systems. The core packages group canoe physics and animation in `boating`, terrain and vegetation in `world`, animals in `wildlife`, atmosphere in `sky`, render passes in `render`, and graphics settings and the scene debug panel in `ui`. All platforms load the exported files in [assets](assets/), including shaders in `assets/shaders/`. The [art module](art/README.md) holds the editable Blender models, original scans and offline tools. Run `./gradlew :samples:3d:cedar-inlet:art:bakeModels` to rebuild the model assets after editing the sources.

## Compare frame times

Choose **Benchmark** in the main menu on desktop or web. **Inlet 3** takes five minutes plus a three-second warm-up. One continuous flight covers daylight, outdoor snow, sunset and night. The benchmark keeps your graphics quality and enabled features. Leave the sky, sun and clouds enabled to see the full cycle.

To start the tour automatically after loading, open the [WebGL benchmark](https://libfdx.github.io/samples/3d/cedar-inlet/?benchmark=1) or [WebGPU benchmark](https://libfdx.github.io/samples/3d/cedar-inlet/?graphics=webgpu&benchmark=1). The browser accepts `?benchmark`, `?benchmark=1` and `?benchmark=true`. Omit the parameter or use `?benchmark=0` to start at the menu. **Esc** stops the tour and returns to the menu. Reloading a benchmark link starts a fresh run.

To serve these links locally, run one of the following tasks and open the URL it prints.

```shell
./gradlew :samples:3d:cedar-inlet:platform:web:libfdx_web_js_webgl_benchmark_run
./gradlew :samples:3d:cedar-inlet:platform:web:libfdx_web_js_webgpu_benchmark_run
```

| Tour time | What to look for |
| --- | --- |
| 0:00–1:14 | Boat, trout, dock, cabin and warehouse. The camera turns towards the light shafts through the windows at 0:57. |
| 1:14–1:56 | Beach approach, breaking waves, water washing over sand and wildlife. |
| 1:56–2:39 | Snow builds over the river. The camera tracks the channel from above, follows its bends close to the water, then climbs through the clouds as the snow recedes. |
| 2:39–2:52 | Sunset above the clouds as the camera descends towards the island. |
| 2:52–3:28 | Return past the dock and into the cabin for close views of the dining table, kettle, sink and dishes. |
| 3:28–3:56 | Cross the woods and enter the warehouse. Turn into dispatch for a close pass along the desk. |
| 3:56–4:25 | The flashlight comes on before the dark-room doorway. Watch the beam sweep over the switchboards on the way past the baffle. It switches off after the return through the doorway. |
| 4:25–4:36 | Pass the pump room tanks and continue through the partition. |
| 4:36–4:46 | Look across the three windows in the service bay, then close in on the twin gauges on the workbench. |
| 4:46–4:50 | Leave through the service gate and rear loading doors. |
| 4:50–5:00 | Finish over the lake with the moon, stars and their reflection in the water. |

Every start, including **Run again**, resets the route clock, sunlight and cloud captures. The bright afternoon start is independent of the time and season selected for play. Cloud drift, waves, snow and dusk follow the tour clock. **Stop**, **Esc** or **Menu** restores the previous view, time and season.

### Inspect a moment

The timeline shows the current location and elapsed time in minutes, seconds and milliseconds. Drag or tap the slider at any point to pause there. From the results screen, choose **Review** to revisit the finished run. The timer starts at zero after warm-up and holds the exact time when paused.

| Control | Action |
| --- | --- |
| **Space** or **Pause** / **Play** | Hold the current view or resume from it. Play at the end returns to the beginning. |
| **H** | Hide or restore the overlay. Timing continues and keyboard controls stay active. |
| **P** | Check the pixels under the pointer and across the frame. Switches the benchmark to paused **Review**. Also available in play. |
| **Left** / **Right** or the **−0.1s** / **+0.1s** buttons | Step back or forward 100 ms. |
| **Shift + Left** / **Shift + Right** | Step back or forward 10 ms. |
| **Ctrl + Left** / **Ctrl + Right** | Step back or forward 1 ms to match an exact timestamp. |
| Mouse wheel | Scroll up to move forward or down to rewind, about one second per notch. |
| **Page Up** / **Page Down** | Jump forward or back five seconds. |
| **Home** / **End** | Jump to the first or last view. |

Pausing or seeking switches the run from **Timing** to **Review**. The live FPS counter continues, and the benchmark stops collecting results. **Restart** starts a fresh timed run with warm-up. **Stop** or **Esc** returns to the menu.

For a graphics issue, note the location, timestamp, renderer and quality settings. The camera, time of day, snow, flashlight, clouds and waves follow the tour clock. On a first long jump, **Seeking** means the shore animal poses are being calculated over several frames. Revisiting an earlier time uses their recorded poses. For effects that depend on previous frames, such as spray, wet sand or the motion of fish and birds, rewind a few seconds and play through the issue.

### Investigate dark water or trees

In browser WebGPU, look for **Cedar visual check** in the console during play or benchmark **Review**. About every two seconds the GPU samples 40,960 positions in both the raw scene and the image after post-processing, before the UI. It returns 20 KiB of counts asynchronously. **Timing** excludes this pass. A failed readback disables automatic checking and logs an error.

Non-finite RGB triggers an error on the first observation. In daylight outdoors, two consecutive checks with over 0.5% nearly black samples or uncovered scene clear color trigger a suspected rendering error. In dark conditions the black threshold rises to 95% of the frame. The console reports the stage, camera and approximate location in scene pixels from the upper left. The same finding stays quiet until it clears or the view resets. Small, brief or partly lit artifacts can escape sampling. A black region alone cannot identify a broken texture.

For a repeatable cross-platform check, seek to **First snow** at **1:58** for the dense trees and **Wave wash** at **1:47** for the shoreline. Hold each view for at least five seconds. Compare the same quality settings and scene dimensions on both GPUs. Check the image as well as the console.

Point at the artifact, press **P**, then choose **Copy pixel report**. In play, the check uses the next rendered frame. During the benchmark, use the timeline to hold the affected view. The report includes the camera, active settings, shader passes and the benchmark timestamp. On the web it also includes the browser and the hosted revision when available. It goes to the local log. Copying puts text on the clipboard.

The **P** check renders full offscreen comparisons only on request. It reuses the current scene resolution, simulation, shadows, reflection and cached scenery. It can pause rendering briefly and needs a provider with offscreen readback. It logs an error for non-finite RGB or a substantial depth-only discrepancy with a stable repeat.

- Check **Repeat unchanged** first. A nonzero count means the redraw itself changed dark pixels. Repeat the check before attributing differences to a particular pass.
- **Skip water depth** and **Skip needle depth** count dark pixels that brighten substantially when just that depth optimization is bypassed. **Off** means it was inactive. Material parallax already skips needle depth. A large count with a stable repeat is evidence to investigate depth or cutout coverage.
- **Mesh** and **Cards** show how many black or clear-colored pixels brighten when the check omits live needles or directional tree cards. The panel shows frame totals. The copied report also covers water, gives **Local** counts near the pointer and marks the most affected 8 × 8 tile as **Peak** in scene pixels from the upper left.
- **Bank** counts dark pixels with the same RGB in the raw scene and the reprojected background alone, plus pixels with invalid RGB in both. The background can include distant trees, buildings and terrain. A large match can help locate an artifact that stays visible when live trees are omitted. Natural shadows can also match. **Off** means the frame drew the scenery directly.
- **Invalid** counts stored nonfinite RGB values. The report checks the raw scene, the relief/contact result when active, and the post-processed image before the UI. **Black** and **clear-like** are color thresholds. Legitimate shadows can meet them. Zero counts cannot rule out a visible artifact.

### Measure an uninterrupted run

After the tour finishes, choose **Copy all** above the results. Paste the tab-separated text into a message or spreadsheet. It includes the run settings, the overall result and every location in route order, including rows outside the scroll area and columns hidden on narrow screens. On the web, allow clipboard access for the site.

For a repeatable desktop Vulkan measurement, run the task below. It opens an uncapped borderless window covering the primary monitor at its current mode. The scene uses every framebuffer pixel at Full quality. The task uses factory settings without reading or saving your preferences, writes the measured resolution and results to the log and exits automatically.

```shell
./gradlew :samples:3d:cedar-inlet:platform:desktop:libfdx_desktop_jvm_benchmark_run
```

To collect results without covering the desktop, run the same tour in a hidden window. It still renders to a full-size Vulkan swap chain. Presentation costs can differ, so compare visible runs with visible runs and hidden runs with hidden runs.

```shell
./gradlew :samples:3d:cedar-inlet:platform:desktop:libfdx_desktop_jvm_benchmark_hidden_run
```

Compare runs with the same route version, renderer, scene resolution, lighting and settings. Keep the window in focus and use several runs to distinguish a change from background activity. The log includes the active configuration, frame count, minimum, average and maximum FPS, 99th-percentile frame time and worst interval for each section and the full run. Average FPS is the frame count divided by measured seconds. The extrema use individual frame intervals, so a single stall or short interval can skew them. P99 uses 0.25 ms buckets up to 1,000 ms. Lower P99 means fewer long frames.

Timing measures real time between application frames, including rendering and presentation waits. It excludes loading, warm-up and application suspension. A long frame counts in full. Camera travel, canoe motion, spray and wildlife follow the same scene clock, which advances by up to 100 ms per frame to avoid skipping locations. This can extend the tour on slow devices. The route is defined in [BenchmarkTour](core/src/main/java/io/github/libfdx/samples/cedarinlet/BenchmarkTour.java). Change its version when changing the path or section timings.

## Run from the libFDX checkout

Under **Graphics → Surface relief**, select **Inspect dock wood** for a walking-height view along the boards or **Inspect pebble bank** for the adjoining shore. Both enter fly mode and preserve the selected mode. Press **V** to compare from the same angle. A fresh install starts with Screen-space displacement and returning players keep their saved choice.

**Silhouette POM (pebble bank)** is a local trial on the gravel next to the dock. **Inspect pebble bank** places the camera low enough to see the stones in profile. Move sideways to see the gaps open and close. The renderer traces the scanned pebble heights within the shoreline triangles and writes the visible stone's depth for each pixel. Grass, rocks and water can show through the gaps. The trial fades with distance and uses Screen-space displacement elsewhere. The trial prepares its shader on demand. It submits only shore triangles that meet the elliptical patch and skips rays that pass entirely outside it.

Surface relief uses shared height maps for island and basin ground, tree bark, dock boards and the cabin's exterior timber. Full computes screen-space displacement for the main view and, outdoors, the lake reflection. Balanced and Performance only compute it for the main view outside the freight house. The windowless room skips this pass on every preset. Material parallax traces the height map while shading each material. On the pebble bank, both use the height of each stone to resolve overlapping scans, shade its faces and cast short shadows into gaps as the sun changes direction.

On the dock and gangway, individual boards have bevelled edges and paired recessed fasteners. The grain relief tapers at each cut edge and fades with projected size. The porch, steps, walls and shakes use the same grain lighting. Exposed piling and log ends use a scan of sawn end grain. **Current (original)** restores the original material shading.

After editing the dock in Blender, run `./gradlew :samples:3d:cedar-inlet:art:bakeSurfaceHeights`. The task exports the models, rebuilds the relief atlas from the pinned scans and traces skylight around the posts, cleats and mooring line. The water shader uses the pile taper and timber coordinates from the dock design to shade refracted and internally reflected views.

The [canoe](art/models/canoe/canoe.blend) and [paddle](art/models/paddle/paddle.blend) use the same export task. Keep the shell and paddle closed, including the seams between laminations. The canoe stores joint shading in the corner colours. On surface 11 the V coordinate selects brass below zero, wood from 0 to 8, woven cane from 8 to 12 and planking above it. Each wood scan repeats every four strips. Keep the keel, shell width and blade profile in [shore.wgsl](assets/shaders/shore.wgsl) aligned with the models for water contact and refraction. The boating tests check closure, the paddle's resting points and clearance during a stroke.

```shell
./gradlew :samples:3d:cedar-inlet:platform:desktop:libfdx_desktop_jvm_gl_run
./gradlew :samples:3d:cedar-inlet:platform:desktop:libfdx_desktop_jvm_vulkan_run
./gradlew :samples:3d:cedar-inlet:platform:desktop:libfdx_desktop_jvm_wgpu_run
./gradlew :samples:3d:cedar-inlet:platform:web:libfdx_web_js_webgl_run
./gradlew :samples:3d:cedar-inlet:platform:web:libfdx_web_js_webgpu_run
```

The three desktop tasks select OpenGL, Vulkan and native WebGPU respectively. The window title identifies the active selection. They use separate runtime dependencies. The WebGPU task uses the desktop FFM provider. They request uncapped rendering with VSync off. The driver or compositor may still limit presentation. On desktop the adaptive settings use an 8.33 ms frame budget. The browser allows for the display refresh interval.

Choose **Settings** in the menu or press **G** to see the output and 3D scene dimensions in pixels. **Native** renders one scene pixel per framebuffer pixel, including on high-DPI displays. **75%** and **50%** scale each scene dimension while keeping the interface at the output resolution.

**Full** keeps foliage at full detail and renders the wider lake reflection at 75% per dimension. Underwater fish render at half resolution. **Balanced** adjusts foliage detail under load. Balanced and **Performance** both scale down reflections when frames run long and restore them more slowly when time is available. The main view keeps its selected resolution. Performance uses a 1024² moving shadow map, simpler deep water refraction and cheaper light shafts. Performance skips bloom and edge smoothing.

All three presets use a separate 2048² sun shadow map covering both buildings. Window bars, trees and walls stay in the same projection as the camera moves. Changing the light direction, swinging the door or toggling scene layers updates the map. Performance uses four shadow filter taps and the other presets use sixteen.

The lake reprojects reflections from their capture position while the waves animate every frame. Full and Balanced normally refresh the reflection at 30 Hz. They can reuse it for up to 52 ms when another capture is due. Performance can reuse it for up to 66 ms. A turn outside the captured view, zoom or movement beyond the travel allowance triggers a fresh reflection. Close to the water the travel allowance stays at 22 cm. With HDR scene targets, Balanced and Performance cache distant scenery at 80% and 55% of the scene dimensions respectively. The unboarded orbit view caches the entire shore at scene resolution.

The desktop and mouse-first browser defaults are **Native** and **Full**. Touch-first browsers start with **Native** and **Performance**. Changes apply immediately and are saved locally. A saved quality setting takes priority. On touch-first browsers the canvas follows the visible viewport through rotation and zoom. Its framebuffer uses at most 1.5 pixels per CSS pixel in each direction, even at Native. Loading uses smaller versions of selected large material maps and limits concurrent image requests and shader preparation.

In the web build, tap **Logs** during loading or in the menu, then **Copy report**. If clipboard access fails, the page selects the text for manual copying. A fatal error opens the report directly, even if the graphics context is gone. It includes the browser, renderer, viewport and recent loading activity. If the app stalls, reload in the same tab and open **Logs** to see the previous load when session storage is available. The saved text is limited to 16,384 characters. A browser or process crash can prevent the last error from being recorded. Reports stay on the device unless you share them.

Open **Settings → Scene debug** to switch individual parts of the running scene on or off for this session. Restarting, reloading the page or switching web renderers restores all layers, including any hidden by older versions. **Enable all** restores them immediately. Resolution, quality and material relief stay saved.

The panel shows average FPS and milliseconds per frame over the last second. Changing a switch starts a fresh measurement. Land animals, birds and insects, and fish have separate switches. Hiding a scene object also removes it from reflections and shadow maps. Turning off the lake skips its mirror, lakebed, wake and underwater passes. Enabled fish remain visible in 3D so you can inspect the school directly. With only **Lake reflections** off, the water still reflects the sky. **Sky** controls the visible sky and cloud pass. Materials keep their baked ambient lighting where supported. Navigation and collision stay active so you can repeat the same paddling route.

**Inspect mesh detail** with **I** during play or **Settings → Scene debug → Wireframe**. Press **F**, rise with **E** and look down as you back away from the dock. Turn off **Trees** to see the terrain behind the distant crown meshes. **H** hides the legend. Wireframe is session-only and **Enable all** returns to shaded rendering.

- **LOD 0** counts the highest-detail meshes, shown in pale blue and green. **LOD 1+** counts lower-detail triangle ranges and alternative models in orange, shading toward red at coarser levels.
- **Lake** counts submitted water triangles. Cyan marks closely spaced vertices and deeper blue marks wider spacing. Each patch covers an 8 × 8 grid of quads. The renderer omits dry patches, so pointing straight down over a mountain can reduce the count to zero.
- **Terrain** compares submitted shoreline and mountain triangles with the original count for the same visible cells. The percentage measures the reduction in triangles. The terrain counts are already included in the LOD columns.

Counts include instances before depth testing and update four times a second. Wireframe shows the geometry of foliage cards before alpha clipping and skips sky, glass, particles, reflection and material effects. Cached scenery is drawn live for inspection. Use shaded mode for performance measurements. Indexed meshes use on-demand line buffers released when inspection ends. Direct triangles draw their edges in the face shader.

**Missing scenery**. During loading, renderers with offscreen readback check two overhead views of the cabin. The console reports the number of vertices submitted and pixels covered in each view. If indexed draws submit geometry but leave a view empty, Cedar Inlet retries with direct triangles and checks the result before continuing. This preserves the geometry and LODs at the cost of additional vertex memory. The check runs only during loading.

If scenery disappears during play, try **Settings → Scene debug → Enable all** first. To test direct drawing once, select **Direct next launch** and reload the page or restart the sample. Press **I** during play to confirm **Direct scenery** and see the terrain counts. The following launch returns to automatic selection. **Enable all** cancels a pending request. This diagnostic requires writable preferences.

On the web, **Use WebGPU** and **Use WebGL** appear beside **Benchmark** in the start and pause menus. The desktop toolbar also offers the switch. Switching reloads the page with the selected renderer and preserves other URL options, including `benchmark`. A direct link can select WebGPU with `?graphics=webgpu`. Browsers without a working WebGPU device fall back to WebGL. Both renderers respect the same saved graphics settings and reuse validated shader artifacts across visits when browser storage is available.

If WebGPU rejects a shader pipeline, choose **Copy shader report** before reloading. The short report includes the failure reason, pass, vertex and fragment entry points, WGSL fingerprint, UTC time, browser and hosted revision when available. For the combined shoreline shader, it also gives each entry point’s original file and line. A required pipeline failure offers **Restart in WebGL** and a separate **Full driver output** disclosure that can contain generated shader source. Restarting reloads the scene and preserves the other URL options.

On browser WebGPU, **Material parallax** prepares instanced props (pass 37) first and then the landscape and static scenery (pass 38). The scene continues rendering while they compile. If Metal reports `XPC_ERROR_CONNECTION_INTERRUPTED`, the compiler service disconnected before it returned a pipeline. The report omits the translated Metal shaders. Use its UTC time to look for a matching compiler crash report in macOS Console.

If material parallax, silhouette relief or wireframe fails to compile, the scene keeps running. The in-game notice identifies the affected shader pair. The failed mode stays unavailable until reload. If the selected relief mode failed, the sample saves screen-space displacement instead.

Near the pier, rocks or driftwood, the paddler checks the grip, shaft and blade against the surrounding surfaces, lifts the blade and draws it forward as space closes. The stroke resumes as the canoe clears the obstruction.

The 18 km mountain basin uses metre-scale measured elevation and aerial imagery from the Swiftcurrent Lake basin in Montana. Beyond the measured square, the sample reshapes that terrain into distant foothills. These slopes close the visible lake from high viewpoints. Boating and ground queries stay within the original survey.

The point across the lake has sheltered stands of young firs and mature conifers up to 23 m tall. On the outer slopes, the registered aerial image guides the conifer stands around scree and bare rock. Slope, elevation and shelter affect their density and height. The desktop task `bakeBasinCover` rebuilds the forest coverage from the bundled orthoimage. It fits the low boughs to the surveyed slopes, turns crowns away from the uphill bank and separates overlapping trunks. The roots in the canopy map and the collision survey follow the same placements. Nearby stands use instanced branch geometry. While paddling, the cabin, dock, nearby ground, rocks and branches render from the current camera position in both the main view and its reflection. Distant scenery can reuse a previous view. As the crowns shrink on screen, a transition anchored to each tree blends to relightable views baked from the same mesh. Sudden zoom or resolution changes spread that blend over several frames. The crown shader blends captured directions for the camera, reflection and sun. For crowns only a few pixels wide, it samples one horizontal direction between transitions.

An offline comparison against a 7 m elevation grid identifies dry ridges that need more triangles. Shared edges join them to the surrounding terrain. A separate slope and curvature map lights gullies and cliff faces at a distance. Smoke rises from the chimney through a volume that can be viewed from either bank. The lake reflects the scene from a mirrored camera and reveals the bed through shallow water.

The banks blend scanned cobbles, gravel, forest litter and cliff faces at metre scale. Each scan carries its own normal, roughness and occlusion. Exposed wood fibres scatter light on the dry dock, porch and roof shakes. Moisture darkens the pilings and stones at the waterline. Varnish gives the canoe and paddle a separate highlight. Wind drives crossing wave trains throughout the lake, even with the canoe moored. The headland reduces wave height at the landing. On open water, longer crests lift the surface and steeper faces occasionally break in gusts. At low viewing angles the shader samples along each pixel’s footprint to preserve narrow ripples. Once the ripples are too small to resolve, their slopes spread the reflected light across the skyline. A ray directed into another crest picks up the local water colour and a weaker reflection from above.

At **Sand beach**, wave fronts follow the curved shoreline. They slow down and steepen in shallow water, break into foam and spread up the sand before draining back. The surface shader and the canoe and spray simulation use the same wave phases. The crests and rocks share a fixed pool of airborne droplets with the paddler. Successive wave groups vary in timing and strength using the same smooth, deterministic sequence in Java and WGSL.

At the edge of the beach the foam breaks up and the thin sheet of water reveals the sand underneath. Each wave or canoe wake refreshes the wetness only where it covers the sand. The sheen drains first, then a fully soaked patch lightens over 6.5 seconds unless another wave reaches it. Rocks use receding water heights so their upper faces stay dry.

A world-aligned field follows the camera in 25 cm steps. Full and Balanced sample a 40 m square up to 30 times per second. Performance uses 28 m and up to 20 updates per second. When the lake leaves the view, the last wet patches continue drying without updating the field. At its outer edge, sand blends back to dry grains and rock retains its tide mark.

Along the rocky banks of the landing and the northern headland, incoming crests turn toward the nearest shoreline. Short ripples interrupt the lip, foam drifts back into the trough, and rising water throws spray from the rocks. Waves lose height by the pier. The sample computes distance and direction to the bank once at load time and stores them in unused rows of the lake height texture. The canoe, paddle and spray use the same distances on the CPU.

The landing, wooded point and lakebed form one continuous ground surface. The basin mesh leaves out the cells under the two detailed shores. [InletBed](core/src/main/java/io/github/libfdx/samples/cedarinlet/world/InletBed.java) joins their borders to the surrounding survey. The renderer keeps the ground in smaller batches for visibility checks and level of detail.

The lake uses one instanced draw of patches aligned to the world. A hierarchy of ground heights excludes patches above the highest possible wave before submission. The renderer clips mixed patches against the shoreline as the water rises and recedes. It skips the lake reflection when no water patches are in view.

At the waterline, the terrain mesh, ground queries and water shader use the same triangle diagonal to follow the bank. Nearby water refracts through detailed lakebed maps. As the camera pulls away, the renderer blends into the fixed elevation survey before those maps end. Beyond the last displaced wave patch, it removes submerged ground from the main view and the scenery cache before depth rounding can expose the bed. In flight, the camera adjusts its near plane using the distance to nearby terrain.

The free camera follows the local wave and canoe wake when crossing the waterline. Below the surface the renderer draws the fish directly, uses the lakebed survey for reflections and refracts the sky through the waves. The same projected sunlight texture lights the shallows above and below water. Light fades with depth and viewing distance. Once the camera is fully submerged it skips the air-side mirror and distant foliage and limits the view to 96 metres. Wireframe keeps the full viewing distance and disables the dive effect.

The moving hull displaces water in a local depth-aware simulation. Its wake curves with the canoe, travels outward after the canoe stops and reflects from the banks. Damped samples at the bow, stern, port and starboard lift and tilt the canoe and bow camera as crests pass. The bow throws spray as it cuts through the surface. The outboard paddle enters, pulls and lifts clear, leaving a spreading ripple and a patch of bubbles at each stroke. Spray inherits the motion of the bow or blade. Droplets that land add foam to the wake, which dissipates in lake coordinates. Rising waves leave foam and spray along the banks and rocks. A seated, skinned paddler grips the T-handle and shaft through the stroke. The local sun shadow follows the same pose as the visible paddler and its reflection. The shoreline uses libFDX’s shared GGX and split-sum PBR lighting with a diffuse irradiance map and a roughness-filtered HDR reflection map for each sky. Devices without filtered HDR probe support sample the sky panorama. A fixed sun shadow covers the entire mountain basin. Two finer shadows follow the canoe and blend into that map. Moving casters update separately from the terrain and trees. The lake-bed surveys follow the viewpoint. The water samples the reflected scene and traces the transmitted ray against two depth maps of the submerged terrain. The renderer selects the highest supported post-processing preset and applies photographic tone mapping before presentation. The HIGH preset uses floating-point scene color for highlights and bloom. [Terrain and material credits](assets/TERRAIN-CREDITS.txt)

Rocks and shoreline vegetation blend between detail levels as their projected size changes. Six scanned boulder shapes retain the original surface coordinates across detail levels. Each fallen log and cobble cluster switches between two meshes when its largest vertex displacement projects to about one pixel. The main view and the water reflection choose their levels independently. Close rocks use a 4K colour map.

Afternoon sun lights the landing through an opening in a low, moving cloud bank. Morning light passes through taller cumulus. Both cloud volumes cast shadows over the lake and terrain. The `bakeCloudVolume` task bakes density, turbulent detail, solar transmittance and empty-space distances. The direct and reflected cameras each trace the moving 3D density in eight adjoining depth intervals on a common grid. The renderer accumulates light and transmission at cloud resolution. Sky and distant surfaces read the complete path. Where a mountain intersects the bank, the renderer samples the two surrounding depths and includes only the part in front of the surface. The grid scales with scene resolution and quality. Lake reflections use half the main grid’s width and height. A separate lower-resolution environment supplies indirect light.

During a flight through the bank, the renderer filters nearby droplets across neighbouring altitudes and gives more weight to diffuse light inside dense cloud. The sky and the lake share a higher layer of thin, wind-sheared ice clouds. These wisps use the turbulence in the same atlas. They thin around the sun and disappear at zero cloud cover. Only the lower cloud bank casts shadows.

Mist density follows the basin elevations and upwind shelter. Near the landing, wind lifts strands of evaporation fog off the surface. Thinner banks collect along sheltered shores. The low and suspended layers sample cloud and terrain shadows at different heights. Camera motion refreshes directional scattering independently of the slower-moving world-space mist. Around the cabin, shafts form where morning or afternoon sunlight passes through gaps between trees. The scattering atlas gives directions near the sun finer resolution on every quality preset. The renderer samples the actual shadow maps into a volume aligned with the sun and integrates the illuminated air along each camera ray. Distant haze and water mist use separate density fields. The overhead survey records sunlight reflected by terrain, wood and foliage. A height-sliced volume caches this diffuse light and local sky visibility, with separate responses for upward- and downward-facing surfaces. **Lake mist**, **Light shafts** and **Indirect bounce light** have separate controls in Scene debug.

Grass grows on suitable soil across the starting island, the wooded point and the mountain basin. It thins at the waterline, on steep slopes and near the alpine treeline. The meadow stands use curved, folded blade meshes rooted on the visible terrain. As their size on screen decreases, simpler meshes retain groups of raised sprays at the same roots. Nearby sedges and ferns grow among them. The short grass on the island and wooded point is planted during loading so the first view already includes its contact shade. Other ground cover streams outward from the camera in small batches. Grass and rock visibility first rejects groups of terrain blocks, then selects individual blocks and their mesh detail for each camera. The grass catalogue stores the supporting terrain planes so turning back reveals the same rooted blades. Terrain, buildings, the canoe and wildlife also use fewer triangles as their projected detail shrinks. The mountain tiles retain their shared borders and support the planted stands at both detail levels.

The [tufted grass](art/models/bunchgrass/bunchgrass.blend) has separate blades and flowering stems. Keep their roots on the same plane. The flower mesh stores a horizontal width axis in its normals and a signed distance in centimetres from the stem centre at U = 1. The main view uses that width to blend fine stalks over the background. Both meshes bend under snow. After editing this model, run `./gradlew :samples:3d:cedar-inlet:art:exportModels`.

Two resident brown bears forage on the banks. Grey wolves travel in packs, avoid bears and react to an approaching canoe. Thirst, fatigue, terrain and neighbours influence their movement. When a path is blocked, the animal checks nearby routes, turns and eases into its next stride.

Barn swallows, belted kingfishers and black-capped chickadees bank and glide over the inlet. They flare to land on exposed fir branches, the cabin ridge, dock posts and dry shoreline rocks. Each bird folds its wings while resting and can depart early when a canoe approaches a low perch. Three mesh detail levels preserve its wing and tail shape as it recedes. Birds cast local sun shadows and appear in the lake reflection.

Trout swim in loose schools, ease into turns around shoals and accelerate away from a passing canoe. Their tail beats follow their swimming speed. As the canoe travels, distant schools fade out before a new school appears. Each trout refracts through the swell across its body, so its fins stay attached as ripples pass overhead. Butterflies visit low vegetation and mosquitoes swarm at wet margins. Each group moves in world space.

The inlet has slender, broad, open-crowned and wind-pruned conifers. Their branching patterns, crown heights and needle colours vary. Performance blends to the baked crown views sooner. For steep aerial views above the lake, it fades the reflected scene into a sky reflection between 15 and 38 metres above the water. At walking height or looking towards the horizon it retains the planar reflection. Travelling gusts bend grass from its roots and flex trunks, boughs and shoots by different amounts. Birds resting on swaying branches follow their perch. The wind motion fades with distance.

The [broadleaf shoots](art/models/shrub/shrub.blend) and [paired ferns](art/models/fern/fern.blend) share one planting plane on sloping banks. Keep the shoot attachments and frond tips aligned in the two coarser meshes in the fern scene. Leaf U runs from 2 at the stem to 3 at the tip for both wind and vein detail. The ground survey uses the upper and lower surfaces of fallen timber and rocks to let diffuse light reach beneath exposed ends.

The foliage baker assembles conifer boughs from scanned shoots and packs them with sedge sprays and fern fronds. It records colour, normals, coverage and depth from a ring of directions at each elevation, with extra views near the horizon. A shared view from above or below keeps the crown aligned with the landscape when the camera crosses the trunk axis. On distant slopes each tree uses three triangles. As a crown becomes smaller than a few pixels, its shade blends into the terrain. After editing conifer geometry, rebuild the forest and its ground cover together. For changes confined to the foliage atlas, run only the second task.

    ./gradlew :samples:3d:cedar-inlet:art:bakeForest
    ./gradlew :samples:3d:cedar-inlet:art:bakeFirImpostors

The mountain faces use the same rock beds from the lake to walking distance. Fractures wrap over ledges and steep walls. On the western ridge, a finer survey mesh carries a broken crest, a saddle and three descending buttresses cut by runoff channels. The same surface drives shadows, reflections, planting and ground queries. Elevation, local slope, shelter and forest cover govern how much snow collects on each shelf.

[NorthShore](core/src/main/java/io/github/libfdx/samples/cedarinlet/world/NorthShore.java) shapes the sand bars, headlands and snow channel. Walking, planting and the lakebed surveys use the same soil triangles. The vertex colors carry coastal soil and local relief. In summer the snowline follows elevation, slope and exposure. In winter snow settles on boulders and firs and leaves steep rock faces exposed. Wind-shaped drifts on both banks thin near sheltered roots. The terrain and water passes share one repeating texture for grain slopes, pigment and focused light on the submerged shelf. Full adds screen-space contact shading near the north shore on floating-point HDR targets. The other presets skip that pass there.

Edit the fallen cedar in the [Windfall scene](art/models/driftwood/driftwood.blend). The embedded exporter writes one prototype for the shoreline, collision survey and lower mesh detail levels. Rebuild the material after editing [ShoreDepositBaker](art/src/main/java/io/github/libfdx/samples/cedarinlet/art/ShoreDepositBaker.java). Run the canopy bake after editing the stands. The game places meadow grass on the islands at load time.

    ./gradlew :samples:3d:cedar-inlet:art:exportDriftwood
    ./gradlew :samples:3d:cedar-inlet:art:bakeShoreDeposits

Scanned boulders and smaller downhill fragments occupy permanent sites on the basin slopes. All three mesh resolutions end at the same contact plane. The shore stone bake trims the buried scan geometry before the meshes ship. The basin bake fits each rock to the uppermost terrain across its footprint and tries a smaller fragment on narrow ledges. Shoreline props and loose pebbles use the same terrain survey at placement time. The fixed boulders beside the landing retain their authored size and position along the bank. Their bases are fitted against the actual scan triangles. Terrain detail levels preserve the faces supporting rocks and vegetation. The meadow stands keep the same rooted blade groups across five mesh resolutions. Rebuild the rock material after changing the cliff artwork. After changing ridge geometry, planting on the outer slopes or source imagery, run the meadow bake. It rebuilds the canopy first and plants grass around the rocks and tree trunks.

    ./gradlew :samples:3d:cedar-inlet:art:bakeHeadwall
    ./gradlew :samples:3d:cedar-inlet:art:bakeShoreStones
    ./gradlew :samples:3d:cedar-inlet:art:bakeBasinCover
    ./gradlew :samples:3d:cedar-inlet:art:bakeMeadowGrass

The web builds include pretranslated shoreline shader stages and their binding layout. After changing a shoreline shader or its generated constants, rebuild the stage pack. A source mismatch falls back to runtime compilation. On WebGL devices with parallel driver compilation, the scene opens while material parallax finishes linking. A saved parallax preference uses screen-space displacement during that interval. The game shows the preparation status and applies parallax automatically when ready.

    ./gradlew :samples:3d:cedar-inlet:art:bakeShoreShaders

The wind texture stores ripple slopes in red and green, their second moment in blue and a tileable foam pattern in alpha. To rebuild it, run the following task.

    ./gradlew :samples:3d:cedar-inlet:art:bakeWindRipples

To rebake the cloud density and light transport after changing the cloud shapes or either sun direction, run the following task.

    ./gradlew :samples:3d:cedar-inlet:art:bakeCloudVolume
