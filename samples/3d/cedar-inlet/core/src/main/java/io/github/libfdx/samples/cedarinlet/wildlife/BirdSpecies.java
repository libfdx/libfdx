package io.github.libfdx.samples.cedarinlet.wildlife;

/** Dimensions in body units; scale converts the complete rig to metres. */
enum BirdSpecies {
    BARN_SWALLOW("barn-swallow", .119, 1.32),
    BELTED_KINGFISHER("belted-kingfisher", .182, 1.48),
    BLACK_CAPPED_CHICKADEE("black-capped-chickadee", .090, 1.06);

    final String model;
    final double scale, wing;

    BirdSpecies(String model, double scale, double wing) {
        this.model = model;
        this.scale = scale;
        this.wing = wing;
    }

    private static final BirdSpecies[] FLOCK = {BARN_SWALLOW, BELTED_KINGFISHER, BLACK_CAPPED_CHICKADEE};

    static BirdSpecies member(int index) {
        return FLOCK[index % FLOCK.length];
    }

    double wingspan() {
        return 2 * (.11 + wing) * scale;
    }

}
