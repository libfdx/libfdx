# Terrain

Add `graphics_terrain` to use the terrain APIs previously included in G3D.
Existing imports under `io.github.libfdx.graphics.g3d.terrain` stay the same.
The extension depends only on libFDX math and works without a graphics device.

- [TileStreamer](src/main/java/io/github/libfdx/graphics/g3d/terrain/TileStreamer.java)
  schedules XZ tiles nearest first. The application builds and publishes each
  tile on the calling thread.
- [TerrainHorizon3D](src/main/java/io/github/libfdx/graphics/g3d/terrain/TerrainHorizon3D.java)
  tests whether solid terrain hides a bounding box. Supply conservative
  heights and omit gaps or uncertain parts of the landscape.
- [TriangleSurface3D](src/main/java/io/github/libfdx/graphics/g3d/terrain/TriangleSurface3D.java)
  indexes Y-up triangles for vertical contact and placement queries. Concurrent
  queries can share the index with separate result and scratch objects.

Run `./gradlew :libfdx:extensions:graphics:terrain:test` for the terrain tests.
