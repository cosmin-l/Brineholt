package brineholt;

/** An ARGB bitmap. The alpha byte doubles as a pixel mode: see the constants. */
final class Tex {
    static final int CLEAR = 0, GLASS = 0x60, BRIGHT = 0xFE, SOLID = 0xFF;
    final int w, h;
    final int[] px;
    /** Surface ripples (water, brine). */
    boolean liquid;
    /** Units per texel when used as a sprite. */
    double scale = 1;

    Tex(int w, int h) { this.w = w; this.h = h; px = new int[w * h]; }

    int get(int x, int y) { return px[Math.floorMod(y, h) * w + Math.floorMod(x, w)]; }

    void set(int x, int y, int argb) { if (x >= 0 && y >= 0 && x < w && y < h) px[y * w + x] = argb; }

    static int rgb(double r, double g, double b) { return argb(255, r, g, b); }

    static int argb(int a, double r, double g, double b) {
        return a << 24 | c(r) << 16 | c(g) << 8 | c(b);
    }

    private static int c(double v) { return v < 0 ? 0 : v > 255 ? 255 : (int) v; }

    static int mul(int c, double f) {
        return argb(c >>> 24, (c >> 16 & 255) * f, (c >> 8 & 255) * f, (c & 255) * f);
    }

    static int mix(int a, int b, double t) {
        return argb(255, (a >> 16 & 255) * (1 - t) + (b >> 16 & 255) * t,
                (a >> 8 & 255) * (1 - t) + (b >> 8 & 255) * t, (a & 255) * (1 - t) + (b & 255) * t);
    }
}
