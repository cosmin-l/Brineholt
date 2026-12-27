package brineholt;

import java.util.*;
import java.util.concurrent.*;
import javax.sound.sampled.*;

/** Software mixer plus a synthesiser that makes every effect and both music tracks at start-up. */
final class Audio {
    static final int RATE = 22050;
    private static final Map<String, float[]> SFX = new ConcurrentHashMap<>();
    private static final List<Voice> VOICES = new ArrayList<>();
    private static float[] music;
    private static int musicPos;
    private static String track = "";
    static volatile double sfxVol = 0.8, musicVol = 0.5;
    static volatile boolean ready, quiet;

    private static final class Voice { float[] d; double pos, rate, l, r; }

    interface Gen { double at(double t); }

    // ------------------------------------------------------------ playback

    static void start() {
        Thread t = new Thread(Audio::mix, "mixer");
        t.setDaemon(true);
        t.setPriority(Thread.MAX_PRIORITY);
        t.start();
    }

    private static void mix() {
        try {
            AudioFormat f = new AudioFormat(RATE, 16, 2, true, false);
            SourceDataLine line = AudioSystem.getSourceDataLine(f);
            line.open(f, 1400 * 4);
            line.start();
            int n = 350;
            byte[] out = new byte[n * 4];
            float[] l = new float[n], r = new float[n];
            while (true) {
                Arrays.fill(l, 0);
                Arrays.fill(r, 0);
                synchronized (VOICES) {
                    for (Iterator<Voice> it = VOICES.iterator(); it.hasNext(); ) {
                        Voice v = it.next();
                        for (int i = 0; i < n; i++) {
                            int p = (int) v.pos;
                            if (p >= v.d.length - 1) { it.remove(); break; }
                            double s = v.d[p] + (v.d[p + 1] - v.d[p]) * (v.pos - p);
                            l[i] += s * v.l; r[i] += s * v.r;
                            v.pos += v.rate;
                        }
                    }
                    if (music != null && musicVol > 0)
                        for (int i = 0; i < n; i++) {
                            double s = music[musicPos] * musicVol * (quiet ? 0.35 : 0.8);
                            // a touch of width: the right channel hears the track a few ms late
                            l[i] += s; r[i] += music[(musicPos + music.length - 160) % music.length] * musicVol * (quiet ? 0.35 : 0.8);
                            musicPos = (musicPos + 1) % music.length;
                        }
                }
                for (int i = 0; i < n; i++) {
                    int a = (int) (Math.tanh(l[i]) * 32000), b = (int) (Math.tanh(r[i]) * 32000);
                    out[i * 4] = (byte) a; out[i * 4 + 1] = (byte) (a >> 8);
                    out[i * 4 + 2] = (byte) b; out[i * 4 + 3] = (byte) (b >> 8);
                }
                line.write(out, 0, out.length);
            }
        } catch (Exception | Error e) {
            System.err.println("Sound disabled: " + e);
        }
    }

    static void play(String n, double vol, double pan, double pitch) {
        float[] d = SFX.get(n);
        if (d == null || !ready) return;
        Voice v = new Voice();
        v.d = d; v.rate = pitch;
        v.l = vol * sfxVol * Math.min(1, 1 - pan); v.r = vol * sfxVol * Math.min(1, 1 + pan);
        synchronized (VOICES) {
            if (VOICES.size() > 36) VOICES.remove(0);
            VOICES.add(v);
        }
    }

    static void ui(String n) { play(n, 0.7, 0, 1); }

    static void music(String t) {
        if (t.equals(track)) return;
        track = t;
        float[] m = SFX.get("music_" + t);
        synchronized (VOICES) { music = m; musicPos = 0; }
    }

    static boolean has(String n) { return SFX.containsKey(n); }

    static float[] data(String n) { return SFX.get(n); }

    // ------------------------------------------------------------ synthesis

    private static final Random R = new Random(5);

    private static double nz() { return ThreadLocalRandom.current().nextDouble() * 2 - 1; }

    /** Stateful one-pole low-pass. */
    private static final class Lp {
        double y;
        double f(double x, double hz) { double a = 1 - Math.exp(-2 * Math.PI * hz / RATE); return y += a * (x - y); }
    }

    /** Two-pole resonator, used for voices and clangs. */
    private static final class Res {
        double a, b;
        double f(double x, double hz, double q) {
            double w = 2 * Math.PI * hz / RATE, r = Math.exp(-w / q / 2), y = x * (1 - r) + 2 * r * Math.cos(w) * a - r * r * b;
            b = a; a = y;
            return y;
        }
    }

    private static void sfx(String n, double len, double gain, Gen g) {
        float[] d = new float[(int) (len * RATE)];
        double peak = 1e-6;
        for (int i = 0; i < d.length; i++) { d[i] = (float) g.at(i / (double) RATE); peak = Math.max(peak, Math.abs(d[i])); }
        for (int i = 0; i < d.length; i++) d[i] *= gain / peak * Math.min(1, (d.length - i) / 200.0);
        SFX.put(n, d);
    }

    private static double sin(double hz, double t) { return Math.sin(2 * Math.PI * hz * t); }
    private static double saw(double hz, double t) { double p = hz * t; return 2 * (p - Math.floor(p + 0.5)); }
    private static double sq(double hz, double t) { return sin(hz, t) > 0 ? 1 : -1; }
    private static double dec(double t, double k) { return Math.exp(-t * k); }

    /** A throat: buzzy glottal pulses with noise through two moving formants. */
    private static void voice(String n, double len, double gain, double f0, double f1, double form0, double form1, double rough) {
        Res a = new Res(), b = new Res();
        double[] ph = {0};
        sfx(n, len, gain, t -> {
            double u = t / len, f = f0 + (f1 - f0) * u;
            ph[0] += f * (1 + rough * 0.25 * nz() + 0.06 * sin(23, t)) / RATE;
            double x = (ph[0] % 1 < 0.22 ? 1 : -0.25) + nz() * rough, fm = form0 + (form1 - form0) * u;
            return (a.f(x, fm, 5) + 0.6 * b.f(x, fm * 2.6, 7)) * Math.min(1, t * 40) * Math.pow(1 - u, 0.7);
        });
    }

    private static void clang(String n, double len, double gain, double hz, double k) {
        sfx(n, len, gain, t -> (sin(hz, t) + 0.7 * sin(hz * 1.51, t) + 0.5 * sin(hz * 2.76, t) * dec(t, k) + 0.4 * sin(hz * 4.1, t) * dec(t, k * 2)) * dec(t, k) + nz() * dec(t, 90) * 0.8);
    }

    static void init() {
        Lp a = new Lp(), b = new Lp(), c = new Lp(), d = new Lp(), e = new Lp(), f = new Lp(), g = new Lp(), h = new Lp(), m = new Lp(), o = new Lp();
        sfx("rivet", 0.28, 0.8, t -> a.f(nz(), 5200) * dec(t, 38) * 1.3 + sin(150 * dec(t, 9), t) * dec(t, 20) + sin(1900, t) * dec(t, 60) * 0.3);
        sfx("scatter", 0.7, 1.15, t -> b.f(nz(), 3800 * dec(t, 5) + 300) * dec(t, 8) * 2 + sin(85 * dec(t, 4), t) * dec(t, 9) * 1.3);
        sfx("reload", 0.55, 0.5, t -> (t < 0.05 ? nz() * dec(t, 60) + sin(700, t) * dec(t, 50) : 0) + (t > 0.3 ? nz() * dec(t - 0.3, 55) + sin(480, t) * dec(t - 0.3, 40) : 0) + (t > 0.42 ? nz() * dec(t - 0.42, 70) : 0));
        sfx("arc", 0.13, 0.5, t -> (saw(118, t) * 0.6 + nz() * (sin(61, t) > 0.2 ? 0.9 : 0.1)) * (0.6 + 0.4 * sq(47, t)) * Math.min(1, t * 200));
        sfx("harpoon", 0.6, 0.95, t -> c.f(nz(), 1500 + 2500 * dec(t, 6)) * dec(t, 5) + sin(210 * dec(t, 6) + 40, t) * dec(t, 12));
        sfx("swing", 0.22, 0.45, t -> d.f(nz(), 500 + 2600 * Math.sin(Math.PI * t / 0.22)) * Math.sin(Math.PI * t / 0.22));
        clang("clank", 0.35, 0.6, 520, 16);
        clang("ping", 0.18, 0.35, 1900, 30);
        clang("gate", 1.2, 0.8, 140, 4);
        sfx("thwack", 0.2, 0.8, t -> e.f(nz(), 900) * dec(t, 26) * 2 + sin(120 * dec(t, 10), t) * dec(t, 18));
        sfx("boom", 1.5, 1.4, t -> f.f(nz(), 2400 * dec(t, 3.4) + 90) * dec(t, 2.8) * 3 + sin(62 * dec(t, 1.4), t) * dec(t, 3.4) * 1.4);
        sfx("fuse", 0.4, 0.3, t -> nz() * (0.5 + 0.5 * sin(19, t)) * dec(t, 3));
        sfx("bounce", 0.12, 0.4, t -> sin(320, t) * dec(t, 40) + nz() * dec(t, 90));
        sfx("door", 0.75, 0.5, t -> g.f(saw(52 + 30 * t, t) + nz() * 0.8, 700) * Math.min(1, t * 20) + (t > 0.62 ? nz() * dec(t - 0.62, 40) : 0));
        sfx("lift", 1.1, 0.45, t -> h.f(saw(70, t) + saw(71.4, t) + nz() * 0.3, 480) * Math.min(1, Math.min(t * 12, (1.1 - t) * 8)));
        sfx("crush", 0.5, 0.8, t -> m.f(nz(), 700) * dec(t, 9) * 2 + sin(48, t) * dec(t, 8));
        sfx("switch", 0.16, 0.6, t -> nz() * dec(t, 120) + (t > 0.07 ? sin(900, t) * dec(t - 0.07, 60) : 0));
        sfx("locked", 0.32, 0.5, t -> sq(t < 0.14 ? 130 : 98, t) * 0.5 * (t % 0.16 < 0.12 ? 1 : 0));
        double[] up = {523, 659, 784};
        sfx("item", 0.2, 0.35, t -> sq(up[Math.min(2, (int) (t / 0.05))], t) * dec(t, 9));
        sfx("ammo", 0.16, 0.45, t -> (t < 0.05 ? nz() * dec(t, 70) : 0) + (t > 0.05 ? sin(1300, t) * dec(t - 0.05, 40) + nz() * dec(t - 0.05, 90) : 0));
        double[] big = {392, 523, 622, 784, 1046};
        sfx("weapon", 0.55, 0.45, t -> (saw(big[Math.min(4, (int) (t / 0.08))], t) + sq(big[Math.min(4, (int) (t / 0.08))] / 2, t) * 0.5) * dec(t, 3));
        double[] key = {880, 1108, 1318, 1760};
        sfx("key", 0.7, 0.4, t -> sin(key[Math.min(3, (int) (t / 0.09))], t) * dec(t % 0.09 + (t > 0.36 ? t - 0.27 : 0), 6));
        double[] sec = {440, 466, 554, 659, 698, 880};
        sfx("secret", 1.4, 0.45, t -> { int i = Math.min(5, (int) (t / 0.13)); return (sin(sec[i], t) + 0.4 * sin(sec[i] * 2.01, t)) * dec(Math.max(0, t - i * 0.13), 4); });
        sfx("glass", 0.8, 0.7, t -> { double s = 0; for (int i = 0; i < 9; i++) { double q = t - i * 0.045; if (q > 0) s += sin(2100 + i * 613 % 2900, q) * dec(q, 22); } return s * 0.4 + nz() * dec(t, 14); });
        sfx("step", 0.09, 0.22, t -> o.f(nz(), 650) * dec(t, 45));
        Lp w = new Lp(), x = new Lp(), y = new Lp(), z = new Lp();
        sfx("splash", 0.4, 0.4, t -> w.f(nz(), 900 + 900 * sin(7, t)) * dec(t, 8) * Math.min(1, t * 60));
        sfx("steam", 0.6, 0.35, t -> (nz() - x.f(nz(), 1500)) * dec(t, 5));
        sfx("fizz", 0.9, 0.55, t -> y.f(nz(), 700 + 3000 * t) * Math.sin(Math.PI * t / 0.9) + sin(90 + 260 * t, t) * 0.4 * dec(t, 2));
        sfx("splat", 0.4, 0.7, t -> z.f(nz(), 1300 * dec(t, 6) + 200) * dec(t, 9) * (1 + 0.6 * sin(38, t)));
        sfx("orb", 0.4, 0.45, t -> sin(620 - 900 * t + 60 * sin(31, t), t) * dec(t, 6) + nz() * 0.15 * dec(t, 10));
        sfx("menu", 0.07, 0.35, t -> sq(330, t) * dec(t, 30));
        sfx("select", 0.25, 0.4, t -> (saw(165, t) + sq(247, t)) * dec(t, 12));
        sfx("flush", 1.8, 0.45, t -> a.f(nz(), 500 + 900 * sin(0.4, t)) * Math.sin(Math.PI * t / 1.8) * (1 + 0.4 * sin(13, t)));
        // voices
        voice("hurt", 0.28, 0.6, 260, 190, 850, 620, 0.2);
        voice("jump", 0.14, 0.3, 220, 270, 600, 700, 0.3);
        voice("die", 1.1, 0.8, 330, 110, 950, 400, 0.35);
        voice("drudge_see", 0.8, 0.7, 80, 62, 420, 650, 0.7); voice("drudge_pain", 0.3, 0.6, 105, 80, 600, 420, 0.7); voice("drudge_die", 1.0, 0.8, 95, 38, 650, 260, 0.9);
        voice("snapper_see", 0.35, 0.6, 210, 340, 900, 1500, 0.8); voice("snapper_pain", 0.18, 0.6, 380, 260, 1400, 900, 0.8); voice("snapper_die", 0.6, 0.7, 340, 90, 1500, 500, 0.9);
        voice("lampray_see", 1.0, 0.7, 52, 74, 300, 900, 0.4); voice("lampray_pain", 0.35, 0.7, 90, 60, 700, 380, 0.5); voice("lampray_die", 1.2, 0.8, 85, 26, 900, 180, 0.7);
        voice("bellows_see", 1.0, 0.8, 46, 40, 240, 330, 1.2); voice("bellows_pain", 0.4, 0.7, 60, 48, 330, 240, 1.2); voice("bellows_die", 1.4, 0.9, 58, 20, 380, 140, 1.4);
        voice("foreman_see", 1.7, 1.2, 58, 34, 320, 520, 0.9); voice("foreman_pain", 0.5, 1.0, 72, 50, 520, 330, 0.9); voice("foreman_die", 2.6, 1.3, 78, 18, 620, 130, 1.2);
        voice("stoker_see", 0.9, 0.8, 70, 95, 300, 700, 1.1); voice("stoker_pain", 0.35, 0.7, 95, 70, 560, 380, 1.1); voice("stoker_die", 1.2, 0.9, 90, 30, 700, 200, 1.3);
        voice("urchin_see", 0.25, 0.5, 420, 620, 1500, 2200, 0.5); voice("urchin_pain", 0.12, 0.5, 600, 420, 2000, 1500, 0.5); voice("urchin_die", 0.2, 0.6, 700, 300, 2300, 900, 0.6);
        voice("harbourmaster_see", 1.8, 1.2, 50, 30, 280, 420, 1.1); voice("harbourmaster_pain", 0.5, 1, 62, 44, 420, 300, 1.1); voice("harbourmaster_die", 2.6, 1.3, 66, 16, 520, 120, 1.4);
        voice("lampwick_see", 1.9, 1.2, 40, 78, 260, 1100, 0.4); voice("lampwick_pain", 0.5, 1, 88, 54, 800, 380, 0.5); voice("lampwick_die", 2.6, 1.3, 90, 18, 1100, 150, 0.8);
        voice("fathom_see", 2.6, 1.4, 30, 52, 180, 620, 0.7); voice("fathom_pain", 0.7, 1.1, 58, 36, 560, 240, 0.8); voice("fathom_die", 4, 1.5, 70, 11, 900, 90, 1.1);
        SFX.put("music_shift", compose(104, 0));
        SFX.put("music_works", compose(118, 1)); SFX.put("music_deep", compose(82, 2)); SFX.put("music_final", compose(152, 3));
        SFX.put("music_boss", compose(138, 4));
        ready = true;
    }

    /** Original score: sixteen bars over D with a flattened second, minimal in the yard, frantic on the pier. */
    private static float[] compose(double bpm, int style) {
        boolean boss = style >= 3;
        double s16 = 60 / bpm / 4;
        int steps = 16 * 16, n = (int) (steps * s16 * RATE);
        double[] mix = new double[n];
        int[] roots = boss ? new int[]{0, 0, 1, 1, 0, 0, -2, 1, 5, 5, 6, 6, 0, 0, 1, -1} : new int[]{0, 0, 0, 0, -4, -4, 1, 1, 0, 0, 3, 3, -4, -2, 1, 1};
        int[][] riffs = boss ? new int[][]{{0, -1, 0, 12, 0, 0, 10, 0, 0, 13, 0, 12, 0, 7, 6, 3}, {0, 0, 12, 0, 0, 13, 0, 0, 12, 0, 10, 0, 7, 0, 6, 7}}
                : new int[][]{{0, -1, -1, 0, -1, -1, 0, -1, 3, -1, 0, -1, -1, 1, -1, -1}, {0, -1, 0, -1, -1, 7, -1, 6, -1, -1, 3, -1, 1, -1, 0, -1}};
        int[] lead = {12, -1, 13, 12, 7, -1, 6, 3, 12, 15, 13, -1, 6, 7, 1, 0};
        if (style == 1) { roots = new int[]{0, 0, 0, 3, 0, 0, 5, 3, 0, 0, 0, 3, -2, -2, 1, 1}; riffs = new int[][]{{0, -1, 12, -1, 0, 0, -1, 10, 0, -1, 12, -1, 7, -1, 10, -1}, {0, 0, -1, 7, -1, 0, 6, -1, 0, 0, -1, 3, -1, 1, 0, -1}}; lead = new int[]{7, 6, 7, -1, 3, -1, 1, -1, 7, 10, 12, -1, 10, 7, 6, 3}; }
        if (style == 2) { roots = new int[]{0, 0, 0, 0, 1, 1, 1, 1, -4, -4, -4, -4, -5, -5, 1, 1}; riffs = new int[][]{{0, -1, -1, -1, -1, -1, 0, -1, -1, -1, -1, -1, 6, -1, -1, -1}, {0, -1, -1, 0, -1, -1, -1, -1, 1, -1, -1, -1, -1, -1, 0, -1}}; lead = new int[]{12, -1, -1, 11, -1, -1, 6, -1, 8, -1, 7, -1, -1, 1, -1, -1}; }
        if (style == 3) { roots = new int[]{0, 0, 0, 1, 0, 0, 0, -2, 3, 3, 5, 6, 0, 1, 6, 1}; riffs = new int[][]{{0, 0, 12, 0, 0, 12, 0, 13, 0, 0, 12, 0, 10, 0, 7, 0}, {0, 12, 0, 6, 0, 12, 0, 7, 0, 13, 0, 12, 10, 7, 6, 1}}; lead = new int[]{12, 13, 15, 13, 12, -1, 7, 6, 18, -1, 15, 13, 12, 7, 6, 1}; }
        Lp lp = new Lp(), snare = new Lp(), pad = new Lp();
        for (int s = 0; s < steps; s++) {
            int bar = s / 16, k = s % 16, at = (int) (s * s16 * RATE), root = roots[bar];
            int nt = riffs[bar % 4 == 3 ? 1 : 0][k];
            if (nt >= 0) {
                double hz = 36.71 * Math.pow(2, (root + nt) / 12.0) * (boss ? 1 : 1);
                int len = (int) (s16 * (boss ? 0.95 : 1.7) * RATE);
                for (int i = 0; i < len && at + i < n; i++) {
                    double t = i / (double) RATE;
                    double v = lp.f(Math.tanh((saw(hz * 2, t) + saw(hz * 2.012, t) + sq(hz, t) * 0.7) * 1.8), 280 + 1500 * dec(t, 9));
                    mix[at + i] += v * 0.34 * dec(t, 3) * Math.min(1, (len - i) / 150.0);
                }
            }
            boolean kick = boss ? k % 4 == 0 || k == 14 : k == 0 || k == 7 || k == 10, sn = k == 4 || k == 12, on = boss || bar >= 2;
            if (kick && on) for (int i = 0; i < 4500 && at + i < n; i++) { double t = i / (double) RATE; mix[at + i] += Math.sin(2 * Math.PI * (45 * t + 5 * (1 - dec(t, 30)))) * dec(t, 12) * 0.6; }
            if (sn && on) for (int i = 0; i < 4200 && at + i < n; i++) { double t = i / (double) RATE; mix[at + i] += (snare.f(nz(), 5200) * dec(t, 17) + sin(185, t) * dec(t, 26)) * 0.36; }
            if (on && (k % 2 == 0 || boss)) for (int i = 0; i < 900 && at + i < n; i++) mix[at + i] += nz() * dec(i / (double) RATE, 75) * (k % 4 == 2 ? 0.14 : 0.07);
            if (bar % 8 >= 4 && k % 2 == 0) {
                int l = lead[(bar % 2) * 8 + k / 2];
                if (l >= 0) {
                    double hz = 146.83 * Math.pow(2, (root + l) / 12.0);
                    for (int i = 0; i < s16 * 5 * RATE; i++) { double t = i / (double) RATE; mix[(at + i) % n] += (sin(hz + 3 * sin(5.3, t), t) + 0.4 * sin(hz * 2.003, t) + 0.2 * sq(hz, t)) * dec(t, 3.6) * Math.min(1, t * 90) * 0.11; }
                }
            }
            if (k == 0 && !boss) {
                double hz = 73.42 * Math.pow(2, root / 12.0);
                int len = (int) (16 * s16 * RATE);
                for (int i = 0; i < len && at + i < n; i++) { double t = i / (double) RATE, u = i / (double) len; mix[at + i] += pad.f(saw(hz, t) + saw(hz * 1.498, t) + saw(hz * 2.007, t), 260 + 240 * Math.sin(Math.PI * u)) * Math.sin(Math.PI * u) * 0.12; }
            }
        }
        float[] out = new float[n];
        for (int i = 0; i < n; i++) out[i] = (float) Math.tanh(mix[i] + (i > 6000 ? mix[i - (int) (s16 * 3 * RATE) % 6000] * 0.12 : 0));
        return out;
    }
}
