package io.github.libfdx.samples.cedarinlet.world;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Objects;

public final class ModelFixtures {
    public static final CedarModels MODELS = read();

    private ModelFixtures() {}

    private static CedarModels read() {
        try (var input = ModelFixtures.class.getResourceAsStream("/" + CedarModels.FILE)) {
            return new CedarModels(Objects.requireNonNull(input).readAllBytes());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

}
