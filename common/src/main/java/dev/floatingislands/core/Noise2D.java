package dev.floatingislands.core;

/** Smooth 2D noise in about [-1, 1], made from a few random sine waves. */
public final class Noise2D {
    private final double[] amp, freq, theta, phase;
    private final double norm;

    public Noise2D(Rng rng, int waves, double scale) {
        amp = new double[waves];
        freq = new double[waves];
        theta = new double[waves];
        phase = new double[waves];
        double sum = 0;
        for (int i = 0; i < waves; i++) {
            amp[i] = rng.uniform(0.5, 1.0);
            freq[i] = rng.uniform(0.6, 1.6) / scale;
            theta[i] = rng.uniform(0, 2 * Math.PI);
            phase[i] = rng.uniform(0, 2 * Math.PI);
            sum += amp[i];
        }
        norm = sum;
    }

    public double at(double x, double z) {
        double v = 0;
        for (int i = 0; i < amp.length; i++) {
            v += amp[i] * Math.sin(freq[i] * (x * Math.cos(theta[i]) + z * Math.sin(theta[i])) * 2 * Math.PI + phase[i]);
        }
        return v / norm;
    }
}
