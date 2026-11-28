# 3D Orbit Scene

Orbit Saturn, follow Dione, Enceladus and Mimas, and watch a comet pass the rings. Drag with the left mouse button to orbit, scroll to zoom, and press Space to pause or resume. The camera also works while paused.

The planet and tidally locked moons share a clock running at 120 simulated seconds per real second. Saturn turns once in 5 minutes 21 seconds of playback. Mimas takes about 11 minutes to circle the planet, Enceladus 16 minutes and Dione 33 minutes. The moons are enlarged and their orbits compressed for visibility. The comet follows an illustrative path. [Saturn rotation](https://science.nasa.gov/saturn/facts/) · [Satellite orbital periods](https://ssd.jpl.nasa.gov/sats/elem/)

Sunlight passes through the ring density profile to cast a banded shadow onto the oblate cloud deck. A thin haze scatters light along the sunlit limb. Gas particles flow away from the Sun in the comet’s narrow ion tail, while dust spreads into a softer, curved fan. The two tails change appearance as you orbit the scene. [Image credits](assets/IMAGE-CREDITS.txt)

## Run from the libFDX checkout

```shell
./gradlew :samples:3d:orbit-scene:platform:desktop:libfdx_desktop_jvm_gl_run
./gradlew :samples:3d:orbit-scene:platform:web:libfdx_web_js_webgl_run
```

In an exported project, the corresponding task paths start with `:platform:desktop:` or `:platform:web:`.
