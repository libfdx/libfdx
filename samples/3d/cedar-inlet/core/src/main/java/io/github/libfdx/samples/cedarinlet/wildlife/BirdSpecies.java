package io.github.libfdx.samples.cedarinlet.wildlife;

/** Dimensions in body units; scale converts the complete rig to metres. */
enum BirdSpecies {
    BARN_SWALLOW(.119, 1.32, .94, .49, .16, .56, 0x374b58, 0xe9d6b1, 0x44474d),
    BELTED_KINGFISHER(.182, 1.48, .73, .25, .52, .71, 0x607687, 0xf0ecdd, 0x495662),
    BLACK_CAPPED_CHICKADEE(.090, 1.06, .81, .17, .16, .66, 0x777d7a, 0xead9bd, 0x646561);

    final double scale, wing, tail, sweep, bill, head;
    final int mantle, belly, quill;

    BirdSpecies(double scale, double wing, double tail, double sweep, double bill, double head, int mantle,
            int belly, int quill) {
        this.scale = scale;
        this.wing = wing;
        this.tail = tail;
        this.sweep = sweep;
        this.bill = bill;
        this.head = head;
        this.mantle = mantle;
        this.belly = belly;
        this.quill = quill;
    }

    private static final BirdSpecies[] FLOCK = {BARN_SWALLOW, BELTED_KINGFISHER, BLACK_CAPPED_CHICKADEE};

    static BirdSpecies member(int index) {
        return FLOCK[index % FLOCK.length];
    }

    double wingspan() {
        return 2 * (.11 + wing) * scale;
    }

}
