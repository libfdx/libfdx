package io.github.libfdx.samples.cedarinlet.world;

import java.util.ArrayList;

/** Contact points registered by the geometry that supports the bird's feet. */
public final class BirdPerches {
    public enum Kind { BRANCH, ROOF, POST, ROCK }

    public static final class Site {
        public final Kind kind;
        public final double x, y, z, outX, outZ, windBend;
        private int occupant = -1;

        Site(Kind kind, double x, double y, double z, double outX, double outZ, double windBend) {
            this.kind = kind;
            this.x = x;
            this.y = y;
            this.z = z;
            this.windBend = windBend;
            double length = Math.hypot(outX, outZ);
            this.outX = outX / length;
            this.outZ = outZ / length;
        }

        public boolean available(int bird) {
            return occupant < 0 || occupant == bird;
        }

        public void occupy(int bird) {
            if (!available(bird)) throw new IllegalStateException("Occupied bird perch");
            occupant = bird;
        }

        public void release(int bird) {
            if (occupant == bird) occupant = -1;
        }

    }

    private final ArrayList<Site> sites = new ArrayList<>();

    public void add(Kind kind, SceneryMesh.Point contact, double outwardX, double outwardZ) {
        sites.add(new Site(kind, contact.x(), contact.y(), contact.z(), outwardX, outwardZ, 0));
    }

    public void branch(SceneryMesh.Point contact, double outwardX, double outwardZ, double windBend) {
        sites.add(new Site(Kind.BRANCH, contact.x(), contact.y(), contact.z(), outwardX, outwardZ, windBend));
    }

    public int size() {
        return sites.size();
    }

    public Site get(int index) {
        return sites.get(index);
    }

}
