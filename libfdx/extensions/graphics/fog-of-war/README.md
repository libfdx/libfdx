# Fog of war

Add the extension for the overlay you draw. Existing Java imports stay the
same. Neither renderer requires the other.

| Artifact | Renderer | Coordinates |
| --- | --- | --- |
| [`fog_of_war_g2d`](g2d/build.gradle.kts) | [`FogOfWarRenderer2D`](g2d/src/main/java/io/github/libfdx/graphics/g2d/effect/FogOfWarRenderer2D.java) | A clip-space rectangle with circular reveals |
| [`fog_of_war_g3d`](g3d/build.gradle.kts) | [`FogOfWarRenderer3D`](g3d/src/main/java/io/github/libfdx/graphics/g3d/effect/FogOfWarRenderer3D.java) | A horizontal XZ plane at a world-space height, with spherical reveals projected through a camera |

Create the renderer once from the application's graphics context. Draw the
overlay after the scene. For example, to reveal the area around a 2D player
whose position is already in clip space, use the following each frame.

```java
fog.clearLights().light(playerX, playerY, 0.35f, 0.08f);
fog.begin();
fog.draw(-1, -1, 2, 2);
fog.end();
```

Lights persist until `clearLights()`. The application owns exploration history
and chooses the current reveal positions. `begin()` opens a pass that loads the
existing frame. With `begin(pass)`, the caller keeps ownership of the pass and
ends it after `fog.end()`. Dispose the renderer when its graphics resources are
no longer needed.

Run `./gradlew :tests:platform:desktop:verify_fog_of_war` to check the revealed
and covered pixels of both overlays on desktop OpenGL.
