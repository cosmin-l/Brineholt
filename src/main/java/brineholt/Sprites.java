package brineholt;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Builds every sprite in the game from {@link Sdf} models. */
final class Sprites {
    /** Frames of one creature: walk[frame][angle], attack[frame][angle], pain[angle], die[frame]. */
    static final class Set8 {
        final Tex[][] walk = new Tex[4][8], attack = new Tex[2][8];
        final Tex[] pain = new Tex[8], die = new Tex[5];
    }

    static final Map<String, Set8> MOBS = new ConcurrentHashMap<>();
    static final Map<String, Tex> ONE = new ConcurrentHashMap<>();
    static final Tex[][] GUNS = new Tex[6][];
    static final Tex[] FACE = new Tex[5];
    static final Tex[] BOOM = new Tex[9], SPARK = new Tex[4], SMOKE = new Tex[4];

    static final AtomicInteger done = new AtomicInteger();
    static volatile int total = 1;

    static Tex get(String n) {
        Tex t = ONE.get(n);
        if (t == null) throw new IllegalArgumentException("no sprite " + n);
        return t;
    }

    interface Mob { void build(Sdf s, double phase, double attack, double limp); }

    static void init() {
        List<Runnable> jobs = new ArrayList<>();
        mob(jobs, "drudge", Sprites::drudge, 72, 72, 1.0);
        mob(jobs, "snapper", Sprites::snapper, 72, 44, 0.9);
        mob(jobs, "lampray", Sprites::lampray, 72, 64, 0.95);
        mob(jobs, "bellows", Sprites::bellows, 84, 84, 0.95);
        mob(jobs, "foreman", Sprites::foreman, 128, 108, 1.25);
        mob(jobs, "stoker", Sprites::stoker, 76, 78, 0.95);
        mob(jobs, "urchin", Sprites::urchin, 48, 44, 0.9);
        mob(jobs, "fathom", Sprites::fathom, 150, 132, 2);
        for (int g = 0; g < 6; g++) {
            int n = GunModels.FRAMES[g], gi = g;
            GUNS[g] = new Tex[n];
            for (int f = 0; f < n; f++) {
                int ff = f;
                jobs.add(() -> GUNS[gi][ff] = GunModels.view(gi, ff));
            }
        }
        for (int i = 0; i < 5; i++) { int f = i; jobs.add(() -> FACE[f] = face(f)); }
        items(jobs);
        total = jobs.size();
        jobs.parallelStream().forEach(r -> { r.run(); done.incrementAndGet(); });
        effects();
    }

    private static void mob(List<Runnable> jobs, String name, Mob m, int w, int h, double upp) {
        Set8 s = new Set8();
        MOBS.put(name, s);
        for (int a = 0; a < 8; a++) {
            int an = a;
            for (int f = 0; f < 4; f++) { int fr = f; jobs.add(() -> s.walk[fr][an] = pose(m, fr * Math.PI / 2, 0, 0, w, h, upp, an * 45, 0)); }
            for (int f = 0; f < 2; f++) { int fr = f; jobs.add(() -> s.attack[fr][an] = pose(m, 0, fr == 0 ? 0.5 : 1, 0, w, h, upp, an * 45, 0)); }
            jobs.add(() -> s.pain[an] = pose(m, 0.6, 0, 0.5, w, h, upp, an * 45, -9));
        }
        double[] roll = {-18, -42, -66, -84, -90};
        for (int f = 0; f < 5; f++) {
            int fr = f;
            jobs.add(() -> s.die[fr] = pose(m, 0.8, 0, 0.4 + fr * 0.15, w * 2, h, upp, 20, roll[fr]));
        }
    }

    private static Tex pose(Mob m, double ph, double at, double limp, int w, int h, double upp, double yaw, double roll) {
        Sdf s = new Sdf();
        m.build(s, ph, at, limp);
        Tex t = s.ortho(w, h, upp, -2, yaw, 6, roll);
        if (roll <= -20) ground(t);
        return t;
    }

    /** Settle a toppled body: lowest pixel on the bottom row, silhouette centred. */
    private static void ground(Tex t) {
        int lo = 0, x0 = t.w, x1 = 0;
        for (int y = 0; y < t.h; y++) for (int x = 0; x < t.w; x++) if (t.px[y * t.w + x] != 0) { lo = y; x0 = Math.min(x0, x); x1 = Math.max(x1, x); }
        int[] src = t.px.clone();
        int dy = t.h - 1 - lo, dx = (t.w - x0 - x1) / 2;
        for (int y = 0; y < t.h; y++) for (int x = 0; x < t.w; x++) {
            int sx = x - dx, sy = y - dy;
            t.px[y * t.w + x] = sx >= 0 && sx < t.w && sy >= 0 && sy < t.h ? src[sy * t.w + sx] : 0;
        }
    }

    // ---------------------------------------------------------------- creatures

    /** Drowned night-shift hand in an oilskin coat, cargo hook in one fist. */
    static void drudge(Sdf s, double ph, double at, double limp) {
        double sw = Math.sin(ph) * 7, co = Math.cos(ph) * 1.2;
        int oil = 0xb8892a, skin = 0x6f9080, boot = 0x24282a;
        for (int i = -1; i <= 1; i += 2) {
            double z = sw * i;
            s.cap(i * 4.6, 26, 0, i * 5, 13, z * 0.6 + 1, 4.4, 3.6, 0x3a4248).k(2);
            s.cap(i * 5, 13, z * 0.6 + 1, i * 5.2, 4, z, 3.8, 3.4, boot).k(1);
            s.ell(i * 5.4, 2.6, z + 2.6, 3.6, 2.8, 5.8, boot).gloss(0.5);
        }
        s.cap(0, 24 + co, 0, 0, 43 + co, 1.5, 10.5, 8.6, oil).k(2).gloss(0.6);
        s.tor(0, 19 + co, 0, 9.6, 1.4, 0x8a6418).k(1.5);
        s.box(0, 32 + co, 9.3, 0.9, 11, 1.4, 0.4, 0x6e4e12);
        for (int i = 0; i < 3; i++) s.ball(2, 25 + i * 7 + co, 9.8, 1, 0xc8b060).gloss(0.8);
        double hy = 54 + co - limp * 3, hz = 4 + limp * 2;
        s.ell(0, hy, hz, 6.2, 7, 6.4, skin).k(1);
        s.ell(0, hy - 5, hz + 3, 4.2, 3, 3.6, 0x587568).k(1.5);
        s.box(0, hy - 4.4, hz + 6, 2.6, 0.9, 1, 0.3, 0x101614);
        for (int i = -1; i <= 1; i += 2) s.ball(i * 2.6, hy + 0.8, hz + 5.4, 1.35, 0x90ffe8).glow();
        s.ball(5, hy - 2, hz + 1, 1.8, 0xb8b4a0); s.ball(4.3, hy - 4.4, hz + 2.6, 1.3, 0xa8a490);
        s.ell(0, hy + 4.6, hz - 1, 7.2, 4.8, 7.6, oil).k(0.6).gloss(0.6);         // sou'wester
        s.ell(0, hy + 3.2, hz - 2.6, 9.6, 1.3, 11, 0x9a7220).k(0.8);
        // arms: the right one swings the hook
        double lift = at * 26, fwd = at > 0.7 ? 17 : at * 4 - 2;
        s.cap(11, 43, 1, 14, 31, 3 - sw * 0.7, 4, 3.4, oil).k(2);
        s.cap(14, 31, 3 - sw * 0.7, 12.5, 22 - limp * 2, 8 - sw, 3.3, 2.8, oil).k(1);
        s.ball(12.5, 20 - limp * 2, 8.5 - sw, 3.1, skin).k(1);
        double ex = -15, ey = 32 + lift * 0.6, ez = 2 + fwd * 0.5 + sw * 0.7, fx = -13, fy = 24 + lift * (at > 0.7 ? 0.75 : 1.25), fz = 8 + fwd + sw;
        s.cap(-11, 43, 1, ex, ey, ez, 4, 3.4, oil).k(2);
        s.cap(ex, ey, ez, fx, fy, fz, 3.3, 2.8, oil).k(1);
        s.ball(fx, fy, fz, 3.2, skin).k(1);
        s.cap(fx - 3, fy, fz, fx + 3, fy, fz, 1.2, 1.2, 0x5a3a1c);
        s.cap(fx, fy, fz, fx, fy + 6, fz + 6, 0.9, 0.9, 0xa8b0b4).gloss(1);
        s.cap(fx, fy + 6, fz + 6, fx, fy + 3, fz + 11, 0.9, 0.8, 0xa8b0b4).gloss(1);
        s.cap(fx, fy + 3, fz + 11, fx, fy - 2, fz + 9, 0.8, 0.3, 0xc8d0d4).gloss(1);
    }

    /** Knee-high ambush fish that learned to run. */
    static void snapper(Sdf s, double ph, double at, double limp) {
        int hide = 0x2f7f86, belly = 0xa8b890, fin = 0xc8552e;
        double open = 3 + at * 6, b = Math.abs(Math.sin(ph)) * 1.4 + at * 4;
        s.ell(0, 14 + b, -4, 8.5, 7.5, 14, hide).k(3).gloss(0.7).grain(0.4);
        s.ell(0, 11 + b, 0, 7, 5.5, 11, belly).k(3);
        s.ell(0, 17 + b + open * 0.4, 9, 7.6, 4.6, 10, hide).k(3).gloss(0.7).grain(0.4);
        s.ell(0, 9 + b - open * 0.5, 9, 6.8, 2.8, 9.4, belly).k(2).rot(open * 2.2, 0, 0);
        s.ell(0, 13 + b, 11, 5.4, 1.4 + open * 0.35, 6.5, 0x7a1c24);
        for (int i = -2; i <= 2; i++) {
            double z = 17.4 - i * i * 0.9;
            s.cap(i * 2.4, 14.6 + b + open * 0.35, z, i * 2.4, 11.4 + b + open * 0.2, z + 0.4, 0.9, 0.2, 0xf4ecd0);
            s.cap(i * 2.6 + 0.8, 10 + b - open * 0.5, z - 0.6, i * 2.6 + 0.8, 13 + b - open * 0.35, z, 0.9, 0.2, 0xf4ecd0);
        }
        for (int i = -1; i <= 1; i += 2) {
            s.ball(i * 6, 20.5 + b + open * 0.4, 9, 2.5, 0xffd040).glow();
            s.ball(i * 6.9, 20.7 + b + open * 0.4, 10.6, 1.2, 0x100808);
            for (int j = -1; j <= 1; j += 2) {
                double z = j * 7 - 2, w = Math.sin(ph + (i * j > 0 ? 0 : Math.PI)) * 5 * (1 - limp);
                s.cap(i * 6, 12 + b, z, i * 12, 13, z + w * 0.5, 2.2, 1.7, hide).k(1.5);
                s.cap(i * 12, 13, z + w * 0.5, i * 12.5, 1.4, z + w, 1.7, 1.2, 0x255f66).k(0.5);
                s.ell(i * 12.8, 1.2, z + w + 1.5, 2.8, 1, 3.2, fin);
            }
        }
        s.ell(0, 23 + b, -5, 0.8, 5.5, 8, fin).k(0.8);
        s.cap(0, 14 + b, -15, Math.sin(ph) * 4, 16 + b, -25, 4, 1.6, hide).k(3);
        s.ell(Math.sin(ph) * 5, 17 + b, -29, 0.9, 7, 4.5, fin).k(1);
    }

    /** Hovering deep-water horror; the lamp is the last thing the night shift saw. */
    static void lampray(Sdf s, double ph, double at, double limp) {
        double b = Math.sin(ph) * 1.6, o = 3.5 + at * 5;
        int c = 0x5c3a74, d = 0x3a2450;
        s.ell(0, 30 + b, -2, 15, 14 + at, 15, c).k(4).gloss(0.6).grain(0.5);
        s.ell(0, 25 + b, 8, 12.5, 3 + o, 9, d).k(2);
        s.ell(0, 25 + b, 11.5, 10, 1.5 + o, 7.5, 0xc03a4a);
        for (int i = -3; i <= 3; i++) {
            double x = i * 2.9, z = 18.5 - i * i * 0.75;
            s.cap(x, 27 + b + o, z, x * 0.95, 23.5 + b + o * 0.3, z + 1, 1.1, 0.2, 0xf0e8c0);
            s.cap(x + 1, 23 + b - o, z - 1, x * 0.95 + 1, 26 + b - o * 0.4, z, 1.1, 0.2, 0xf0e8c0);
        }
        for (int i = -1; i <= 1; i += 2) {
            s.ball(i * 8.2, 37.5 + b, 8.6, 3, 0xe8f0d0);
            s.ball(i * 8.8, 37.5 + b, 11, 1.4, 0x200808);
            s.ell(i * 17, 29 + b + Math.cos(ph) * 2, -4, 7, 1.2, 6, 0x8a4a90).rot(0, 0, i * (15 + Math.sin(ph) * 28)).k(1.5);
        }
        s.cap(0, 42 + b, 2, 0, 52 + b, 9, 1.4, 1, c).k(2);
        s.cap(0, 52 + b, 9, 0, 50 + b, 17, 1, 0.7, c).k(0.5);
        s.ball(0, 48 + b, 18.5, 3.2 + at * 1.6, limp > 0.3 ? 0x506050 : at > 0.7 ? 0xffffd0 : 0xfff080).glow();
        for (int i = 0; i < 5; i++) {
            double a = i * 1.256, w = Math.sin(ph + i) * 3;
            s.cap(Math.cos(a) * 6, 19 + b, Math.sin(a) * 6 - 2, Math.cos(a) * 8 + w, 7 + b, Math.sin(a) * 8 - 5, 2.4, 0.6, d).k(2);
        }
    }

    /** Hard-hat diving suit with nobody sensible inside. */
    static void bellows(Sdf s, double ph, double at, double limp) {
        double sw = Math.sin(ph) * 6, b = Math.cos(ph * 2) * 0.8;
        int suit = 0x7a5a40, brass = 0xc89038, dark = 0x2a2624;
        for (int i = -1; i <= 1; i += 2) {
            s.cap(i * 6.5, 28 + b, 0, i * 7.5, 8, sw * i, 7, 5.6, suit).k(2);
            s.tor(i * 7.2, 15, sw * i * 0.6, 6, 1.1, dark);
            s.box(i * 7.5, 4, sw * i + 2.5, 5.6, 4, 8, 2, 0x50585c).gloss(0.6);
        }
        s.ell(0, 40 + b, 0, 15, 15, 12, suit).k(3).grain(0.3);
        s.ell(0, 51 + b, 0, 14, 5.5, 11.5, brass).k(1).gloss(0.9);
        s.tor(0, 32 + b, 0, 13.4, 1.6, dark);
        s.box(0, 32 + b, 13, 3.4, 2.6, 1.2, 0.4, brass).gloss(0.9);
        double hy = 63 + b - limp * 2;
        s.ball(0, hy, 0.5, 10, brass).gloss(1).k(0.6);
        s.tor(0, hy, 9.4, 5.2, 1.5, 0x9a6a22).rot(90, 0, 0).gloss(1);
        s.ball(0, hy, 4.6, 6, limp > 0.6 ? 0x283028 : at > 0.7 ? 0xffc050 : 0x70f0a0).glow();
        for (int i = -1; i <= 1; i++) s.cap(i * 2.6, hy - 5, 10.8, i * 2.6, hy + 5, 10.8, 0.6, 0.6, 0x7a5218);
        for (int i = -1; i <= 1; i += 2) {
            s.tor(i * 9.4, hy, 0, 3.4, 1.2, 0x9a6a22).rot(0, 0, 90).gloss(1);
            s.cyl(i * 6, 45 + b, -14, 5, 11, 0x5a7a74).gloss(0.7);
            s.cap(i * 6, 57 + b, -14, i * 4, hy + 3, -8, 1.3, 1.3, dark);
        }
        s.cap(14, 48, 0, 20, 36, 2 - sw, 5.6, 5, suit).k(2);
        s.cap(20, 36, 2 - sw, 18, 25, 8 - sw, 5, 4.2, suit).k(1);
        s.ball(18, 22, 9 - sw, 4.6, 0x50585c).k(1);
        double g = at * 8, kick = at > 0.7 ? -3 : 0;
        s.cap(-14, 48, 0, -19, 37 + g * 0.6, 3, 5.6, 5, suit).k(2);
        s.cap(-19, 37 + g * 0.6, 3, -16, 32 + g, 12 + kick, 5, 4.4, suit).k(1);
        s.cyl(-16, 33 + g, 18 + kick, 4, 10, 0x4a5052).rot(90, 0, 0).gloss(0.8);
        s.cyl(-16, 33 + g, 28 + kick, 5, 1.8, brass).rot(90, 0, 0).gloss(1);
        s.ball(-16, 33 + g, 29.6 + kick, at > 0.7 ? 5 : 2.6, at > 0.7 ? 0xffe890 : 0x181010).glow();
    }

    /** The Foreman. Middle management, mostly lobster. */
    static void foreman(Sdf s, double ph, double at, double limp) {
        int shell = 0xa8322a, pale = 0xd8a070, dark = 0x4a1418, coat = 0x26384c;
        double b = Math.sin(ph * 2) * 1.2;
        for (int i = -1; i <= 1; i += 2)
            for (int j = 0; j < 3; j++) {
                double a = Math.toRadians(-38 + j * 42), w = Math.sin(ph + j * 2 + (i > 0 ? 0 : Math.PI)) * 5;
                double kx = i * Math.cos(a) * 32, kz = Math.sin(a) * 30 + w * 0.5;
                s.cap(i * 11, 30 + b, kz * 0.3, kx, 36, kz, 4.6, 3.6, shell).k(2).gloss(0.7);
                s.cap(kx, 36, kz, kx * 1.3, 1.5 + Math.max(0, w) * 0.8, kz * 1.3 + w, 3.6, 1, dark).k(0.6).gloss(0.7);
            }
        s.ell(0, 34 + b, -4, 18, 13, 20, shell).k(3).gloss(0.8).grain(0.35);
        s.cap(0, 32 + b, -20, 0, 20 + b, -36, 11, 7, shell).k(4).gloss(0.8);
        s.ell(0, 14 + b, -42, 13, 3, 8, dark).k(2);
        s.ell(0, 62 + b, 0, 19, 22, 14, coat).k(4).grain(0.3);                 // foreman's coat, buttons straining
        s.ell(0, 62 + b, 6, 11, 19, 10, pale).k(1.5);
        for (int i = 0; i < 4; i++) s.tor(0, 50 + i * 7 + b, 7, 9.4, 1, shell).rot(12, 0, 0).k(1);
        double hy = 90 + b - limp * 5;
        s.ell(0, hy, 5, 10, 10.5, 10, shell).k(3).gloss(0.8);
        s.ell(0, hy - 5, 12, 6.5, 3 + at * 2.5, 4, 0x2a0a0c);
        for (int i = -1; i <= 1; i += 2) {
            s.cap(i * 5, hy + 3, 12, i * 7.5, hy + 8, 17, 1.8, 1.5, shell);
            s.ball(i * 7.7, hy + 8.6, 18, 3, at > 0.7 ? 0xffffff : 0xffe040).glow();
            s.cap(i * 3.5, hy - 3, 14, i * 6, hy - 11, 18, 1.9, 0.6, pale).k(1);
            s.cap(i * 4, hy + 5, 10, i * 24, hy + 13, 24 + Math.sin(ph) * 3, 0.9, 0.3, dark);
        }
        s.ell(0, hy + 9.5, 1, 11, 4.6, 11, 0xe8e0c8).k(0.5);                    // hard hat of office
        s.ell(0, hy + 7.4, 5, 12.4, 1.4, 13, 0xc8bc98).k(0.5);
        s.box(0, hy + 10.6, 11, 3, 2, 1.2, 0.3, 0xc03020);
        // crusher claw (his right) and pincer arm with ledger hook
        double up = at * 20, f = at * 12;
        s.cap(-17, 74 + b, 0, -32, 62 + up * 0.4, 8, 6, 5, coat).k(2);
        s.cap(-32, 62 + up * 0.4, 8, -33, 52 + up, 20 + f, 5.4, 6, shell).k(1.5).gloss(0.8);
        s.ell(-33, 50 + up, 30 + f, 9, 11, 14, shell).k(2).gloss(0.9).grain(0.35);
        double jaw = 6 + at * 9;
        s.cap(-33, 52 + up, 38 + f, -33, 54 + up + jaw, 54 + f, 6, 1.4, shell).k(2).gloss(0.9);
        s.cap(-33, 46 + up, 38 + f, -33, 44 + up - jaw * 0.5, 53 + f, 5, 1.2, pale).k(2).gloss(0.9);
        s.cap(17, 74 + b, 0, 31, 60, 4, 6, 4.6, coat).k(2);
        s.cap(31, 60, 4, 30, 48 + up * 0.8, 18, 4.6, 3.6, shell).k(1).gloss(0.8);
        s.cap(30, 48 + up * 0.8, 18, 30, 53 + up * 0.8, 32, 3.6, 0.9, shell).k(1).gloss(0.9);
        s.cap(30, 46 + up * 0.8, 20, 30, 42 + up * 0.8, 31, 2.8, 0.8, pale).k(1).gloss(0.9);
    }

    /** A walking boiler that used to be the man who fed it. */
    static void stoker(Sdf s, double ph, double at, double limp) {
        double sw = Math.sin(ph) * 6, b = Math.cos(ph * 2) * 0.7;
        int iron = 0x3c4044, rust = 0x8a4a28, skin = 0x9a5a48;
        for (int i = -1; i <= 1; i += 2) {
            s.cap(i * 7, 22 + b, 0, i * 8, 6, sw * i, 5.4, 4.6, 0x4a3a30).k(2);
            s.box(i * 8, 3, sw * i + 2, 5, 3, 7.4, 1.5, 0x1e2022);
        }
        s.cyl(0, 36 + b, 0, 13.5, 13, iron).gloss(0.6).grain(0.5);
        for (int i = 0; i < 3; i++) s.tor(0, 25 + i * 11 + b, 0, 13.6, 1.2, rust);
        s.box(0, 34 + b, 12.6, 7, 6.5, 1.8, 1, rust);
        s.box(0, 34 + b, 13.6, 5.4, 4.8, 1.6, 0.6, limp > 0.6 ? 0x301810 : at > 0.7 ? 0xfff0a0 : 0xff8428).glow();
        for (int i = -1; i <= 1; i++) s.cap(i * 3.4, 29 + b, 15.4, i * 3.4, 39 + b, 15.4, 0.7, 0.7, 0x181818);
        double hy = 55 + b - limp * 3;
        s.ell(0, hy, 2, 6, 6.4, 6, skin).k(2);
        s.box(0, hy - 3.4, 7, 4, 2.4, 1.6, 0.8, 0x202224);
        for (int i = -1; i <= 1; i += 2) s.ball(i * 2.5, hy + 1.2, 7, 1.4, 0xffb040).glow();
        s.cyl(-8, 58 + b, -7, 2.6, 11, 0x2a2c2e).rot(0, 0, 8);
        s.tor(-9.5, 69 + b, -7, 2.7, 0.9, rust);
        for (int i = -1; i <= 1; i += 2) {
            double f = at * 12;
            s.cap(i * 14, 45 + b, 0, i * 20, 33 + f * 0.6, 3 - sw * i, 4.6, 4.2, skin).k(2);
            s.cap(i * 20, 33 + f * 0.6, 3 - sw * i, i * 17, 26 + f, 11 + f * 0.5, 4, 3.6, skin).k(1);
            s.ball(i * 17, 25 + f, 12 + f * 0.5, 4.2, 0x202224);
        }
    }

    /** A sea mine with opinions. */
    static void urchin(Sdf s, double ph, double at, double limp) {
        double y = 14 + Math.abs(Math.sin(ph)) * 2, r = 9 + at * 2;
        s.ball(0, y, 0, r, 0x2c2440).gloss(0.7).grain(0.5);
        for (int i = 0; i < 26; i++) {
            double v = 1 - 2 * (i + 0.5) / 26, q = Math.sqrt(1 - v * v), a = i * 2.39996 + ph * 0.6, l = r + 6;
            s.cap(Math.cos(a) * q * r * 0.9, y + v * r * 0.9, Math.sin(a) * q * r * 0.9, Math.cos(a) * q * l, y + v * l, Math.sin(a) * q * l, 1.4, 0.3, i % 3 == 0 ? 0xc05a80 : 0x6a4a80);
        }
        for (int i = -1; i <= 1; i += 2) s.ball(i * 3.4, y + 2, r * 0.9, 2, at > 0.4 ? 0xffffff : 0xff5040).glow();
    }

    /** Mother Fathom: a pale bell of a body on a skirt of arms, coral crown, three eyes, one very large mouth. */
    static void fathom(Sdf s, double ph, double at, double limp) {
        int pale = 0xb0b8a4, deep = 0x34566a, coral = 0xd0604c, gum = 0x8a2440;
        double b = Math.sin(ph) * 3;
        for (int i = 0; i < 9; i++) {
            double a = i * 0.698 + 0.35, w = Math.sin(ph + i * 1.7) * 9, x = Math.cos(a), z = Math.sin(a) * 0.62;
            s.cap(x * 34, 56 + b, z * 34, x * 74 + w * 0.4, 30 + Math.cos(ph + i) * 6, z * 74, 15, 9, deep).k(8);
            s.cap(x * 74 + w * 0.4, 30 + Math.cos(ph + i) * 6, z * 74, x * 108 + w, 7, z * 92, 9, 3.5, deep).k(4);
        }
        s.ell(0, 92 + b, 0, 58, 56, 46, pale).k(14).grain(0.4);
        s.ell(0, 56 + b, 0, 66, 24, 48, deep).k(14);
        double o = 14 + at * 14;
        s.ell(0, 80 + b, 36, 40, o + 6, 18, gum).k(5);
        s.ell(0, 80 + b, 43, 33, o, 16, 0x1c0610);
        for (int i = -4; i <= 4; i++) {
            double x = i * 7.6, z = 57 - i * i * 0.9;
            s.cap(x, 80 + b + o * 1.05, z, x * 0.95, 80 + b + o * 0.2, z + 3, 3, 0.6, 0xf0e8cc);
            if (i < 4) s.cap(x + 3.8, 80 + b - o * 1.05, z, x + 3.6, 80 + b - o * 0.25, z + 3, 3, 0.6, 0xf0e8cc);
        }
        int eye = limp > 0.6 ? 0x404840 : at > 0.7 ? 0xffffff : 0x70ffc0;
        for (int i = -1; i <= 1; i++) {
            s.ell(i * 25, 122 + b + (i == 0 ? 11 : 0), 32 - Math.abs(i) * 5, 11, 9, 8, deep).k(3);
            s.ball(i * 25, 122 + b + (i == 0 ? 11 : 0), 36 - Math.abs(i) * 5, 6.4, eye).glow();
        }
        for (int i = -3; i <= 3; i++) {
            double x = i * 13, y = 140 - i * i * 2.6 + b, t = 196 - Math.abs(i) * 11 + b;
            s.cap(x, y, 0, x * 1.5, t, -4, 6, 2.4, coral).k(4).grain(0.6);
            s.cap(x * 1.25, (y + t) / 2, -2, x * 1.25 + (i < 0 ? -14 : 14), (y + t) / 2 + 20, 4, 3.4, 1.4, coral).k(2).grain(0.6);
        }
        for (int i = -1; i <= 1; i += 2) {   // two great grasping arms
            double up = at * 46;
            s.cap(i * 50, 100 + b, 6, i * 92, 104 + up * 0.6 + Math.sin(ph) * 5, 22, 13, 9, pale).k(8);
            s.cap(i * 92, 104 + up * 0.6 + Math.sin(ph) * 5, 22, i * 100, 66 + up * 1.5, 50, 9, 7, pale).k(4);
            for (int j = -1; j <= 1; j++) s.cap(i * 100, 66 + up * 1.5, 50, i * 100 + j * 12, 50 + up * 1.7, 66, 5, 1.2, coral).k(2);
        }
    }

    // ---------------------------------------------------------------- portrait

    /** Magda "Rivet" Voss: 0 fine, 1 hurt, 2 battered, 3 grinning, 4 dead. */
    static Tex face(int f) {
        Sdf s = new Sdf();
        int skin = f == 4 ? 0x9a9484 : 0xc88a62, hair = 0x8a3418;
        s.ell(0, 0, -2, 11.6, 13, 11, hair).k(2).grain(0.6);
        s.ell(0, -1, 2, 9.6, 12, 9.6, skin).k(1).grain(0.08);
        s.ell(0, -8.5, 4.5, 6, 4.6, 6, skin).k(3).grain(0.08);
        for (int i = -1; i <= 1; i += 2) {
            s.ell(i * 11, -4, -2, 3, 9, 4, hair).k(2).grain(0.6);
            s.ell(i * 3.9, 0.4, 10.4, 2.3, f == 4 ? 0.3 : f == 2 && i > 0 ? 0.6 : 1.3, 1.4, 0xf4f0e4).gloss(0.1).grain(0);
            if (f != 4) s.ball(i * 3.9 + (f == 1 ? 0.7 : 0), 0.4, 11.3, f == 2 && i > 0 ? 0.6 : 1.05, 0x1f4a3a);
            s.cap(i * 1.9, 2.9 - (f == 3 ? -0.4 : 0.6), 11, i * 6, 3.6 + (f == 1 ? -0.4 : 0.6), 9.8, 0.75, 0.5, hair);
        }
        s.cap(0, 1, 11, 0, -3.2, 12.6, 1, 1.6, skin).k(1.5).grain(0.05);
        if (f == 3) { s.ell(0.8, -7.4, 10.2, 4, 1.7, 1.4, 0xf8f4e8).rot(0, 0, 8); s.cap(-3, -8, 10.6, 5, -6, 9.6, 0.5, 0.5, 0x8a3a34); }
        else if (f == 1 || f == 2) s.ell(0, -7.6, 10.4, 2.8, 1.5, 1.2, 0x4a1418);
        else s.cap(-2.8, -7.4, 10.6, 3, -7, 10.6, 0.6, 0.5, 0x94463c);
        if (f == 1 || f == 2 || f == 4) { s.cap(-6.5, 3, 8.6, -5.6, -4, 9.2, 0.7, 0.3, 0xb01c1c); s.cap(2, -9, 10, 2.6, -13, 9, 0.6, 0.3, 0xb01c1c); }
        if (f == 2 || f == 4) { s.ell(5, -2, 8.8, 2.6, 2, 1.4, 0x6a4470); s.cap(3, 7, 9, 5.4, 1, 10, 0.7, 0.4, 0xb01c1c); }
        s.ell(0, 9.6, -1, 12, 7, 12, 0x1f7a78).k(0.6).grain(0.5);               // teal watch cap
        s.tor(0, 6.8, -1, 11, 1.7, 0x186260).k(0.5).rot(-6, 0, 0).grain(0.5);
        for (int i = -1; i <= 1; i += 2) { s.tor(i * 4.8, 9, 10.6, 3.2, 1.1, 0x3a3632).rot(78, 0, 0); s.ball(i * 4.8, 8.8, 9.4, 3, 0xe09030).gloss(1); }
        s.cap(-6, -17, -1, 6, -17, -1, 7, 7, 0xc05a24).k(1);
        return s.ortho(40, 42, 0.72, -17, f == 1 ? 14 : -8, 0, f == 4 ? 12 : 0);
    }

    // ---------------------------------------------------------------- pickups and props

    private interface M { void b(Sdf s); }

    private static void one(List<Runnable> jobs, String name, int w, int h, double upp, double yaw, double pitch, M m) {
        jobs.add(() -> { Sdf s = new Sdf(); m.b(s); ONE.put(name, s.ortho(w, h, upp, -1, yaw, pitch, 0)); });
    }

    private static void items(List<Runnable> j) {
        one(j, "sardines", 26, 14, 0.8, 25, 25, s -> { s.box(0, 3, 0, 8, 3, 5, 1.6, 0xb8bcc0).gloss(1); s.box(0, 5.9, 0, 6.5, 0.4, 3.7, 0.2, 0xd05030); s.cap(-4, 6.4, 0, 3, 6.4, 0, 0.7, 0.4, 0xf0e0a0); });
        one(j, "thermos", 18, 30, 0.8, 20, 12, s -> { s.cyl(0, 8, 0, 4.4, 8, 0x2f7a4a).gloss(0.8); s.cyl(0, 18, 0, 3.6, 2.4, 0xc0c4c4).gloss(1); s.tor(0, 4, 0, 4.4, 0.5, 0xc0c4c4); s.tor(5.4, 10, 0, 3, 0.8, 0xc0c4c4).rot(90, 0, 0); });
        one(j, "medkit", 34, 26, 0.8, 22, 20, s -> { s.box(0, 8, 0, 11, 8, 5, 1, 0xe8e4d8); s.box(0, 8, 5, 5, 1.6, 0.6, 0, 0x20805a); s.box(0, 8, 5, 1.6, 5, 0.6, 0, 0x20805a); s.tor(0, 16, 0, 3, 0.8, 0x605850).rot(90, 0, 0); });
        one(j, "vest", 34, 36, 0.8, 15, 5, s -> { s.ell(0, 13, 0, 11, 13, 6, 0x4a6470).k(2); s.ell(0, 14, 4, 8, 9, 4, 0xc89038).k(1).gloss(1); s.cap(-7, 22, 0, -5, 27, 0, 3, 2, 0x4a6470).k(1); s.cap(7, 22, 0, 5, 27, 0, 3, 2, 0x4a6470).k(1); s.ball(0, 14, 8, 1.8, 0x70f0a0).glow(); });
        one(j, "rivets", 24, 20, 0.8, 20, 18, s -> { s.box(0, 5, 0, 7, 5, 5, 0.6, 0x8a2c20); s.box(0, 5, 5, 4.6, 2.4, 0.5, 0, 0xe8d8a0); for (int i = -2; i <= 2; i++) s.cap(i * 2.4, 9, 0, i * 2.4, 11.6, (i & 1) * 2, 1.2, 1.2, 0xc0c4c8).gloss(1); });
        one(j, "shells", 24, 20, 0.8, 15, 18, s -> { for (int i = 0; i < 4; i++) { s.cyl(-6 + i * 4, 6, (i & 1) * 3, 1.8, 5, 0x2f8a5a); s.cyl(-6 + i * 4, 1.4, (i & 1) * 3, 2, 1.4, 0xd0a040).gloss(1); } });
        one(j, "cells", 22, 24, 0.8, 24, 15, s -> { s.box(0, 7, 0, 7, 7, 4.4, 1, 0x28343c); s.box(0, 8, 4.4, 4.4, 3.4, 0.4, 0.1, 0x60d0ff).glow(); s.cyl(-3.6, 15, 0, 1.4, 1.4, 0xd0a040); s.cyl(3.6, 15, 0, 1.4, 1.4, 0xc0c4c8); });
        one(j, "harpoons", 46, 14, 0.8, 78, 14, s -> { for (int i = -1; i <= 1; i++) { s.cap(i * 3, 2 + Math.abs(i), -14, i * 3, 2 + Math.abs(i), 12, 0.9, 0.9, 0xa0a8ac).gloss(0.9); s.cap(i * 3, 2 + Math.abs(i), 9, i * 3, 2 + Math.abs(i), 16, 2.4, 0.3, 0xd05028); } });
        one(j, "charges", 26, 18, 0.8, 0, 18, s -> { for (int i = -1; i <= 1; i++) { s.cyl(i * 5, 5, i == 0 ? 3 : 0, 3, 4.6, 0xa03828).gloss(0.6); s.tor(i * 5, 5, i == 0 ? 3 : 0, 3, 0.6, 0xc89038); s.ball(i * 5, 10.4, i == 0 ? 3 : 0, 1.3, 0xffb040).glow(); } });
        one(j, "charge", 14, 14, 0.9, 20, 18, s -> { s.cyl(0, 5, 0, 3.4, 4.6, 0xa03828).gloss(0.6); s.tor(0, 5, 0, 3.4, 0.7, 0xc89038); s.ball(0, 10.4, 0, 1.4, 0xffe080).glow(); });
        one(j, "brass", 28, 18, 0.7, 0, 60, s -> key(s, 0xe0a830));
        one(j, "blue", 26, 26, 0.7, 20, 30, s -> { s.tor(0, 8, 0, 7, 1.6, 0x3a80e8).rot(70, 0, 0).gloss(1); for (int i = 0; i < 3; i++) s.cap(-6 * Math.cos(i * 1.047), 8 - 6 * Math.sin(i * 1.047), 0, 6 * Math.cos(i * 1.047), 8 + 6 * Math.sin(i * 1.047), 0, 1.1, 1.1, 0x3a80e8).gloss(1); s.ball(0, 8, 0, 2.4, 0xd0d8e0).gloss(1); });
        one(j, "barrel", 34, 46, 0.9, 0, 12, s -> { s.cyl(0, 18, 0, 11.5, 18, 0xa83a22).gloss(0.6).grain(0.4); for (int i = 0; i < 3; i++) s.tor(0, 2 + i * 16, 0, 11.4, 1.1, 0x6a2418); s.box(0, 18, 11.2, 5, 5, 1, 0.2, 0xffc030).glow().rot(0, 0, 45); s.box(0, 18.6, 12, 0.9, 2.6, 0.6, 0, 0x181010); s.ball(0, 14.4, 12, 0.9, 0x181010); });
        one(j, "lamp", 26, 136, 0.9, 0, 0, s -> { s.cyl(0, 2, 0, 5, 2, 0x26302e); s.cap(0, 2, 0, 0, 100, 0, 2, 1.4, 0x2f3c3a); s.tor(0, 98, 0, 3, 1.2, 0x26302e); s.ell(0, 107, 0, 6, 8, 6, 0xffe090).glow(); s.ell(0, 115, 0, 8, 3, 8, 0x26302e); });
        one(j, "stool", 24, 34, 0.9, 0, 12, s -> { s.cyl(0, 25, 0, 7.5, 1.8, 0x8a2a2a).gloss(0.6); s.cyl(0, 12, 0, 1.3, 12, 0xa0a4a4).gloss(1); s.tor(0, 8, 0, 5, 0.7, 0xa0a4a4); s.cyl(0, 0.8, 0, 6, 0.8, 0x707474); });
        one(j, "bottle", 10, 18, 0.8, 0, 8, s -> { s.cyl(0, 4, 0, 2.4, 4, 0x2f7a3a).gloss(1); s.cap(0, 8, 0, 0, 12, 0, 1.6, 0.9, 0x2f7a3a).k(1).gloss(1); });
        one(j, "jukebox", 48, 66, 0.9, 0, 5, s -> { s.box(0, 26, 0, 17, 26, 9, 5, 0x5a2414).gloss(0.6); s.cyl(0, 42, 0, 17, 9, 0x5a2414).rot(90, 0, 0); s.tor(0, 42, 8, 13, 1.7, 0xff8a30).glow().rot(90, 0, 0); s.box(0, 20, 9, 11, 9, 0.8, 0.3, 0x2a1810); for (int i = -3; i <= 3; i++) s.box(i * 3, 20, 10, 0.7, 8, 0.4, 0, 0xc89038); for (int i = -1; i <= 1; i += 2) s.cap(i * 14, 6, 9, i * 14, 40, 9, 1.4, 1.4, i < 0 ? 0x40e0d0 : 0xff50a0).glow(); s.cyl(0, 42, 9, 8, 0.8, 0x181418).rot(90, 0, 0); });
        one(j, "toilet", 26, 38, 0.9, 25, 14, s -> { s.cyl(0, 6, 2, 4.4, 6, 0xd8dcd0).gloss(0.8); s.ell(0, 14, 3, 7.4, 5, 9, 0xd8dcd0).gloss(0.8).k(2); s.tor(0, 17.4, 4, 5.6, 1.4, 0xb8a888).gloss(0.6); s.box(0, 24, -7, 8, 7, 3.2, 1, 0xd8dcd0).gloss(0.8); s.cap(5, 29, -3.6, 7.4, 28, -3.4, 0.7, 0.7, 0xc0c4c4); });
        one(j, "fish", 30, 60, 0.9, 30, 0, s -> { s.cap(0, 52, 0, 0, 44, 0, 0.7, 0.7, 0x909498); s.ell(0, 24, 0, 6.5, 19, 4, 0x7a98a4).gloss(0.9).k(2); s.ell(0, 5, 0, 7, 4, 1, 0x4a6a78).k(2); s.ell(6, 26, 0, 3, 7, 0.8, 0x4a6a78).k(2); s.ball(3, 38, 3, 1.3, 0x101010); s.ell(0, 43, 1, 2.6, 2, 2.6, 0x4a1c1c); });
        one(j, "brew", 34, 74, 0.9, 0, 4, s -> { s.box(0, 32, 0, 13, 32, 9, 1.6, 0xb03a2a).gloss(0.5); s.box(0, 50, 9, 10, 9, 0.7, 0.3, 0xffd890).glow(); s.box(0, 26, 8.6, 6, 8, 1, 0.3, 0x141010); s.cyl(0, 22, 9, 2, 2.6, 0xe8e4d8); for (int i = 0; i < 3; i++) s.ball(9.6, 36 - i * 4, 9, 1, i == 0 ? 0x60ff80 : 0xffb040).glow(); s.box(0, 50, 9.8, 4, 3.4, 0.4, 0, 0x5a2a14); });
        one(j, "bollard", 20, 26, 0.9, 0, 12, s -> { s.cyl(0, 8, 0, 5, 8, 0x2a2e30).gloss(0.5); s.ell(0, 17, 0, 7.4, 4, 7.4, 0x3a4042).k(2).gloss(0.6); });
        one(j, "clerk", 40, 48, 0.95, 20, 8, s -> { s.cap(-6, 5, 4, -5, 14, -2, 4, 4.6, 0x3a4048).k(2); s.cap(6, 4, 12, 5, 12, -2, 3.6, 4.6, 0x3a4048).k(2); s.cap(0, 12, -3, 0, 28, -6, 8, 7, 0xb8b4a0).k(2); s.ell(2, 38, -3, 5.6, 6.6, 5.6, 0x9aa090).rot(0, 0, -20); s.box(0, 20, 3.4, 1.3, 8, 0.8, 0.2, 0x802018); s.cap(-9, 26, -4, -13, 8, 4, 3, 2.4, 0xb8b4a0).k(1); s.cap(9, 26, -4, 14, 10, 0, 3, 2.4, 0xb8b4a0).k(1); });
        one(j, "gib0", 14, 12, 0.9, 0, 0, s -> { s.ell(0, 4, 0, 4, 3, 3, 0x4a8a68).grain(0.7).k(1); s.ball(3, 5, 1, 2, 0x2f5a48).k(1); });
        one(j, "gib1", 16, 12, 0.9, 0, 0, s -> { s.cap(-4, 3, 0, 4, 5, 0, 1.2, 1.2, 0xd8d0b0); s.ball(-4.6, 3, 0, 1.8, 0xd8d0b0).k(1); s.ball(4.6, 5, 0, 2, 0x4a8a68).k(1); });
        one(j, "gib2", 14, 14, 0.9, 0, 0, s -> { s.ell(0, 5, 0, 3, 4.6, 3, 0x6f9080).grain(0.6); s.ball(0.6, 6.4, 2.4, 1, 0x90ffe8).glow(); });
        one(j, "hook", 18, 18, 0.9, 40, 0, s -> { s.cap(-5, 12, 0, 3, 12, 0, 1.1, 1.1, 0xb0b8bc).gloss(1); s.cap(3, 12, 0, 6, 7, 0, 1.1, 1, 0xb0b8bc).gloss(1); s.cap(6, 7, 0, 2, 3, 0, 1, 0.4, 0xe0e8ec).gloss(1); s.cap(-6, 9, 0, -6, 15, 0, 1.4, 1.4, 0x5a3a1c); });
        one(j, "bolt", 16, 16, 0.9, 0, 0, s -> { s.ball(0, 7, 0, 3.4, 0xffe060).glow(); });
        for (int g = 1; g < 6; g++) {
            int gi = g;
            if (g != 4) one(j, "gun" + g, 56, 26, 0.8, 78, 12, s -> GunModels.build(s, gi, 0, false));
        }
    }

    private static void key(Sdf s, int c) {
        s.tor(-6, 2, 0, 3.6, 1.1, c).gloss(1);
        s.cap(-2, 2, 0, 8, 2, 0, 1, 1, c).gloss(1);
        s.box(5, 2, 2, 0.9, 0.9, 2, 0.2, c).gloss(1);
        s.box(8, 2, 2, 0.9, 0.9, 2.6, 0.2, c).gloss(1);
    }

    // ---------------------------------------------------------------- noise effects

    private static void effects() {
        for (int f = 0; f < BOOM.length; f++) {
            double age = f / (double) (BOOM.length - 1);
            Tex t = BOOM[f] = new Tex(80, 80);
            t.scale = 1.7;
            for (int y = 0; y < 80; y++) for (int x = 0; x < 80; x++) {
                double d = Math.hypot(x - 40, y - 40) / 40, n = Textures.fbm(x * 1.6, y * 1.6 + f * 9, 8, 300 + f / 3);
                double v = (0.42 + 0.5 * Math.sqrt(age)) - d + (n - 0.5) * 1.1;
                if (v <= 0) continue;
                double heat = v * 2.2 + (1 - age) * 0.9 - age * 0.9 + (n - 0.5) * 0.8;
                t.px[y * 80 + x] = heat > 1.2 ? 0xFEfff8c8 : heat > 0.8 ? 0xFEffc840 : heat > 0.45 ? 0xFEf07020 : heat > 0.15 ? 0xFE9a2c10
                        : hash2(x, y, f) > age * 0.75 ? Tex.rgb(50 + n * 40, 42 + n * 40, 42 + n * 40) : 0;
            }
        }
        for (int f = 0; f < 4; f++) {
            Tex t = SPARK[f] = new Tex(16, 16), m = SMOKE[f] = new Tex(24, 24);
            t.scale = 0.9;
            m.scale = 0.9;
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                double a = Math.abs(x - 7.5), b = Math.abs(y - 7.5);
                if (a * b < 5 - f * 1.3 && a + b < 8 - f * 1.5) t.px[y * 16 + x] = a + b < 3 ? 0xFEffffe0 : 0xFEffb040;
            }
            for (int y = 0; y < 24; y++) for (int x = 0; x < 24; x++) {
                double d = Math.hypot(x - 11.5, y - 11.5) / 12, n = Textures.fbm(x * 5, y * 5, 8, 320 + f);
                if (d + (n - 0.5) * 0.8 < 0.45 + f * 0.13) m.px[y * 24 + x] = Tex.argb(Tex.GLASS, 120 + n * 90, 120 + n * 90, 124 + n * 90);
            }
        }
        dot("blood", 0x3f8a66); dot("debris", 0x8a7a60); dot("shard", 0xb0e0e8); dot("ember", 0xffa030); dot("arc", 0x90e0ff); dot("shell", 0xd0a040);
        Tex o = new Tex(24, 24);
        for (int y = 0; y < 24; y++) for (int x = 0; x < 24; x++) {
            double d = Math.hypot(x - 11.5, y - 11.5) / 12;
            if (d < 1) o.px[y * 24 + x] = Tex.argb(Tex.BRIGHT, 255 * (1 - d) * 1.6, 220 * (1 - d) * 1.4, 110 * (1 - d) * 1.2);
        }
        ONE.put("orb", o);
        Tex c = new Tex(24, 24);
        for (int i = 0; i < c.px.length; i++) { int p = o.px[i]; c.px[i] = p == 0 ? 0 : Tex.argb(Tex.BRIGHT, (p & 255) * 0.8, (p >> 8 & 255) * 1.1, (p >> 16 & 255)); }
        ONE.put("arcball", c);
    }

    private static double hash2(int x, int y, int s) { return Textures.hash(x, y, s + 77); }

    private static void dot(String n, int c) {
        Tex t = new Tex(4, 4);
        t.scale = 0.8;
        boolean hot = n.equals("ember") || n.equals("arc");
        for (int i = 0; i < 16; i++) if (i != 0 && i != 3 && i != 12 && i != 15) t.px[i] = Tex.argb(hot ? Tex.BRIGHT : 255, (c >> 16) * (i < 6 ? 1.2 : 0.8), (c >> 8 & 255) * (i < 6 ? 1.2 : 0.8), (c & 255) * (i < 6 ? 1.2 : 0.8));
        ONE.put(n, t);
    }
}
