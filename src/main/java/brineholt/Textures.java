package brineholt;

import java.util.*;

/** All wall, floor, sky and decal art, generated from noise and simple geometry. */
final class Textures {
    interface P { int at(int x, int y); }

    private static final Map<String, Tex> ALL = new HashMap<>();
    static Tex sky;

    static Tex get(String n) {
        Tex t = ALL.get(n);
        if (t == null) throw new IllegalArgumentException("no texture " + n);
        return t;
    }

    private static Tex make(String n, int w, int h, P p) {
        Tex t = new Tex(w, h);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) t.px[y * w + x] = p.at(x, y);
        ALL.put(n, t);
        return t;
    }

    static double hash(int x, int y, int s) {
        int h = x * 374761393 + y * 668265263 + s * 1274126177;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xffff) / 65535.0;
    }

    /** Tileable value noise; per = lattice cells across the 128 px tile. */
    static double noise(double x, double y, int per, int s) {
        double fx = x * per / 128, fy = y * per / 128;
        int ix = (int) Math.floor(fx), iy = (int) Math.floor(fy);
        double u = fx - ix, v = fy - iy;
        u = u * u * (3 - 2 * u); v = v * v * (3 - 2 * v);
        int a = Math.floorMod(ix, per), b = (a + 1) % per, c = Math.floorMod(iy, per), d = (c + 1) % per;
        return (hash(a, c, s) * (1 - u) + hash(b, c, s) * u) * (1 - v) + (hash(a, d, s) * (1 - u) + hash(b, d, s) * u) * v;
    }

    static double fbm(double x, double y, int per, int s) {
        return noise(x, y, per, s) * 0.5 + noise(x, y, per * 2, s + 1) * 0.27 + noise(x, y, per * 4, s + 2) * 0.15 + noise(x, y, per * 8, s + 3) * 0.08;
    }

    private static int tone(int rgb, double f) { return Tex.mul(0xFF000000 | rgb, f); }

    /** Bevelled cell shading: 1 inside, brighter at top/left edge, darker at bottom/right. */
    private static double bevel(int x, int y, int w, int h) {
        return x == 0 || y == 0 ? 1.3 : x == w - 1 || y == h - 1 ? 0.6 : 1;
    }

    private static int brick(int x, int y, int base, int mortar, int seed) {
        int row = y / 16, bx = (x + (row & 1) * 16) & 127, cx = bx / 32, ix = bx & 31, iy = y & 15;
        double n = fbm(x, y, 8, seed);
        if (ix < 2 || iy < 2) return tone(mortar, 0.6 + n * 0.5);
        double k = 0.75 + hash(cx, row, seed) * 0.4;
        k *= 0.7 + n * 0.6;
        if (iy == 2 || ix == 2) k *= 1.25;
        if (iy == 15 || ix == 31) k *= 0.7;
        return tone(base, k);
    }

    private static int plank(int x, int y, int base, int pw, int seed) {
        int p = x / pw, ix = x % pw, joint = (int) (hash(p, 3, seed) * 128);
        double g = noise(x * 6.0, y * 0.7 + p * 40, 32, seed + p) * 0.45 + noise(x * 2.0, y * 0.4, 16, seed + 9) * 0.25;
        double k = 0.6 + g + hash(p, 1, seed) * 0.2;
        if (ix == 0 || y == joint) return tone(base, 0.28);
        if (ix == 1) k *= 1.2;
        if ((Math.abs(y - joint) == 4) && (ix == 3 || ix == pw - 4)) return tone(0x9a9488, 0.8);
        return tone(base, k);
    }

    private static int metal(int x, int y, int base, int rust, double amt, int seed) {
        double n = fbm(x, y, 4, seed), r = Math.max(0, Math.min(1, (n - 1 + amt) * 7));
        int c = Tex.mix(tone(base, 0.8 + noise(x, y, 32, seed + 5) * 0.3), tone(rust, 0.6 + noise(x, y, 64, seed + 7) * 0.7), r);
        return c;
    }

    private static int corr(int x, int y, int base, int rust, double amt, int seed) {
        double wave = Math.sin(x * Math.PI / 8);
        return Tex.mul(metal(x, y, base, rust, amt + (y > 100 ? (y - 100) * 0.006 : 0), seed), 0.8 + wave * 0.32);
    }

    private static boolean rivet(int x, int y, int step) {
        int a = x % step - 5, b = y % step - 5;
        return a * a + b * b <= 4;
    }

    static void init() {
        int R = 0x7a4524;
        make("brick", 128, 128, (x, y) -> brick(x, y, 0x6e3a30, 0x4a4540, 1));
        make("brickdark", 128, 128, (x, y) -> brick(x, y, 0x3d3a44, 0x24242a, 2));
        make("facade", 128, 128, (x, y) -> {
            int c = brick(x, y, 0x6b3f38, 0x443f3e, 3);
            int wx = x - 36, wy = y - 26;
            if (wx < -5 || wx > 60 || wy < -6 || wy > 66) return c;
            if (wy > 60) return tone(0x8b8578, bevel(1, wy - 60, 9, 7) * 0.9);
            if (wx < 0 || wx > 55 || wy < 0) return tone(0x2f4a4a, 0.8 + noise(x, y, 32, 4) * 0.4);
            if (wx % 28 < 3 || wy % 30 < 3) return tone(0x3c5c5a, 0.9);
            if (wx > 28 && wy > 30) return Tex.argb(Tex.BRIGHT, 236 - wy, 168 - wy * 0.7, 74);   // someone left a light on
            return tone(0x1c2634, 0.8 + ((wx + wy) % 23 < 4 ? 0.9 : 0) + noise(x, y, 16, 8) * 0.4);
        });
        make("asphalt", 128, 128, (x, y) -> {
            double n = fbm(x, y, 8, 11), g = hash(x, y, 12);
            double crack = Math.abs(noise(x, y, 4, 13) - 0.5);
            return tone(0x4a4a52, (crack < 0.004 ? 0.6 : 0.75) + n * 0.35 + (g > 0.93 ? 0.3 : 0));
        });
        make("slabs", 128, 128, (x, y) -> tone(0x7d7a74, (x % 64 < 2 || y % 64 < 2 ? 0.45 : bevel(x % 64 - 2, y % 64 - 2, 62, 62) * 0.8) * (0.7 + fbm(x, y, 8, 21) * 0.5)));
        make("concrete", 128, 128, (x, y) -> tone(0x787870, 0.65 + fbm(x, y, 8, 31) * 0.55 - (noise(x, y * 0.25, 16, 32) > 0.7 ? 0.12 : 0)));
        make("floorwood", 128, 128, (x, y) -> plank(x, y, 0x7a4e2c, 16, 41));
        make("dock", 128, 128, (x, y) -> plank(y, x, 0x77695a, 32, 45));
        make("piles", 128, 128, (x, y) -> tone(plank(x, y, 0x5a4c3e, 32, 46) & 0xffffff, y > 24 ? 0.6 : 1));
        make("barwall", 128, 128, (x, y) -> {
            if (y > 76) {
                int px = x % 32;
                if (y < 82) return tone(0x7c4a24, y == 77 ? 1.4 : y == 81 ? 0.6 : 1);
                return tone(0x5f3518, (px < 3 ? 0.5 : px == 3 ? 1.3 : 0.8) + noise(x * 5, y * 0.6, 32, 51) * 0.4);
            }
            int dx = Math.floorMod(x + (y / 16 % 2) * 8, 16) - 8, dy = y % 16 - 8;
            boolean m = Math.abs(dx) + Math.abs(dy) < 5 && Math.abs(dx) + Math.abs(dy) > 2;
            return tone(m ? 0x9a7f3c : 0x20483f, 0.7 + fbm(x, y, 4, 52) * 0.6);
        });
        make("tile", 128, 128, (x, y) -> {
            double n = fbm(x, y, 4, 61);
            if (y > 64 && y < 72) return tone(0x2d6a72, 0.9);
            return tone(n > 0.62 ? 0x9c9a78 : 0xb8c0b8, (x % 16 == 0 || y % 16 == 0 ? 0.5 : bevel(x % 16 - 1, y % 16 - 1, 15, 15) * 0.85) * (0.75 + n * 0.35));
        });
        make("checker", 128, 128, (x, y) -> tone((x / 32 + y / 32) % 2 == 0 ? 0xa8a498 : 0x3a3036, (x % 32 == 0 || y % 32 == 0 ? 0.6 : 0.9) * (0.7 + fbm(x, y, 8, 63) * 0.5)));
        make("plaster", 128, 128, (x, y) -> tone(0x86806e, 0.65 + fbm(x, y, 4, 65) * 0.5));
        make("beams", 128, 128, (x, y) -> y % 64 < 14 ? tone(0x4e3420, (y % 64 == 0 ? 0.5 : 0.8) + noise(x * 0.5, y * 4, 32, 67) * 0.4) : tone(0x6d6450, 0.6 + fbm(x, y, 8, 68) * 0.4));
        make("sewer", 128, 128, (x, y) -> {
            int c = Tex.mul(brick(x, y, 0x565a50, 0x2c302a, 71), 0.9);
            double slime = noise(x, y * 0.3, 16, 72) * 80 + 60;
            return y > 128 - slime * 0.6 ? Tex.mix(c, 0xFF2c4c26, 0.45) : c;
        });
        make("sewerfloor", 128, 128, (x, y) -> tone(fbm(x, y, 4, 74) > 0.55 ? 0x3a4a30 : 0x54544c, (x % 64 < 2 || y % 64 < 2 ? 0.5 : 0.8) + noise(x, y, 32, 75) * 0.3));
        make("corr", 128, 128, (x, y) -> corr(x, y, 0x3f6468, R, 0.45, 81));
        make("corrred", 128, 128, (x, y) -> y % 64 < 4 ? tone(0x5a2a22, 0.8) : corr(x, y, 0x8a3a2c, 0x4a3020, 0.42, 84));
        make("hallwall", 128, 128, (x, y) -> {
            if (y > 120) return tone(0x2a2a2c, 0.9);
            if (y > 62 && y < 68) return tone(0xb09030, 0.8 + noise(x, y, 32, 92) * 0.3);
            int c = metal(x, y, y > 66 ? 0x35575a : 0x8c8a78, R, y > 66 ? 0.5 : 0.4, 91);
            if (x % 64 < 2) return Tex.mul(c, 0.5);
            if (x % 64 < 10 && y % 32 == 16 && x % 64 > 4) return Tex.mul(c, 1.4);
            return Tex.mul(c, x % 64 == 2 ? 1.25 : 1);
        });
        make("tread", 128, 128, (x, y) -> {
            int a = x % 16, b = y % 16;
            boolean l = (x / 16 + y / 16) % 2 == 0;
            boolean bar = l ? Math.abs(a - b) < 2 && a > 3 && a < 13 : Math.abs(a + b - 15) < 2 && a > 3 && a < 13;
            return Tex.mul(metal(x, y, 0x5c6066, R, 0.42, 101), bar ? 1.35 : 0.85);
        });
        make("roofing", 128, 128, (x, y) -> y % 64 < 10 ? tone(0x2e3438, y % 64 == 9 ? 0.5 : 1.1) : tone(0x3f4144, 0.6 + (x % 16 == 0 ? -0.2 : 0) + fbm(x, y, 8, 103) * 0.4));
        make("machine", 128, 128, (x, y) -> {
            int c = metal(x, y, 0x4c6a4a, R, 0.42, 111);
            if (x % 64 < 2 || y % 64 < 2) return Tex.mul(c, 0.4);
            if (rivet(x % 64, y % 64, 54)) return Tex.mul(c, 1.5);
            int gx = x - 96, gy = y - 32, d = gx * gx + gy * gy;
            if (d < 324) {
                if (d > 230) return tone(0x9a8a5a, 1);
                return Math.abs(gx + gy) < 2 && gx > -2 ? 0xFFb02818 : d > 160 && (gx % 5 == 0 || gy % 5 == 0) ? 0xFF202020 : 0xFFd8d4bc;
            }
            if (x > 10 && x < 54 && y > 14 && y < 50) return (y / 4) % 2 == 0 ? tone(0x141a14, 1) : Tex.mul(c, 1.1);
            if (y > 84 && y < 90 && x > 10 && x < 118) return (x / 6) % 2 == 0 ? Tex.argb(Tex.BRIGHT, 90, 220, 110) : 0xFF102010;
            return c;
        });
        make("belt", 128, 128, (x, y) -> x % 32 < 3 ? tone(0x14161a, 1) : tone(y < 6 || y > 121 ? 0xa08030 : 0x33363c, 0.8 + noise(x, y, 32, 121) * 0.4));
        make("hazard", 128, 128, (x, y) -> Tex.mul(metal(x, y, ((x + y) / 16 & 1) == 0 ? 0xb8921e : 0x232326, R, 0.36, 123), 0.95));
        Tex vat = make("vat", 128, 128, (x, y) -> {
            double n = fbm(x, y, 4, 131);
            return Tex.argb(Tex.BRIGHT, 90 + n * 150, 130 + n * 120, 20 + n * 30);
        });
        vat.liquid = true;
        make("slime", 128, 128, (x, y) -> { double n = fbm(x, y, 4, 135); return tone(0x3c6a34, 0.4 + n * n * 1.8); }).liquid = true;
        make("sea", 128, 128, (x, y) -> { double n = fbm(x, y, 4, 137); return tone(0x23505c, 0.35 + n * n * 1.9 + (n > 0.68 ? 0.5 : 0)); }).liquid = true;
        make("ice", 128, 128, (x, y) -> {
            double n = fbm(x, y, 4, 141), f = noise(x, y, 64, 142);
            int c = x % 64 < 2 || y % 64 < 2 ? 0x5c7888 : 0x9cc0d0;
            return tone(c, 0.55 + n * 0.6 + (f > 0.9 ? 0.3 : 0));
        });
        make("icefloor", 128, 128, (x, y) -> { double c = Math.abs(noise(x, y, 8, 144) - 0.5); return tone(0x86aabc, (c < 0.006 ? 0.95 : 0.6) + fbm(x, y, 4, 145) * 0.5); });
        make("scorchice", 64, 96, (x, y) -> { double c = Math.abs(noise(x, y, 6, 143) - 0.5); return tone(c < 0.03 ? 0x2a3a48 : 0x9cc0d0, 0.55 + fbm(x, y, 4, 141) * 0.6); });
        make("carcass", 128, 128, (x, y) -> {   // stacked boxes of frozen fish
            int bx = x % 64, by = y % 32;
            if (bx < 2 || by < 2) return tone(0x4a5a60, 0.6);
            double n = fbm(x, y, 8, 147);
            int ex = bx - 32, ey = by - 17;
            if (ex * ex / 260.0 + ey * ey / 40.0 < 1 || ex > 12 && ex < 24 && Math.abs(ey) < ex - 12) return tone(0x2f6a8a, 0.8 + n * 0.4);
            return tone(0xa9a08a, 0.6 + n * 0.5);
        });
        make("crate", 64, 64, (x, y) -> crate(x, y, 0x8c6a3c));
        make("cratetop", 64, 64, (x, y) -> { boolean e = x < 6 || y < 6 || x > 57 || y > 57; return tone(0x86653a, (e ? 1 : (x % 13 == 0 ? 0.4 : 0.75)) * (0.7 + noise(x * 2, y * 6, 32, 151) * 0.5)); });
        make("counter", 64, 64, (x, y) -> y < 6 ? tone(0x9a6a36, y == 0 ? 1.4 : 1.05) : tone(0x4c2a14, (x % 32 < 3 ? 0.6 : 1) * (0.7 + noise(x * 5, y, 32, 153) * 0.5)));
        make("felt", 64, 64, (x, y) -> x < 6 || y < 6 || x > 57 || y > 57 ? tone(0x5c3418, 1) : tone(0x1f6a48, 0.8 + hash(x, y, 155) * 0.2));
        make("carpet", 64, 64, (x, y) -> tone((x / 8 + y / 8) % 4 == 0 ? 0x6a3038 : 0x4a2430, 0.7 + hash(x, y, 157) * 0.4));
        make("officewall", 128, 128, (x, y) -> y > 100 ? tone(0x4a3420, y == 101 ? 1.4 : 0.9) : tone(x % 16 < 8 ? 0x8a8058 : 0x7c7450, 0.7 + fbm(x, y, 4, 159) * 0.45));
        make("desk", 64, 64, (x, y) -> y < 5 ? tone(0x7a4c28, 1.1) : tone(0x5a361c, (x % 32 < 2 || y % 20 < 2 ? 0.5 : 0.9) + (Math.abs(x % 32 - 16) < 4 && y % 20 == 11 ? 0.8 : 0)));
        make("truck", 128, 64, (x, y) -> {
            if (y > 44) { int a = x % 64 - 32, b = y - 56; if (a * a + b * b < 120) return tone(0x18181a, a * a + b * b < 30 ? 3 : 1.1); return tone(0x202022, 0.7); }
            return Tex.mul(metal(x, y, 0x7a8c8e, R, 0.45, 161), x % 32 == 0 || y < 2 ? 0.5 : 1);
        });
        // doors: 64 wide, 96 tall patterns, tiled
        make("dwood", 64, 96, (x, y) -> {
            boolean f = x < 6 || x > 57 || y < 6 || y > 89 || Math.abs(y - 46) < 4;
            int kx = x - 52, ky = y - 52;
            if (kx * kx + ky * ky < 9) return 0xFFc0a040;
            if (x > 14 && x < 49 && y > 12 && y < 36) return tone(0x9a7a30, 0.6 + noise(x * 3, y * 3, 16, 171) * 0.8);
            return tone(0x5e3a1e, (f ? 1.1 : 0.75) + noise(x * 6, y * 0.8, 32, 172) * 0.35);
        });
        make("dsteel", 64, 96, (x, y) -> doorSteel(x, y, 0x66706e));
        make("dbrass", 64, 112, (x, y) -> y > 48 && y < 64 ? tone(0xc8962c, y == 49 ? 1.4 : 0.9 + noise(x, y, 64, 175) * 0.2) : doorSteel(x, y % 96, 0x7a6a4a));
        make("dblue", 64, 96, (x, y) -> y > 40 && y < 56 ? tone(0x3a78d0, y == 41 ? 1.4 : 1) : doorSteel(x, y, 0x8a9ca4));
        make("gate", 64, 128, (x, y) -> {
            if (x < 3 || y < 5 || y > 122 || Math.abs(y - 64) < 3) return tone(0x6a6e70, x == 0 || y % 59 == 0 ? 0.6 : 1);
            return (x + y) % 8 == 0 || Math.floorMod(x - y, 8) == 0 ? tone(0x8c9294, 0.8) : 0;
        });
        make("glass", 64, 64, (x, y) -> x < 2 || y < 2 ? tone(0x3c5c5a, 1) : (x + y) % 40 < 5 ? Tex.argb(Tex.GLASS, 220, 240, 250) : Tex.argb(Tex.GLASS, 70, 120, 130));
        make("rail", 64, 36, (x, y) -> y < 4 || Math.abs(y - 18) < 2 || x < 4 ? tone(0xb09030, y == 0 || x == 0 ? 1.2 : 0.85) : 0);
        make("curtain", 64, 128, (x, y) -> x % 16 < 1 ? 0 : Tex.argb(Tex.GLASS, 160 - x % 16 * 5, 190 - x % 16 * 5, 190));

        // decals
        make("hole", 16, 16, (x, y) -> { double d = Math.hypot(x - 7.5, y - 7.5); return d < 2.6 ? 0xFF0a0a0a : d < 4.5 + hash(x, y, 181) * 2 ? 0xFF3a3632 : 0; });
        make("scorch", 64, 64, (x, y) -> { double d = Math.hypot(x - 31.5, y - 31.5) / 32 + (noise(x * 2, y * 2, 16, 183) - 0.5) * 0.7; return d < 0.75 && hash(x, y, 184) > d * 0.9 ? tone(0x141210, 1) : 0; });
        make("splat", 64, 64, (x, y) -> {
            double d = Math.hypot(x - 31.5, y - 24) / 30 + (noise(x * 2, y * 2, 24, 186) - 0.5) * 1.1;
            double drip = noise(x * 2, 0, 32, 187);
            return d < 0.42 || y > 24 && drip > 0.68 && y < 24 + drip * 40 && Math.abs(x - 32) < 18 ? tone(0x3c7a5c, 0.6 + hash(x, y, 188) * 0.4) : 0;
        });
        make("swoff", 32, 32, (x, y) -> sw(x, y, false));
        make("swon", 32, 32, (x, y) -> sw(x, y, true));
        sign("sbar", 160, 40, new String[]{"THE DROWNED BELL"}, 0x180c14, 0xFEff5a78, 0xFEffa040, 1);
        sign("scannery", 192, 40, new String[]{"BRINEHOLT CANNERY", "PIER 9 - SINCE 1911"}, 0x23343a, 0xFFe8d8a0, 0xFFc8a860, 1);
        sign("scold", 96, 24, new String[]{"COLD STORE"}, 0x1c3c5c, 0xFFe0f4ff, 0xFFa0d0f0, 1);
        sign("soffice", 72, 20, new String[]{"OFFICE"}, 0x3a2c18, 0xFFf0d890, 0xFFc0a050, 1);
        sign("sdanger", 96, 40, new String[]{"DANGER", "HOT BRINE"}, 0x8a1c14, 0xFFfff0d0, 0xFFffe0a0, 1);
        sign("spier", 80, 24, new String[]{"PIER 9 >"}, 0x20362a, 0xFFd8f0c0, 0xFF90c080, 1);
        sign("swork", 128, 56, new String[]{"DAYS WITHOUT", "AN ACCIDENT", "", "0"}, 0xd8d0b0, 0xFF802018, 0xFF601810, 1);
        sign("smissing", 72, 88, new String[]{"MISSING", "", "NIGHT", "SHIFT", "", "ALL OF IT"}, 0xb8ac88, 0xFF302820, 0xFF302820, 1);
        sign("smenu", 96, 72, new String[]{"TODAY", "CHOWDER", "CHOWDER", "NO CREDIT"}, 0x16201c, 0xFFd8d8c8, 0xFFb0b0a0, 1);
        make("window", 64, 64, (x, y) -> x < 4 || y < 4 || x > 59 || y > 59 || Math.abs(x - 32) < 2 ? tone(0x3c4a4a, 1) : tone(0x1a2836, 0.8 + ((x + y) % 31 < 5 ? 0.8 : 0)));
        make("pipe", 32, 128, (x, y) -> { int d = Math.abs(x - 16); return d > (y % 64 < 8 ? 14 : 10) ? 0 : Tex.mul(metal(x, y, 0x5a7068, R, 0.5, 191), 1.3 - d * 0.08 - (x > 16 ? 0.2 : 0)); });
        make("mirror", 64, 48, (x, y) -> x < 3 || y < 3 || x > 60 || y > 44 ? tone(0x8a7a50, 1) : tone(0x90a8b0, 0.7 + ((x * 2 + y) % 50 < 9 ? 0.6 : 0) + y * 0.004));
        make("bottles", 128, 64, (x, y) -> {
            if (y % 32 > 28) return tone(0x7c4a24, y % 32 == 29 ? 1.3 : 0.8);
            int b = x / 8, i = x % 8, top = 6 + (int) (hash(b, y / 32, 195) * 8), yy = y % 32;
            boolean neck = yy >= top && yy < top + 7 && i > 2 && i < 5, body = yy >= top + 7 && i > 0 && i < 7;
            int[] cs = {0x2f7a3a, 0x9a6a20, 0x7a2a22, 0x306a8a, 0xb0a888};
            return neck || body ? tone(cs[(int) (hash(b, y / 32, 196) * 4.99)], i == 2 ? 1.6 : 0.9) : tone(0x24140a, 1);
        });
        make("hull", 128, 128, (x, y) -> {
            int c = metal(x, y, 0x5a3a34, R, 0.48, 221);
            if (x % 64 < 2 || y % 32 < 1) return Tex.mul(c, 0.45);
            return Tex.mul(c, rivet(x % 64 % 16, y % 32, 24) && y % 32 < 9 ? 1.55 : 1);
        });
        make("cabin", 128, 128, (x, y) -> {
            if (y > 118) return tone(0x2a2420, 1);
            int a = x % 64 - 32, b = y - 44, d = a * a + b * b;
            if (d < 200) return d > 130 ? tone(0xb08a40, 0.8 + (a + b < 0 ? 0.4 : 0)) : tone(0x16303a, 0.8 + ((a + b) % 9 == 0 ? 0.6 : 0));
            return plank(x, y, y > 84 ? 0x5a3520 : 0xa89878, 16, 224);
        });
        make("rigwall", 128, 128, (x, y) -> {
            int c = metal(x, y, y < 24 ? 0xc09828 : 0x68706c, R, 0.45, 227);
            if (y == 24 || x % 32 == 0) return Tex.mul(c, 0.4);
            if (y > 40 && y < 104 && x % 32 > 6 && x % 32 < 26) return Tex.mul(c, y % 8 < 3 ? 0.35 : 1.15);
            return c;
        });
        make("grating", 64, 64, (x, y) -> x % 8 < 2 || y % 16 < 2 ? tone(0x80848a, 0.7 + hash(x, y, 229) * 0.3) : tone(0x141a1c, 0.8 + noise(x * 2, y * 2, 16, 230) * 0.6));
        make("temple", 128, 128, (x, y) -> {
            int row = y / 32, bx = (x + (row & 1) * 32) % 128, ix = bx % 64, iy = y % 32;
            double n = fbm(x, y, 8, 233);
            if (ix < 2 || iy < 2) return tone(0x142426, 0.8);
            if (row == 1 && iy > 7 && iy < 26 && ix > 8 && ix < 56) {   // a frieze of eyes and waves
                double w = Math.abs(iy - 16 - Math.sin(ix * 0.4) * 5), e = Math.hypot((ix - 32) * 0.6, iy - 16);
                if (e < 3) return Tex.argb(Tex.BRIGHT, 60, 220, 170);
                if (w < 1.6 || Math.abs(e - 6) < 1) return tone(0x7ab0a0, 0.9);
            }
            return tone(0x4c6c68, bevel(ix - 2, iy - 2, 62, 30) * (0.55 + n * 0.7));
        });
        make("templefloor", 128, 128, (x, y) -> {
            int a = x % 64 - 32, b = y % 64 - 32;
            double r = Math.hypot(a, b), n = fbm(x, y, 8, 236);
            return tone(Math.abs(r - 22) < 2 || Math.abs(r - 12) < 1.4 ? 0x86a898 : 0x3e5854, (x % 64 < 2 || y % 64 < 2 ? 0.5 : 0.95) * (0.6 + n * 0.6));
        });
        make("coral", 128, 128, (x, y) -> {
            double n = fbm(x, y, 8, 239), v = Math.abs(noise(x, y, 8, 241) - 0.5);
            return v < 0.018 ? tone(0x5ac0a4, 0.7 + n * 0.5) : tone(n > 0.55 ? 0x8a3a58 : 0x4a2444, 0.5 + n * 0.8);
        });
        make("flesh", 128, 128, (x, y) -> {
            double n = fbm(x, y, 4, 243), rib = Math.sin((y + n * 26) * Math.PI / 16);
            return tone(0x7a3444, 0.65 + n * 0.5 + rib * 0.22);
        });
        make("abyssfloor", 128, 128, (x, y) -> { double n = fbm(x, y, 8, 245); return n > 0.66 ? tone(0x3c8a80, 0.9) : tone(0x33304a, 0.5 + n * 0.8); });
        make("kelp", 64, 128, (x, y) -> { double w = Math.sin(y * 0.11 + x / 16) * 4; int i = Math.floorMod((int) (x + w), 16); return i > 5 && i < 11 ? tone(0x2c6a3c, i == 6 ? 1.3 : 0.8 + noise(x, y, 32, 247) * 0.3) : 0; });
        sign("sexit", 64, 20, new String[]{"WAY OUT"}, 0x143422, 0xFEa0ffb0, 0xFE50d080, 1);
        sign("sshift", 96, 40, new String[]{"NO SHOUTING", "NO SINGING"}, 0xc8c0a0, 0xFF302820, 0xFF302820, 1);
        sign("stide", 88, 40, new String[]{"HIGH WATER", "DO NOT LINGER"}, 0x1c3a5c, 0xFFe8f0ff, 0xFFb0c8f0, 1);
        sky = sky(0xFFd8703c, 0xFF6a3a5c, 0xFF12142e, 0xFFf0a060, 0xFF2c2440, true);
        ALL.put("sky", sky);
        ALL.put("skynight", sky(0xFF2c4a5c, 0xFF16243c, 0xFF070a18, 0xFF4a6474, 0xFF141c2c, true));
        ALL.put("skystorm", sky(0xFF8a9084, 0xFF4a5458, 0xFF1c2226, 0xFFb0b4a4, 0xFF2a3034, false));
        ALL.put("skydeep", sky(0xFF1c6a60, 0xFF0e3440, 0xFF04080e, 0xFF2c8a78, 0xFF0a2028, false));
    }

    private static int doorSteel(int x, int y, int base) {
        int c = metal(x, y, base, 0x7a4524, 0.42, 173);
        if (x < 2 || y < 2 || x > 61 || y > 93) return Tex.mul(c, 0.45);
        if (y > 84) return ((x + y) / 8 & 1) == 0 ? tone(0xb8921e, 0.9) : tone(0x202022, 1);
        if (rivet(x, y, 53)) return Tex.mul(c, 1.5);
        if (x > 22 && x < 42 && y > 14 && y < 26) return Tex.argb(Tex.BRIGHT, 150, 120, 50);
        return Tex.mul(c, x == 32 ? 0.45 : x == 33 ? 1.3 : 1);
    }

    private static int crate(int x, int y, int base) {
        boolean e = x < 7 || y < 7 || x > 56 || y > 56, d = Math.abs(x - y) < 5;
        double k = (e ? 1.05 : d ? 0.95 : (y % 12 == 0 ? 0.35 : 0.68)) * (0.7 + noise(x * 2, y * 7, 32, 149) * 0.5);
        if (e && (x == 6 || y == 6 || x == 57 || y == 57) || !e && Math.abs(x - y) == 5) k *= 0.55;
        return tone(base, k);
    }

    private static int sw(int x, int y, boolean on) {
        if (x < 2 || y < 2 || x > 29 || y > 29) return tone(0x404448, 0.8);
        int dx = x - 16, dy = y - (on ? 21 : 11);
        if (Math.abs(dx) < 4 && Math.abs(dy) < 6) return tone(0xc03020, dx == -3 ? 1.4 : 1);
        if (Math.abs(dx) < 6 && y > 5 && y < 27) return 0xFF141416;
        if (x > 24 && y < 8) return on ? Tex.argb(Tex.BRIGHT, 60, 255, 90) : Tex.argb(Tex.BRIGHT, 255, 50, 40);
        return tone(0x8a8e88, 0.9 + noise(x * 4, y * 4, 32, 189) * 0.2);
    }

    private static void sign(String n, int w, int h, String[] lines, int bg, int top, int bot, int k) {
        Tex t = make(n, w, h, (x, y) -> x < 2 || y < 2 || x >= w - 2 || y >= h - 2 ? tone(0x9a8a60, 0.8) : tone(bg, 0.8 + noise(x, y, 32, 201) * 0.35));
        int lh = 10 * k, y = (h - lines.length * lh) / 2 + 2;
        for (String s : lines) {
            Font.draw(t.px, w, h, (w - Font.width(s, k)) / 2, y, k, s, top, bot, false);
            y += lh;
        }
    }

    /** Dusk over the harbour: banded clouds, a low moon, cranes and chimneys on the horizon. */
    private static Tex sky(int lo, int mid, int hi, int cloudLo, int cloudHi, boolean town) {
        int w = 1024, h = 384, hz = h * 3 / 4;
        Tex t = new Tex(w, h);
        int[] roof = new int[w];
        Random r = new Random(9);
        for (int x = 0; x < w; ) {
            int len = 14 + r.nextInt(40), ht = 6 + r.nextInt(26);
            boolean chim = r.nextInt(5) == 0;
            for (int i = 0; i < len && x < w; i++, x++) roof[x] = chim && i > 4 && i < 11 ? ht + 34 : ht;
        }
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                double e = (hz - y) / (double) hz;      // 1 at zenith, 0 at horizon
                int c;
                if (e < 0) c = Tex.mul(Tex.mix(hi, lo, 0.35), 0.8 + e * 0.6);
                else {
                    c = e < 0.3 ? Tex.mix(lo, mid, e / 0.3) : Tex.mix(mid, hi, Math.min(1, (e - 0.3) / 0.6));
                    double cl = fbm(x * 0.5, y * 1.6, 4, 211);
                    if (cl > 0.5) c = Tex.mix(c, e < 0.35 ? cloudLo : cloudHi, Math.min(0.75, (cl - 0.5) * 4));
                    if (e > 0.45 && hash(x, y, 213) > 0.9988) c = 0xFFd0d0e8;
                    double m = town ? Math.hypot(x - 700, y - 130) : 999;
                    if (m < 26) c = tone(0xe8dcb8, 0.8 + noise(x * 3, y * 3, 16, 215) * 0.35);
                    else if (m < 60 && cl < 0.62) c = Tex.mix(c, 0xFFb08a80, (60 - m) / 34 * 0.35);
                    int up = hz - y;
                    if (!town) up = 9999;
                    if (up < roof[x]) {
                        c = tone(0x1a141e, 1);
                        if (x % 5 < 2 && up % 7 > 4 && up < roof[x] - 3 && hash(x / 5, up / 7, 217) > 0.75) c = 0xFFe0a040;
                    }
                    for (int cx : new int[]{180, 460, 880}) {   // harbour cranes
                        int dx = x - cx;
                        if (Math.abs(dx) < 3 && up < 92 || dx > -14 && dx < 62 && Math.abs(up - 84 - dx * 0.18) < 2 || dx == 56 && up > 48 && up < 94)
                            c = 0xFF140f18;
                    }
                }
                t.px[y * w + x] = c;
            }
        return t;
    }
}
