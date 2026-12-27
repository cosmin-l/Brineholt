package brineholt;

import java.util.*;
import java.util.stream.IntStream;

/**
 * Software renderer. For each screen column a ray is walked sector to sector through the portals,
 * drawing floor, ceiling and wall slices front to back into an ever narrowing vertical window.
 * Looking up and down is a y-shear, light falls off in discrete shade steps, and sprites are
 * depth-tested against what the columns left behind.
 */
final class Renderer {
    static final int W = 640, H = 346;
    static final double PLANE = 0.92;              // tan(half fov)
    static final double K = W / 2.0 / PLANE;       // focal length in pixels

    /** A camera-facing sprite queued for this frame. */
    static final class Vis {
        Tex tex;
        double x, y, z, scale, light, depth;
        boolean flip, glow;
        double r = 1, g = 1, b = 1;
    }

    final int[] fb;
    final int stride;
    private final float[] zb = new float[W * H];
    final List<Vis> vis = new ArrayList<>();

    double x, y, z, ang, pitch, time, flash;
    Level.Sector cam;
    Tex sky;

    Renderer(int[] fb, int stride) { this.fb = fb; this.stride = stride; }

    private double dirX, dirY, rx, ry, horizon;

    void render() {
        dirX = Math.cos(ang); dirY = Math.sin(ang);
        rx = dirY; ry = -dirX;
        horizon = H / 2.0 + pitch;
        for (Vis v : vis) v.depth = (v.x - x) * dirX + (v.y - y) * dirY;
        vis.removeIf(v -> v.depth < 4 || v.tex == null);
        vis.sort((a, b) -> Double.compare(b.depth, a.depth));
        int bands = 32;
        IntStream.range(0, bands).parallel().forEach(b -> {
            int x0 = W * b / bands, x1 = W * (b + 1) / bands;
            Column c = new Column();
            for (int i = x0; i < x1; i++) c.draw(i);
            for (Vis v : vis) sprite(v, x0, x1);
        });
    }

    /** Shade factor in 0..256, quantised to 32 steps like an old palette lookup. */
    private int shade(double light, double t) {
        double f = light * 1.45 * (1 - Math.min(0.88, t / 1700)) + flash * Math.max(0, 1 - t / 600);
        int q = (int) (f * 32);
        return q > 40 ? 320 : q < 1 ? 8 : q * 8;
    }

    private static int lit(int c, int s, double tr, double tg, double tb) {
        if (c >>> 24 == Tex.BRIGHT) return c;
        int r = (int) ((c >> 16 & 255) * s * tr) >> 8, g = (int) ((c >> 8 & 255) * s * tg) >> 8, b = (int) ((c & 255) * s * tb) >> 8;
        return (r > 255 ? 255 : r) << 16 | (g > 255 ? 255 : g) << 8 | (b > 255 ? 255 : b);
    }

    private final class Column {
        int sx;
        double dx, dy;
        // masked walls met on the way, painted far to near afterwards
        final Level.Wall[] mw = new Level.Wall[24];
        final double[] mt = new double[24];
        final int[] m0 = new int[24], m1 = new int[24];

        void draw(int sx) {
            this.sx = sx;
            double cx = (2 * (sx + 0.5) / W - 1) * PLANE;
            dx = dirX + rx * cx; dy = dirY + ry * cx;
            Level.Sector s = cam;
            double tin = 1e-3;
            int top = 0, bot = H, masks = 0;
            for (int guard = 0; guard < 128 && top < bot; guard++) {
                double best = 1e12;
                Level.Wall bw = null;
                for (Level.Wall w : s.walls) {
                    double wx = w.x2 - w.x1, wy = w.y2 - w.y1, den = dx * wy - dy * wx;
                    if (den <= 1e-12) continue;
                    double ax = w.x1 - x, ay = w.y1 - y, t = (ax * wy - ay * wx) / den;
                    if (t < tin - 1e-7 || t >= best) continue;
                    double u = (ax * dy - ay * dx) / den;
                    if (u < -1e-9 || u > 1 + 1e-9) continue;
                    best = t;
                    bw = w;
                }
                if (bw == null) { fill(top, bot, 0); return; }
                bw.seen = true;
                double t = Math.max(best, 1e-3), hx = x + dx * t, hy = y + dy * t;
                double fz = s.floorAt(hx, hy), cz = s.ceilAt(hx, hy);
                int yf = clamp(scr(fz, t), top, bot), yc = clamp(scr(cz, t), top, bot);
                if (yc > yf) yc = yf;
                if (s.sky) sky(top, yc);
                else plane(s, s.ceilTex, top, yc, s.ceilAt(x, y) - z, s.cgx * dx + s.cgy * dy, tin, t, 0.85, 0, 0);
                plane(s, s.floorTex, yf, bot, s.floorAt(x, y) - z, s.fgx * dx + s.fgy * dy, tin, t, 1, s.scrollX, s.scrollY);
                Level.Sector n = bw.next;
                if (n == null) {
                    wall(bw, bw.mid, yc, yf, t, hx, hy, s.ref);
                    return;
                }
                double nf = n.floorAt(hx, hy), nc = n.ceilAt(hx, hy);
                int ynf = clamp(scr(nf, t), yc, yf), ync = clamp(scr(nc, t), yc, yf);
                if (nc < cz) {
                    if (s.sky && n.sky) sky(yc, ync);
                    else if (n.mover != null && n.mover.face != null) {
                        // the part above a door's full height is wall, below it is the door leaf itself
                        int ysplit = clamp(scr(n.mover.hi, t), yc, ync);
                        wall(bw, bw.up, yc, ysplit, t, hx, hy, s.ref);
                        wall(bw, n.mover.face, ysplit, ync, t, hx, hy, nc);
                    } else wall(bw, bw.up, yc, ync, t, hx, hy, s.ref);
                } else ync = yc;
                if (nf > fz) wall(bw, bw.low, Math.max(ync, ynf), yf, t, hx, hy, nf);
                else ynf = yf;
                top = Math.max(top, ync);
                bot = Math.min(bot, ynf);
                if (bw.mask != null && masks < mw.length && top < bot) {
                    mw[masks] = bw; mt[masks] = t; m0[masks] = top; m1[masks++] = bot;
                }
                s = n;
                tin = t;
            }
            while (masks-- > 0) mask(mw[masks], mt[masks], m0[masks], m1[masks]);
        }

        private double scr(double wz, double t) { return horizon - (wz - z) / t * K; }

        private int clamp(double v, int a, int b) { return v <= a ? a : v >= b ? b : (int) Math.ceil(v - 0.5); }

        private void fill(int y0, int y1, int c) {
            for (int yy = y0; yy < y1; yy++) { fb[yy * stride + sx] = c; zb[yy * W + sx] = 1e9f; }
        }

        private void sky(int y0, int y1) {
            if (y0 >= y1) return;
            double a = Math.atan2(dy, dx) / (2 * Math.PI);
            int u = Math.floorMod((int) Math.floor(-a * sky.w * 2), sky.w);
            for (int yy = y0; yy < y1; yy++) {
                int v = (int) ((yy - horizon) * 0.75) + sky.h * 3 / 4;
                v = v < 0 ? 0 : v >= sky.h ? sky.h - 1 : v;
                fb[yy * stride + sx] = sky.px[v * sky.w + u];
                zb[yy * W + sx] = 1e9f;
            }
        }

        /** Floor or ceiling slice; h0 + slope*t is the plane height relative to the eye along this ray. */
        private void plane(Level.Sector s, Tex tx, int y0, int y1, double h0, double slope, double tin, double tout,
                           double dim, double su, double sv) {
            int mw = tx.w - 1, mh = tx.h - 1;
            double light = s.light * dim, ou = -su * time, ov = -sv * time;
            for (int yy = y0; yy < y1; yy++) {
                double t = h0 / ((horizon - yy - 0.5) / K - slope);
                if (!(t > tin)) t = tin; else if (t > tout) t = tout;
                double u = x + dx * t + ou, v = y + dy * t + ov;
                if (tx.liquid) {
                    double a = u;
                    u += Math.sin(v * 0.05 + time * 1.7) * 5;
                    v += Math.sin(a * 0.05 + time * 1.3) * 5;
                }
                int c = tx.px[((int) Math.floor(-v) & mh) * tx.w + ((int) Math.floor(u) & mw)];
                fb[yy * stride + sx] = lit(c, shade(light, t), s.tr, s.tg, s.tb);
                zb[yy * W + sx] = (float) t;
            }
        }

        private void wall(Level.Wall w, Tex tx, int y0, int y1, double t, double hx, double hy, double ref) {
            if (y0 >= y1) return;
            if (tx == sky) { sky(y0, y1); return; }
            Level.Sector s = w.sec;
            double along = w.along(hx, hy);
            int u = Math.floorMod((int) Math.floor(along), tx.w), sh = shade(s.light * w.shade, t);
            double step = t / K, wz = z + (horizon - y0 - 0.5) * step;
            for (int yy = y0; yy < y1; yy++, wz -= step) {
                int c = tx.px[Math.floorMod((int) Math.floor(ref - wz), tx.h) * tx.w + u];
                fb[yy * stride + sx] = lit(c, sh, s.tr, s.tg, s.tb);
                zb[yy * W + sx] = (float) t;
            }
            for (Level.Decal d : w.decals) {
                double du = (along - d.u) / d.w + 0.5;
                if (du < 0 || du >= 1) continue;
                Tex dt = d.on && d.texOn != null ? d.texOn : d.tex;
                int tu = (int) (du * dt.w), a = Math.max(y0, clamp(scr(d.z + d.h / 2, t), y0, y1)), b = clamp(scr(d.z - d.h / 2, t), y0, y1);
                for (int yy = a; yy < b; yy++) {
                    int tv = (int) ((d.z + d.h / 2 - (z + (horizon - yy - 0.5) * step)) / d.h * dt.h);
                    if (tv < 0 || tv >= dt.h) continue;
                    int c = dt.px[tv * dt.w + tu];
                    if (c >>> 24 != 0) fb[yy * stride + sx] = lit(c, sh, s.tr, s.tg, s.tb);
                }
            }
        }

        private void mask(Level.Wall w, double t, int y0, int y1) {
            Tex tx = w.mask;
            double hx = x + dx * t, hy = y + dy * t;
            double base = Math.max(w.sec.floorAt(hx, hy), w.next.floorAt(hx, hy)) + w.lift * tx.h;
            int u = Math.floorMod((int) Math.floor(w.along(hx, hy)), tx.w), sh = shade(w.sec.light, t);
            double step = t / K;
            for (int yy = y0; yy < y1; yy++) {
                double wz = z + (horizon - yy - 0.5) * step;
                int v = (int) Math.floor(base - wz) + tx.h;
                if (w.glass) v = Math.floorMod(v, tx.h);
                if (v < 0 || v >= tx.h) continue;
                int c = tx.px[v * tx.w + u], a = c >>> 24;
                if (a == 0) continue;
                int o = lit(c, sh, w.sec.tr, w.sec.tg, w.sec.tb), i = yy * stride + sx;
                if (a == Tex.GLASS) fb[i] = (fb[i] >> 1 & 0x7f7f7f) + (fb[i] >> 2 & 0x3f3f3f) + (o >> 2 & 0x3f3f3f);
                else { fb[i] = o; zb[yy * W + sx] = (float) t; }
            }
        }
    }

    private void sprite(Vis v, int bx0, int bx1) {
        double t = v.depth, side = (v.x - x) * rx + (v.y - y) * ry, f = K / t;
        double w = v.tex.w * v.scale * f, h = v.tex.h * v.scale * f;
        double left = W / 2.0 + side * f - w / 2, topY = horizon - (v.z - z) * f - h;
        int x0 = Math.max(bx0, (int) Math.ceil(left - 0.5)), x1 = Math.min(bx1, (int) Math.ceil(left + w - 0.5));
        int y0 = Math.max(0, (int) Math.ceil(topY - 0.5)), y1 = Math.min(H, (int) Math.ceil(topY + h - 0.5));
        if (x0 >= x1 || y0 >= y1) return;
        int sh = shade(v.light, t);
        float zt = (float) (t - 1);
        Tex tx = v.tex;
        for (int xx = x0; xx < x1; xx++) {
            int u = (int) ((xx + 0.5 - left) / w * tx.w);
            if (u < 0 || u >= tx.w) continue;
            if (v.flip) u = tx.w - 1 - u;
            for (int yy = y0; yy < y1; yy++) {
                if (zb[yy * W + xx] < zt) continue;
                int c = tx.px[Math.min(tx.h - 1, (int) ((yy + 0.5 - topY) / h * tx.h)) * tx.w + u];
                int a = c >>> 24;
                if (a == 0) continue;
                int i = yy * stride + xx;
                if (v.glow) {   // additive
                    int o = fb[i];
                    int r = Math.min(255, (o >> 16 & 255) + (c >> 16 & 255)), g = Math.min(255, (o >> 8 & 255) + (c >> 8 & 255)), b = Math.min(255, (o & 255) + (c & 255));
                    fb[i] = r << 16 | g << 8 | b;
                } else if (a == Tex.GLASS) {
                    fb[i] = (fb[i] >> 1 & 0x7f7f7f) + (lit(c, sh, v.r, v.g, v.b) >> 1 & 0x7f7f7f);
                } else fb[i] = lit(c, sh, v.r, v.g, v.b);
            }
        }
    }
}
