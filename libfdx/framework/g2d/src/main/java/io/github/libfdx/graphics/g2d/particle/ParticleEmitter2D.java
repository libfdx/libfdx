package io.github.libfdx.graphics.g2d.particle;

import io.github.libfdx.core.FdxException;
import io.github.libfdx.graphics.g2d.Batch2D;
import io.github.libfdx.graphics.g2d.TextureRegion;
import io.github.libfdx.graphics.particles.ParticleCurve;
import io.github.libfdx.graphics.particles.ParticleVolume;

/**
 * Not thread-safe. Owns only CPU storage; textures and renderers are borrowed.
 * Configuration of motion/curves affects live particles; spawn ranges affect future particles.
 * Updates and renders a fixed-capacity 2D particle emitter.
 *
 * @author xpenatan
 */
public final class ParticleEmitter2D {
    private final int maxParticles;
    private final float[] x;
    private final float[] y;
    private final float[] velocityX;
    private final float[] velocityY;
    private final float[] age;
    private final float[] lifetime;
    private final float[] startSize;
    private final float[] endSize;
    private final float[] rotationDegrees;
    private final float[] angularVelocityDegrees;
    private final float[] startRed;
    private final float[] startGreen;
    private final float[] startBlue;
    private final float[] startAlpha;
    private final float[] endRed;
    private final float[] endGreen;
    private final float[] endBlue;
    private final float[] endAlpha;
    private float spawnWidth, spawnHeight;
    private float drag;
    private float turbulenceStrength, turbulenceFrequency = 1, simulationTime;
    private float aspectRatio = 1;
    private ParticleCurve sizeCurve = ParticleCurve.LINEAR;
    private ParticleCurve colorCurve = ParticleCurve.LINEAR;
    private ParticleCurve opacityCurve;
    private int activeCount;
    private int rngState = 0x1234ABCD;
    private float emitX;
    private float emitY;
    private float emissionRate;
    private float emissionRemainder;
    private float minLifetime = 1.0f;
    private float maxLifetimeValue = 1.0f;
    private float minSpeed;
    private float maxSpeed;
    private float directionDegrees = 90.0f;
    private float spreadDegrees = 360.0f;
    private float gravityX;
    private float gravityY;
    private float minStartSize = 0.08f;
    private float maxStartSize = 0.08f;
    private float minEndSize = 0.0f;
    private float maxEndSize;
    private float startColorRed = 1.0f;
    private float startColorGreen = 1.0f;
    private float startColorBlue = 1.0f;
    private float startColorAlpha = 1.0f;
    private float endColorRed = 1.0f;
    private float endColorGreen = 1.0f;
    private float endColorBlue = 1.0f;
    private float endColorAlpha = 0.0f;
    private float minRotationDegrees;
    private float maxRotationDegrees;
    private float minAngularVelocityDegrees;
    private float maxAngularVelocityDegrees;

    /**
     * Creates a particle emitter.
     *
     * @param maxParticles the maximum active particles
     */
    public ParticleEmitter2D(int maxParticles) {
        if (maxParticles <= 0) {
            throw new FdxException("ParticleEmitter2D maxParticles must be greater than zero");
        }
        this.maxParticles = maxParticles;
        x = new float[maxParticles];
        y = new float[maxParticles];
        velocityX = new float[maxParticles];
        velocityY = new float[maxParticles];
        age = new float[maxParticles];
        lifetime = new float[maxParticles];
        startSize = new float[maxParticles];
        endSize = new float[maxParticles];
        rotationDegrees = new float[maxParticles];
        angularVelocityDegrees = new float[maxParticles];
        startRed = new float[maxParticles];
        startGreen = new float[maxParticles];
        startBlue = new float[maxParticles];
        startAlpha = new float[maxParticles];
        endRed = new float[maxParticles];
        endGreen = new float[maxParticles];
        endBlue = new float[maxParticles];
        endAlpha = new float[maxParticles];
    }

    /**
     * Sets the random seed and returns this emitter.
     *
     * @param seed the seed
     * @return this emitter
     */
    public ParticleEmitter2D seed(int seed) {
        rngState = seed;
        return this;
    }

    /**
     * Sets the emitter position and returns this emitter.
     *
     * @param x the x coordinate
     * @param y the y coordinate
     * @return this emitter
     */
    public ParticleEmitter2D position(float x, float y) {
        validateFinite(x, "ParticleEmitter2D x");
        validateFinite(y, "ParticleEmitter2D y");
        emitX = x;
        emitY = y;
        return this;
    }

    /**
     * Sets the emission rate and returns this emitter.
     *
     * @param particlesPerSecond the particles per second
     * @return this emitter
     */
    public ParticleEmitter2D emissionRate(float particlesPerSecond) {
        validateFinite(particlesPerSecond, "ParticleEmitter2D emission rate");
        if (particlesPerSecond < 0.0f) {
            throw new FdxException("ParticleEmitter2D emission rate cannot be negative");
        }
        emissionRate = particlesPerSecond;
        return this;
    }

    /**
     * Sets a fixed particle lifetime and returns this emitter.
     *
     * @param seconds the lifetime in seconds
     * @return this emitter
     */
    public ParticleEmitter2D lifetime(float seconds) {
        return lifetime(seconds, seconds);
    }

    /**
     * Sets the particle lifetime range and returns this emitter.
     *
     * @param minSeconds the minimum lifetime in seconds
     * @param maxSeconds the maximum lifetime in seconds
     * @return this emitter
     */
    public ParticleEmitter2D lifetime(float minSeconds, float maxSeconds) {
        validateRange(minSeconds, maxSeconds, true, "ParticleEmitter2D lifetime");
        minLifetime = minSeconds;
        maxLifetimeValue = maxSeconds;
        return this;
    }

    /**
     * Sets a fixed particle speed and returns this emitter.
     *
     * @param unitsPerSecond the speed
     * @return this emitter
     */
    public ParticleEmitter2D speed(float unitsPerSecond) {
        return speed(unitsPerSecond, unitsPerSecond);
    }

    /**
     * Sets the particle speed range and returns this emitter.
     *
     * @param minUnitsPerSecond the minimum speed
     * @param maxUnitsPerSecond the maximum speed
     * @return this emitter
     */
    public ParticleEmitter2D speed(float minUnitsPerSecond, float maxUnitsPerSecond) {
        validateRange(minUnitsPerSecond, maxUnitsPerSecond, false, "ParticleEmitter2D speed");
        minSpeed = minUnitsPerSecond;
        maxSpeed = maxUnitsPerSecond;
        return this;
    }

    /**
     * Sets the emission direction and spread and returns this emitter.
     *
     * @param degrees the center direction in degrees
     * @param spreadDegrees the total spread in degrees
     * @return this emitter
     */
    public ParticleEmitter2D direction(float degrees, float spreadDegrees) {
        validateFinite(degrees, "ParticleEmitter2D direction");
        validateFinite(spreadDegrees, "ParticleEmitter2D spread");
        if (spreadDegrees < 0.0f) {
            throw new FdxException("ParticleEmitter2D spread cannot be negative");
        }
        this.directionDegrees = degrees;
        this.spreadDegrees = spreadDegrees;
        return this;
    }

    /**
     * Sets particle gravity and returns this emitter.
     *
     * @param x the gravity x
     * @param y the gravity y
     * @return this emitter
     */
    public ParticleEmitter2D gravity(float x, float y) {
        validateFinite(x, "ParticleEmitter2D gravity x");
        validateFinite(y, "ParticleEmitter2D gravity y");
        gravityX = x;
        gravityY = y;
        return this;
    }

    /**
     * Sets fixed start and end particle sizes and returns this emitter.
     *
     * @param start the start size
     * @param end the end size
     * @return this emitter
     */
    public ParticleEmitter2D size(float start, float end) {
        return size(start, start, end, end);
    }

    /**
     * Sets particle start and end size ranges and returns this emitter.
     *
     * @param minStart the minimum start size
     * @param maxStart the maximum start size
     * @param minEnd the minimum end size
     * @param maxEnd the maximum end size
     * @return this emitter
     */
    public ParticleEmitter2D size(float minStart, float maxStart, float minEnd, float maxEnd) {
        validateRange(minStart, maxStart, true, "ParticleEmitter2D start size");
        validateRange(minEnd, maxEnd, false, "ParticleEmitter2D end size");
        minStartSize = minStart;
        maxStartSize = maxStart;
        minEndSize = minEnd;
        maxEndSize = maxEnd;
        return this;
    }

    /**
     * Sets particle start and end colors and returns this emitter.
     *
     * @param startRed the start red
     * @param startGreen the start green
     * @param startBlue the start blue
     * @param startAlpha the start alpha
     * @param endRed the end red
     * @param endGreen the end green
     * @param endBlue the end blue
     * @param endAlpha the end alpha
     * @return this emitter
     */
    public ParticleEmitter2D color(float startRed, float startGreen, float startBlue, float startAlpha,
            float endRed, float endGreen, float endBlue, float endAlpha) {
        validateColor(startRed, "ParticleEmitter2D start red");
        validateColor(startGreen, "ParticleEmitter2D start green");
        validateColor(startBlue, "ParticleEmitter2D start blue");
        validateColor(startAlpha, "ParticleEmitter2D start alpha");
        validateColor(endRed, "ParticleEmitter2D end red");
        validateColor(endGreen, "ParticleEmitter2D end green");
        validateColor(endBlue, "ParticleEmitter2D end blue");
        validateColor(endAlpha, "ParticleEmitter2D end alpha");
        this.startColorRed = startRed;
        this.startColorGreen = startGreen;
        this.startColorBlue = startBlue;
        this.startColorAlpha = startAlpha;
        this.endColorRed = endRed;
        this.endColorGreen = endGreen;
        this.endColorBlue = endBlue;
        this.endColorAlpha = endAlpha;
        return this;
    }

    /**
     * Sets particle rotation ranges and returns this emitter.
     *
     * @param minDegrees the minimum start rotation
     * @param maxDegrees the maximum start rotation
     * @param minAngularVelocityDegrees the minimum angular velocity
     * @param maxAngularVelocityDegrees the maximum angular velocity
     * @return this emitter
     */
    public ParticleEmitter2D rotation(float minDegrees, float maxDegrees,
            float minAngularVelocityDegrees, float maxAngularVelocityDegrees) {
        validateOrderedRange(minDegrees, maxDegrees, "ParticleEmitter2D rotation");
        validateOrderedRange(minAngularVelocityDegrees, maxAngularVelocityDegrees,
                "ParticleEmitter2D angular velocity");
        minRotationDegrees = minDegrees;
        this.maxRotationDegrees = maxDegrees;
        this.minAngularVelocityDegrees = minAngularVelocityDegrees;
        this.maxAngularVelocityDegrees = maxAngularVelocityDegrees;
        return this;
    }

    /**
     * Updates particles and returns the active count.
     *
     * @param deltaSeconds the elapsed time in seconds
     * @return the active particle count
     */
    public int update(float deltaSeconds) {
        validateFinite(deltaSeconds, "ParticleEmitter2D deltaSeconds");
        if (deltaSeconds < 0.0f) {
            throw new FdxException("ParticleEmitter2D deltaSeconds cannot be negative");
        }
        updateActive(deltaSeconds);
        if (emissionRate > 0.0f && activeCount < maxParticles) {
            emissionRemainder += emissionRate * deltaSeconds;
            int emitCount = (int) emissionRemainder;
            if (emitCount > 0) {
                emissionRemainder -= emitCount;
                emit(emitCount);
            }
        }
        return activeCount;
    }

    /**
     * Emits particles immediately.
     *
     * @param count the requested count
     * @return the emitted count
     */
    public int emit(int count) {
        if (count < 0) {
            throw new FdxException("ParticleEmitter2D emit count cannot be negative");
        }
        int emitted = 0;
        while (emitted < count && activeCount < maxParticles) {
            spawn(activeCount);
            activeCount++;
            emitted++;
        }
        return emitted;
    }

    /**
     * Clears active particles.
     *
     * @return this emitter
     */
    public ParticleEmitter2D clear() {
        activeCount = 0;
        emissionRemainder = 0.0f;
        return this;
    }

    /**
     * Renders active particles through a caller-owned batch.
     *
     * @param region the particle texture region
     * @param batch the batch
     * @return the number of drawn particles
     */
    public int render(TextureRegion region, Batch2D batch) {
        if (region == null) {
            throw new FdxException("ParticleEmitter2D texture region cannot be null");
        }
        if (batch == null) {
            throw new FdxException("ParticleEmitter2D batch cannot be null");
        }
        int drawn = 0;
        for (int i = 0; i < activeCount; i++) {
            float size = size(i);
            if (size <= 0.0f || alpha(i) <= 0.0f) {
                continue;
            }
            float halfSize = size * 0.5f;
            batch.color(red(i), green(i), blue(i), alpha(i));
            batch.draw(region, x[i] - halfSize * aspectRatio, y[i] - halfSize, size * aspectRatio, size,
                    halfSize * aspectRatio, halfSize, rotationDegrees[i]);
            drawn++;
        }
        batch.color(1.0f, 1.0f, 1.0f, 1.0f);
        return drawn;
    }

    /**
     * Returns the maximum particle count.
     *
     * @return the maximum particle count
     */
    public int maxParticles() {
        return maxParticles;
    }

    /**
     * Returns the active particle count.
     *
     * @return the active particle count
     */
    public int activeCount() {
        return activeCount;
    }

    /**
     * Returns the particle x coordinate.
     *
     * @param index the particle index
     * @return the x coordinate
     */
    public float x(int index) {
        checkIndex(index);
        return x[index];
    }

    /**
     * Returns the particle y coordinate.
     *
     * @param index the particle index
     * @return the y coordinate
     */
    public float y(int index) {
        checkIndex(index);
        return y[index];
    }

    /**
     * Returns the particle age.
     *
     * @param index the particle index
     * @return the age in seconds
     */
    public float age(int index) {
        checkIndex(index);
        return age[index];
    }

    /**
     * Returns the particle lifetime.
     *
     * @param index the particle index
     * @return the lifetime in seconds
     */
    public float lifetime(int index) {
        checkIndex(index);
        return lifetime[index];
    }

    /**
     * Returns the particle current size.
     *
     * @param index the particle index
     * @return the current size
     */
    public float size(int index) {
        checkIndex(index);
        return lerp(startSize[index], endSize[index], sizeCurve.sample(progress(index)));
    }

    /**
     * Returns the particle current red.
     *
     * @param index the particle index
     * @return the current red
     */
    public float red(int index) {
        checkIndex(index);
        return lerp(startRed[index], endRed[index], colorCurve.sample(progress(index)));
    }

    /**
     * Returns the particle current green.
     *
     * @param index the particle index
     * @return the current green
     */
    public float green(int index) {
        checkIndex(index);
        return lerp(startGreen[index], endGreen[index], colorCurve.sample(progress(index)));
    }

    /**
     * Returns the particle current blue.
     *
     * @param index the particle index
     * @return the current blue
     */
    public float blue(int index) {
        checkIndex(index);
        return lerp(startBlue[index], endBlue[index], colorCurve.sample(progress(index)));
    }

    /**
     * Returns the particle current alpha.
     *
     * @param index the particle index
     * @return the current alpha
     */
    public float alpha(int index) {
        checkIndex(index);
        return lerp(startAlpha[index], endAlpha[index], colorCurve.sample(progress(index))) * (opacityCurve == null ? 1 : opacityCurve.sample(progress(index)));
    }

    /**
     * Returns the particle rotation.
     *
     * @param index the particle index
     * @return the rotation in degrees
     */
    public float rotationDegrees(int index) {
        checkIndex(index);
        return rotationDegrees[index];
    }

    /** Sets the centered rectangular spawn area for future particles. Full extents must be nonnegative. */
    public ParticleEmitter2D spawnArea(float width, float height) {
        validateRange(width, width, false, "spawn width");
        validateRange(height, height, false, "spawn height");

        spawnWidth = width;
        spawnHeight = height;

        return this;
    }

    /** Sets exponential velocity damping per second, applied to all live particles. Zero disables drag. */
    public ParticleEmitter2D drag(float value) {
        validateRange(value, value, false, "particle drag");
        drag = value;
        return this;
    }

    /** Sets rendered width / height for all live particles; size remains the height. */
    public ParticleEmitter2D aspectRatio(float value) {
        validateRange(value, value, true, "particle aspect ratio");
        aspectRatio = value;
        return this;
    }

    /**
     * Borrows immutable curves for all live particles. Size/color curves control interpolation
     * between spawn-sampled endpoints. Opacity multiplies interpolated alpha; null disables it.
     * Custom curves allow pulses, delayed growth, and fade-in without per-frame allocation.
     */
    public ParticleEmitter2D curves(ParticleCurve size, ParticleCurve color, ParticleCurve opacity) {
        if (size == null || color == null) throw new FdxException("Size and color curves cannot be null");
        sizeCurve = size;
        colorCurve = color;
        opacityCurve = opacity;
        return this;
    }

    /** Sets smooth world-space turbulent acceleration; strength >= 0 and frequency > 0. */
    public ParticleEmitter2D turbulence(float strength, float frequency) {
        validateRange(strength, strength, false, "turbulence strength");
        validateRange(frequency, frequency, true, "turbulence frequency");
        turbulenceStrength = strength; turbulenceFrequency = frequency; return this;
    }

    /**
     * Deposits live particles into a borrowed density volume without drawing sprites or allocating.
     * The 2D plane is placed at the supplied world Z; each particle has spherical thickness.
     * Clear the volume once before depositing all emitters. Size is the kernel diameter.
     */
    public void deposit(ParticleVolume volume, ParticleVolume.Medium medium, float worldZ) {
        if (volume == null || medium == null) throw new FdxException("Volume and medium are required");
        validateFinite(worldZ, "volume z");
        for (int i = 0; i < activeCount; i++) {
            float radius = size(i) * 0.5f;
            float opacity = alpha(i);
            if (radius > 0 && opacity > 0) volume.add(x[i], y[i], worldZ, radius,
                    opacity * 2, 1 - progress(i), medium);
        }
    }

    private void updateActive(float deltaSeconds) {
        simulationTime += deltaSeconds;
        float damping = (float)Math.exp(-drag * deltaSeconds);
        int i = 0;
        while (i < activeCount) {
            float phase = simulationTime * 1.3f;
            float fx = x[i] * turbulenceFrequency;
            float fy = y[i] * turbulenceFrequency;
            velocityX[i] += turbulenceStrength * (float)Math.sin(fy * 2.1f - phase) * deltaSeconds;
            velocityY[i] += turbulenceStrength * 0.35f * (float)Math.sin(fx * 1.7f + phase) * deltaSeconds;
            velocityX[i] += gravityX * deltaSeconds;
            velocityY[i] += gravityY * deltaSeconds;
            velocityX[i] *= damping;
            x[i] += velocityX[i] * deltaSeconds;
            velocityY[i] *= damping;
            y[i] += velocityY[i] * deltaSeconds;
            rotationDegrees[i] += angularVelocityDegrees[i] * deltaSeconds;
            age[i] += deltaSeconds;
            if (age[i] >= lifetime[i]) {
                remove(i);
            } else {
                i++;
            }
        }
    }

    private void spawn(int index) {
        x[index] = emitX + random(-spawnWidth * 0.5f, spawnWidth * 0.5f);
        y[index] = emitY + random(-spawnHeight * 0.5f, spawnHeight * 0.5f);
        age[index] = 0.0f;
        lifetime[index] = random(minLifetime, maxLifetimeValue);
        float angle = (float)Math.toRadians(directionDegrees + (nextFloat() * 2.0f - 1.0f)
                * spreadDegrees * 0.5f);
        float speed = random(minSpeed, maxSpeed);
        velocityX[index] = (float)Math.cos(angle) * speed;
        velocityY[index] = (float)Math.sin(angle) * speed;
        startSize[index] = random(minStartSize, maxStartSize);
        endSize[index] = random(minEndSize, maxEndSize);
        rotationDegrees[index] = random(minRotationDegrees, maxRotationDegrees);
        angularVelocityDegrees[index] = random(minAngularVelocityDegrees, maxAngularVelocityDegrees);
        startRed[index] = startColorRed;
        startGreen[index] = startColorGreen;
        startBlue[index] = startColorBlue;
        startAlpha[index] = startColorAlpha;
        endRed[index] = endColorRed;
        endGreen[index] = endColorGreen;
        endBlue[index] = endColorBlue;
        endAlpha[index] = endColorAlpha;
    }

    private void remove(int index) {
        int last = activeCount - 1;
        if (index != last) {
            x[index] = x[last];
            y[index] = y[last];
            velocityX[index] = velocityX[last];
            velocityY[index] = velocityY[last];
            age[index] = age[last];
            lifetime[index] = lifetime[last];
            startSize[index] = startSize[last];
            endSize[index] = endSize[last];
            rotationDegrees[index] = rotationDegrees[last];
            angularVelocityDegrees[index] = angularVelocityDegrees[last];
            startRed[index] = startRed[last];
            startGreen[index] = startGreen[last];
            startBlue[index] = startBlue[last];
            startAlpha[index] = startAlpha[last];
            endRed[index] = endRed[last];
            endGreen[index] = endGreen[last];
            endBlue[index] = endBlue[last];
            endAlpha[index] = endAlpha[last];
        }
        activeCount--;
    }

    private float progress(int index) {
        float value = lifetime[index] > 0.0f ? age[index] / lifetime[index] : 1.0f;
        if (value <= 0.0f) {
            return 0.0f;
        }
        return value >= 1.0f ? 1.0f : value;
    }

    private float random(float min, float max) {
        if (min == max) {
            return min;
        }
        return min + (max - min) * nextFloat();
    }

    private float nextFloat() {
        rngState = rngState * 1664525 + 1013904223;
        return ((rngState >>> 8) & 0xFFFFFF) / 16777216.0f;
    }

    private float lerp(float start, float end, float progress) {
        return start + (end - start) * progress;
    }

    private void checkIndex(int index) {
        if (index < 0 || index >= activeCount) {
            throw new IndexOutOfBoundsException("Particle index " + index + " outside active count " + activeCount);
        }
    }

    private void validateRange(float min, float max, boolean positive, String name) {
        validateFinite(min, name + " min");
        validateFinite(max, name + " max");
        if (positive && min <= 0.0f) {
            throw new FdxException(name + " minimum must be greater than zero");
        }
        if (!positive && min < 0.0f) {
            throw new FdxException(name + " minimum cannot be negative");
        }
        if (max < min) {
            throw new FdxException(name + " maximum cannot be less than minimum");
        }
    }

    private void validateOrderedRange(float min, float max, String name) {
        validateFinite(min, name + " min");
        validateFinite(max, name + " max");
        if (max < min) {
            throw new FdxException(name + " maximum cannot be less than minimum");
        }
    }

    private void validateColor(float value, String name) {
        validateFinite(value, name);
        if (value < 0.0f || value > 1.0f) {
            throw new FdxException(name + " must be between zero and one");
        }
    }

    private void validateFinite(float value, String name) {
        if (Float.isNaN(value) || Float.isInfinite(value)) {
            throw new FdxException(name + " must be finite");
        }
    }
}
