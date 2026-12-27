package brineholt;

import java.util.*;

/**
 * A very small solid modeller. Creatures, guns and pickups are blended ellipsoids, capsules, boxes
 * and rings; they are ray-marched once at start-up into low resolution sprites from every angle.
 * Model space: y up, +z towards the viewer at yaw 0, +x to the viewer's right.
 */
final class Sdf {
    private enum T { ELL, CAP, BOX, CYL, TOR }

    static final class Prim {
        T t;
        double x, y, z, a, b, c, r, r2, k, bound, gloss = 0.25, grain = 0.18;
        double[] m;          // world->local rotation, row major
        int rgb;
        boolean glow;

        /** Blend radius with everything added before. */
        Prim k(double v) { k = v; return this; }
        Prim gloss(double v) { gloss = v; return this; }
        Prim grain(double v) { grain = v; return this; }
        Prim glow() { glow = true; return this; }

        /** Rotation in degrees about x, then y, then z. */
        Prim rot(double ax, double ay, double az) {
            m = transpose(mul(rz(az), mul(ry(ay), rx(ax))));
            return this;
        }
    }

    final List<Prim> ps = new ArrayList<>();

    private Prim add(T t, double x, double y, double z, int rgb) {
        Prim p = new Prim();
        p.t = t; p.x = x; p.y = y; p.z = z; p.rgb = rgb;
        ps.add(p);
        return p;
    }

    Prim ball(double x, double y, double z, double r, int rgb) { return ell(x, y, z, r, r, r, rgb); }

    Prim ell(double x, double y, double z, double a, double b, double c, int rgb) {
        Prim p = add(T.ELL, x, y, z, rgb);
        p.a = a; p.b = b; p.c = c; p.bound = Math.max(a, Math.max(b, c));
        return p;
    }

    Prim cap(double x0, double y0, double z0, double x1, double y1, double z1, double r0, double r1, int rgb) {
        Prim p = add(T.CAP, x0, y0, z0, rgb);
        p.a = x1 - x0; p.b = y1 - y0; p.c = z1 - z0; p.r = r0; p.r2 = r1;
        p.bound = Math.sqrt(p.a * p.a + p.b * p.b + p.c * p.c) + Math.max(r0, r1);
        return p;
    }

    Prim box(double x, double y, double z, double hx, double hy, double hz, double round, int rgb) {
        Prim p = add(T.BOX, x, y, z, rgb);
        p.a = hx - round; p.b = hy - round; p.c = hz - round; p.r = round;
        p.bound = Math.sqrt(hx * hx + hy * hy + hz * hz);
        return p;
    }

    /** Cylinder along local y. */
    Prim cyl(double x, double y, double z, double r, double hh, int rgb) {
        Prim p = add(T.CYL, x, y, z, rgb);
        p.a = r; p.b = hh; p.bound = Math.hypot(r, hh);
        return p;
    }

    /** Ring around local y. */
    Prim tor(double x, double y, double z, double r, double thick, int rgb) {
        Prim p = add(T.TOR, x, y, z, rgb);
        p.a = r; p.b = thick; p.bound = r + thick;
        return p;
    }

    private static double[] rx(double d) { double c = Math.cos(Math.toRadians(d)), s = Math.sin(Math.toRadians(d)); return new double[]{1, 0, 0, 0, c, -s, 0, s, c}; }
    private static double[] ry(double d) { double c = Math.cos(Math.toRadians(d)), s = Math.sin(Math.toRadians(d)); return new double[]{c, 0, s, 0, 1, 0, -s, 0, c}; }
    private static double[] rz(double d) { double c = Math.cos(Math.toRadians(d)), s = Math.sin(Math.toRadians(d)); return new double[]{c, -s, 0, s, c, 0, 0, 0, 1}; }

    private static double[] mul(double[] a, double[] b) {
        double[] o = new double[9];
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) for (int k = 0; k < 3; k++) o[i * 3 + j] += a[i * 3 + k] * b[k * 3 + j];
        return o;
    }

    private static double[] transpose(double[] m) { return new double[]{m[0], m[3], m[6], m[1], m[4], m[7], m[2], m[5], m[8]}; }

    private static double dist(Prim p, double x, double y, double z) {
        x -= p.x; y -= p.y; z -= p.z;
        if (p.m != null) {
            double[] m = p.m;
            double a = m[0] * x + m[1] * y + m[2] * z, b = m[3] * x + m[4] * y + m[5] * z;
            z = m[6] * x + m[7] * y + m[8] * z; x = a; y = b;
        }
        switch (p.t) {
            case ELL -> {
                if (p.a == p.b && p.b == p.c) return Math.sqrt(x * x + y * y + z * z) - p.a;
                double u = x / p.a, v = y / p.b, w = z / p.c, k0 = Math.sqrt(u * u + v * v + w * w);
                u /= p.a; v /= p.b; w /= p.c;
                double k1 = Math.sqrt(u * u + v * v + w * w);
                return k1 < 1e-9 ? -p.bound : k0 * (k0 - 1) / k1;
            }
            case CAP -> {
                double l = p.a * p.a + p.b * p.b + p.c * p.c, h = l == 0 ? 0 : Math.max(0, Math.min(1, (x * p.a + y * p.b + z * p.c) / l));
                x -= p.a * h; y -= p.b * h; z -= p.c * h;
                return Math.sqrt(x * x + y * y + z * z) - (p.r + (p.r2 - p.r) * h);
            }
            case BOX -> {
                double a = Math.abs(x) - p.a, b = Math.abs(y) - p.b, c = Math.abs(z) - p.c;
                double oa = Math.max(a, 0), ob = Math.max(b, 0), oc = Math.max(c, 0);
                return Math.sqrt(oa * oa + ob * ob + oc * oc) + Math.min(0, Math.max(a, Math.max(b, c))) - p.r;
            }
            case CYL -> {
                double a = Math.sqrt(x * x + z * z) - p.a, b = Math.abs(y) - p.b;
                double oa = Math.max(a, 0), ob = Math.max(b, 0);
                return Math.min(0, Math.max(a, b)) + Math.sqrt(oa * oa + ob * ob);
            }
            default -> {
                double q = Math.sqrt(x * x + z * z) - p.a;
                return Math.sqrt(q * q + y * y) - p.b;
            }
        }
    }

    private double eval(double x, double y, double z) {
        double d = 1e9;
        for (Prim p : ps) {
            double dx = x - p.x, dy = y - p.y, dz = z - p.z, lim = d + p.k + p.bound;
            if (d < 1e8 && (lim < 0 || dx * dx + dy * dy + dz * dz > lim * lim)) continue;
            double e = dist(p, x, y, z);
            if (p.k > 0 && d < 1e8) {
                double h = Math.max(p.k - Math.abs(d - e), 0) / p.k;
                d = Math.min(d, e) - h * h * p.k * 0.25;
            } else d = Math.min(d, e);
        }
        return d;
    }

    /** Colour of the surface point, lit; n is the unit normal in view space. */
    private int shade(double x, double y, double z, double nx, double ny, double nz, double vx, double vy, double vz) {
        double best = 1e9;
        Prim bp = null;
        double r = 0, g = 0, b = 0, ws = 0;
        for (Prim p : ps) {
            double e = dist(p, x, y, z);
            if (e < best) { best = e; bp = p; }
            double w = p.k > 0 ? Math.exp(-Math.max(0, e) * 6 / p.k) : e < 0.03 ? 1 : 0;
            r += w * (p.rgb >> 16 & 255); g += w * (p.rgb >> 8 & 255); b += w * (p.rgb & 255); ws += w;
        }
        if (bp.k == 0 || ws < 1e-6) { r = bp.rgb >> 16 & 255; g = bp.rgb >> 8 & 255; b = bp.rgb & 255; ws = 1; }
        r /= ws; g /= ws; b /= ws;
        if (bp.glow) return Tex.argb(Tex.BRIGHT, r, g, b);
        double lx = -0.45, ly = 0.68, lz = 0.58;
        double dif = Math.max(0, nx * lx + ny * ly + nz * lz), rim = Math.pow(1 - Math.max(0, nz), 3) * Math.max(0, nx);
        double hx = lx, hy = ly, hz = lz + 1, hl = Math.sqrt(hx * hx + hy * hy + hz * hz);
        double sp = Math.pow(Math.max(0, (nx * hx + ny * hy + nz * hz) / hl), 24) * bp.gloss * 255;
        double grain = 1 + (Textures.noise(x * 9, y * 9 + z * 5, 32, 5) - 0.5) * 2 * bp.grain;
        double f = (0.30 + 0.12 * ny + 0.85 * dif) * grain * (0.75 + 0.25 * Math.max(0, nz));
        int c = Tex.argb(255, r * f + sp + rim * 50, g * f + sp + rim * 60, b * f + sp + rim * 80);
        return c & 0xFFF8F8F8 | 0xFF000000;
    }

    private int hit(double[] o, double[] d, double[] vr, double[] vu, double[] vb, double max) {
        double t = 0;
        for (int i = 0; i < 70 && t < max; i++) {
            double x = o[0] + d[0] * t, y = o[1] + d[1] * t, z = o[2] + d[2] * t, e = eval(x, y, z);
            if (e < 0.04) {
                double h = 0.08, c = eval(x, y, z), nx = eval(x + h, y, z) - c, ny = eval(x, y + h, z) - c, nz = eval(x, y, z + h) - c;
                double l = Math.sqrt(nx * nx + ny * ny + nz * nz) + 1e-9;
                nx /= l; ny /= l; nz /= l;
                return shade(x, y, z, nx * vr[0] + ny * vr[1] + nz * vr[2], nx * vu[0] + ny * vu[1] + nz * vu[2],
                        nx * vb[0] + ny * vb[1] + nz * vb[2], x, y, z);
            }
            t += e * 0.9;
        }
        return 0;
    }

    /**
     * Orthographic sprite. yaw 0 shows the front, yaw 90 the model's left side; roll tips it over
     * sideways about its feet; the frame spans x in +-wu/2 and y from y0 to y0+hu.
     */
    Tex ortho(int w, int h, double upp, double y0, double yaw, double pitch, double roll) {
        Tex t = new Tex(w, h);
        t.scale = upp;
        double[] m = mul(transpose(mul(rx(pitch), ry(-yaw))), rz(0));
        double[] un = transpose(rz(roll));
        double[] r = ap(un, ap(m, 1, 0, 0)), u = ap(un, ap(m, 0, 1, 0)), b = ap(un, ap(m, 0, 0, 1));
        double[] d = {-b[0], -b[1], -b[2]};
        for (int yy = 0; yy < h; yy++)
            for (int xx = 0; xx < w; xx++) {
                double px = (xx + 0.5 - w / 2.0) * upp, py = y0 + (h - yy - 0.5) * upp, D = 160;
                double[] o = {r[0] * px + u[0] * py + b[0] * D, r[1] * px + u[1] * py + b[1] * D, r[2] * px + u[2] * py + b[2] * D};
                t.px[yy * w + xx] = hit(o, d, r, u, b, 2 * D);
            }
        return t;
    }

    private static double[] ap(double[] m, double x, double y, double z) {
        return new double[]{m[0] * x + m[1] * y + m[2] * z, m[3] * x + m[4] * y + m[5] * z, m[6] * x + m[7] * y + m[8] * z};
    }

    private static double[] ap(double[] m, double[] v) { return ap(m, v[0], v[1], v[2]); }

    /** First-person view: eye at the origin looking down -z, model placed at (tx,ty,tz) and turned. */
    Tex persp(int w, int h, double focal, double tx, double ty, double tz, double yaw, double pitch, double roll) {
        Tex t = new Tex(w, h);
        double[] m = mul(ry(yaw), mul(rx(pitch), rz(roll))), inv = transpose(m);
        double[] o = ap(inv, -tx, -ty, -tz), r = ap(inv, 1, 0, 0), u = ap(inv, 0, 1, 0), b = ap(inv, 0, 0, 1);
        for (int yy = 0; yy < h; yy++)
            for (int xx = 0; xx < w; xx++) {
                double px = (xx + 0.5 - w / 2.0) / focal, py = (h / 2.0 - yy - 0.5) / focal, l = Math.sqrt(px * px + py * py + 1);
                t.px[yy * w + xx] = hit(o, ap(inv, px / l, py / l, -1 / l), r, u, b, 90);
            }
        return t;
    }
}
