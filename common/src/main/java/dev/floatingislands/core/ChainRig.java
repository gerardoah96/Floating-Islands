package dev.floatingislands.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Hangs chains between an island and the ground. Subclasses decide where the chains run and what the ground
 * anchor looks like. The shared part is here: painting a whole chain, and working out what a snapped chain does.
 *
 * A snapped chain keeps its length. The piece still on the island hangs straight down from its anchor. The piece
 * on the ground bolt lies along the real ground, following its rises and dips, back toward where it fell from, and
 * drops into any crater it reaches.
 * The higher the snap, the bigger the furrow it digs, and age covers the fallen piece with earth.
 */
public abstract class ChainRig {
    protected final BlockBuffer buffer;
    protected final Ground ground;
    protected final Rng rng;
    protected final double wear;
    protected final LinkSpec spec;
    /** What the ground is made of, for the earth thrown up and piled over fallen chains. */
    protected Realm realm = Realm.OVERWORLD;

    protected ChainRig(BlockBuffer buffer, Ground ground, Rng rng, double wear, LinkSpec spec) {
        this.buffer = buffer;
        this.ground = ground;
        this.rng = rng;
        this.wear = wear;
        this.spec = spec;
    }

    /** Sets what the ground is made of. */
    public final ChainRig in(Realm r) {
        this.realm = r;
        return this;
    }

    /** Height of a link's centre above the ground surface when it lies on the ground. */
    protected abstract double restHeight();

    /** The anchor that holds the chain's lower end, at a point on the ground. */
    protected abstract void bolt(double[] at);

    /** Paints the chain along the path (island end first). Returns the height of the snap, or -1 if it is whole. */
    protected final double hang(Polyline whole, boolean broken) {
        double[] top = whole.at(0), foot = whole.at(whole.length());
        bolt(foot);
        if (!broken) {
            ChainPainter.paint(buffer, whole, spec, false);
            return -1;
        }
        double snapAt = rng.uniform(0.2, 0.8) * whole.length();
        double[] snap = whole.at(snapAt);
        double snapHeight = Math.max(0, snap[1] - ground.surface((int) Math.round(snap[0]), (int) Math.round(snap[2])));
        double room = top[1] - ground.surface((int) Math.round(top[0]), (int) Math.round(top[2])) - 3;
        double hangLength = Math.max(0, Math.max(Math.min(snapAt, room), Math.min(room, 2.0 * spec.pitch())));

        List<double[]> hanging = new ArrayList<>();
        for (int k = 0; k <= (int) hangLength; k++) {
            hanging.add(new double[]{top[0] + 0.3 * Math.sin(k * 0.6), top[1] - k, top[2]});
        }
        if (hanging.size() > 1) {
            ChainPainter.paint(buffer, new Polyline(hanging), spec, true);
        }
        fallen(top, foot, whole.length() - hangLength, snapHeight);
        return snapHeight;
    }

    private void fallen(double[] top, double[] foot, double length, double snapHeight) {
        double hx = top[0] - foot[0], hz = top[2] - foot[2], reach = Math.hypot(hx, hz);
        if (reach < 4) {                                                   // it hung straight down: it falls any which way
            double a = rng.uniform(0, 2 * Math.PI);
            hx = Math.cos(a);
            hz = Math.sin(a);
        } else {
            hx /= reach;
            hz /= reach;
        }
        int furrow = Limits.clamp((int) Math.round(snapHeight / 28.0), 0, 5);
        double halfWidth = spec.width() / 2.0 + 0.6 + snapHeight / 40.0;
        double buried = Limits.clamp((wear - 0.25) * 1.2, 0, 0.9), phase = rng.uniform(0, 6.283);

        List<double[]> pts = new ArrayList<>();
        List<int[]> open = new ArrayList<>();                              // ground cells under the chain, outside any crater
        pts.add(foot.clone());
        double used = 0;
        for (int k = 1; k < 900 && used < length; k++) {
            double wiggle = 1.6 * Math.sin(k / 6.0);
            double x = foot[0] + hx * k - hz * wiggle, z = foot[2] + hz * k + hx * wiggle;
            int gx = (int) Math.round(x), gz = (int) Math.round(z);
            boolean free = !ground.isDug(gx, gz) && k > 4;
            double[] p = {x, ground.surface(gx, gz) + restHeight() - (free ? furrow : 0), z};
            used += Polyline.dist(pts.get(pts.size() - 1), p);
            pts.add(p);
            if (free) {
                open.add(new int[]{k, gx, gz});
            }
        }
        Polyline lying = new Polyline(pts).head(length);

        for (int[] cell : open) {                                          // the furrow, dug before the chain goes in
            for (double w = -halfWidth - 1.2; w <= halfWidth + 1.2; w += 0.5) {
                int x = (int) Math.round(cell[1] - hz * w), z = (int) Math.round(cell[2] + hx * w);
                if (ground.isDug(x, z)) {
                    continue;
                }
                int surface = ground.surface(x, z);
                double across = Math.abs(w) / halfWidth;
                if (across <= 1) {
                    int deep = (int) Math.round(furrow * (1 - across * across));
                    for (int y = surface; y > surface - deep; y--) {
                        buffer.set(x, y, z, BlockBuffer.AIR);
                    }
                } else if (furrow >= 2 && buffer.get(x, surface, z) == null) {   // thrown earth along the edges
                    buffer.set(x, surface + 1, z, (x * 31 + z * 17) % 3 == 0 ? "gravel" : realm == Realm.OVERWORLD ? "coarse_dirt" : realm.soil);
                }
            }
        }
        ChainPainter.paint(buffer, lying, spec, true);
        for (int[] cell : open) {                                          // earth that has covered it since
            if (0.5 + 0.5 * Math.sin(cell[0] / 5.0 + phase) >= buried) {
                continue;
            }
            int mound = 1 + (cell[0] * 7 % 3);
            for (double w = -halfWidth; w <= halfWidth; w += 0.5) {
                int x = (int) Math.round(cell[1] - hz * w), z = (int) Math.round(cell[2] + hx * w);
                if (ground.isDug(x, z)) {
                    continue;
                }
                int surface = ground.surface(x, z);
                int crest = (int) Math.round(mound * (1 - Math.pow(Math.abs(w) / halfWidth, 2)));
                for (int y = surface - furrow + 1; y <= surface + crest; y++) {
                    buffer.set(x, y, z, y == surface + crest ? realm.top : realm.soil);
                }
            }
        }
    }
}
