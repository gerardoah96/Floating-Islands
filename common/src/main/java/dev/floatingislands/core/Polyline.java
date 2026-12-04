package dev.floatingislands.core;

import java.util.ArrayList;
import java.util.List;

/** A path of 3D points with distances measured along it. */
public final class Polyline {
    private final double[][] points;
    private final double[] arc;

    public Polyline(List<double[]> pts) {
        points = pts.toArray(new double[0][]);
        arc = new double[points.length];
        for (int i = 1; i < points.length; i++) {
            arc[i] = arc[i - 1] + dist(points[i - 1], points[i]);
        }
    }

    public double length() {
        return arc.length == 0 ? 0 : arc[arc.length - 1];
    }

    /** The point at distance s along the path. */
    public double[] at(double s) {
        if (s <= 0) {
            return points[0].clone();
        }
        if (s >= length()) {
            return points[points.length - 1].clone();
        }
        int lo = 0, hi = arc.length - 1;
        while (hi - lo > 1) {
            int mid = (lo + hi) / 2;
            if (arc[mid] <= s) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        double f = (s - arc[lo]) / Math.max(1e-9, arc[hi] - arc[lo]);
        double[] a = points[lo], b = points[hi];
        return new double[]{a[0] + f * (b[0] - a[0]), a[1] + f * (b[1] - a[1]), a[2] + f * (b[2] - a[2])};
    }

    /** The first part of the path, up to distance s. */
    public Polyline head(double s) {
        List<double[]> out = new ArrayList<>();
        for (double d = 0; d < s; d += 1.0) {
            out.add(at(d));
        }
        out.add(at(s));
        return new Polyline(out);
    }

    /** A curve from a to b that sags by the given number of blocks in the middle. */
    public static Polyline sagging(double[] a, double[] b, double sag) {
        List<double[]> out = new ArrayList<>();
        double[] mid = {(a[0] + b[0]) / 2, (a[1] + b[1]) / 2 - 2 * sag, (a[2] + b[2]) / 2};
        int n = (int) Math.ceil(dist(a, b) * 2) + 2;
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n, u = 1 - t;
            out.add(new double[]{u * u * a[0] + 2 * u * t * mid[0] + t * t * b[0], u * u * a[1] + 2 * u * t * mid[1] + t * t * b[1],
                    u * u * a[2] + 2 * u * t * mid[2] + t * t * b[2]});
        }
        return new Polyline(out);
    }

    public static double dist(double[] a, double[] b) {
        return Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]));
    }
}
