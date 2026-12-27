package brineholt;

import java.util.*;
import java.util.stream.IntStream;

/**
 * Finishes any single-layer map unaided. It floods a distance field over the real geometry from each goal
 * (keys, levers, exit), walks downhill through it with the ordinary controls and fights on the way.
 * Args: skill god(0/1) [first last]
 */
final class Runner extends Bot {
    static final int G = 16;
    final Level lv;
    final int nx, ny, ox, oy;
    final Level.Sector[] cell;
    final boolean[] open;
    final double[] flr;

    Runner(World w, boolean god) {
        super(w, god);
        lv = w.lv;
        double x0 = 1e9, y0 = 1e9, x1 = -1e9, y1 = -1e9;
        for (Level.Sector s : lv.sectors) { x0 = Math.min(x0, s.x0); y0 = Math.min(y0, s.y0); x1 = Math.max(x1, s.x1); y1 = Math.max(y1, s.y1); }
        ox = (int) x0 - 8; oy = (int) y0 - 8;
        nx = (int) (x1 - ox) / G + 2; ny = (int) (y1 - oy) / G + 2;
        cell = new Level.Sector[nx * ny];
        open = new boolean[nx * ny];
        flr = new double[nx * ny];
        for (Level.Sector s : lv.sectors)
            for (int i = (int) (s.x0 - ox) / G; i <= (s.x1 - ox) / G; i++) for (int j = (int) (s.y0 - oy) / G; j <= (s.y1 - oy) / G; j++) {
                double x = ox + i * G, y = oy + j * G;
                if (!s.contains(x, y)) continue;
                int k = j * nx + i;
                cell[k] = s;
                flr[k] = s.floorAt(x, y);
            }
        for (int k = 0; k < cell.length; k++) if (cell[k] != null) open[k] = clear(cell[k], ox + k % nx * G, oy + k / nx * G);
    }

    /** Room for the player's shoulders: no wall, and no step too tall to climb, within reach. */
    private boolean clear(Level.Sector s, double x, double y) {
        Deque<Level.Sector> q = new ArrayDeque<>(List.of(s));
        Set<Level.Sector> seen = new HashSet<>(q);
        double f = s.floorAt(x, y);
        while (!q.isEmpty()) for (Level.Wall w : q.poll().walls) {
            if (Level.segDist(w, x, y) >= 15) continue;
            if (w.next == null || w.next.floorAt(x, y) > f + 24 && w.next.mover == null) return false;
            if (seen.add(w.next)) q.add(w.next);
        }
        return s.mover == null || s.mover.kind != Level.Mover.Kind.CRUSHER;
    }

    /** Steps to (x,y) from everywhere, honouring keys held and gates raised; secret doors only if asked. */
    int[] field(double x, double y, boolean secret) {
        int[] d = new int[cell.length];
        Arrays.fill(d, Integer.MAX_VALUE);
        PriorityQueue<long[]> q = new PriorityQueue<>(Comparator.comparingLong(a -> a[0]));
        int g = (int) Math.round((y - oy) / G) * nx + (int) Math.round((x - ox) / G);
        d[g] = 0;
        q.add(new long[]{0, g});
        while (!q.isEmpty()) {
            long[] c = q.poll();
            int k = (int) c[1];
            if (c[0] > d[k]) continue;
            for (int dj = -1; dj <= 1; dj++) for (int di = -1; di <= 1; di++) {
                int n = k + dj * nx + di;
                if (n == k || n < 0 || n >= cell.length || cell[n] == null || !open[n]) continue;
                Level.Sector a = cell[n], b = cell[k];     // walking a -> b
                if (flr[k] - flr[n] > 24 || b.mover != null && !pass(b.mover, secret)) continue;
                if (a != b && gated(a, b)) continue;
                int cost = d[k] + (di != 0 && dj != 0 ? 14 : 10) + (a.damage > 0 ? 120 : 0) + (a.wade ? 12 : 0);
                if (cost < d[n]) { d[n] = cost; q.add(new long[]{cost, n}); }
            }
        }
        return d;
    }

    private boolean pass(Level.Mover m, boolean secret) {
        if (m.kind == Level.Mover.Kind.CRUSHER || m.crack || m.quiet && !secret) return false;
        return m.key == null || w.p.keys.contains(m.key);
    }

    private boolean gated(Level.Sector a, Level.Sector b) {
        for (Level.Wall q : a.walls) if (q.next == b && q.shut()) return true;
        return false;
    }

    private int here() {
        int i = (int) Math.round((w.p.x - ox) / G), j = (int) Math.round((w.p.y - oy) / G), best = -1;
        double bd = 1e9;
        for (int dj = -2; dj <= 2; dj++) for (int di = -2; di <= 2; di++) {
            int k = (j + dj) * nx + i + di;
            if (k < 0 || k >= cell.length || cell[k] == null || !open[k]) continue;
            double q = Math.hypot(ox + (i + di) * G - w.p.x, oy + (j + dj) * G - w.p.y) + (Math.abs(flr[k] - w.p.z) > 26 ? 40 : 0);
            if (q < bd) { bd = q; best = k; }
        }
        return best;
    }

    /** Walk to a goal; true on arrival, false if the field does not reach us. */
    boolean walk(double x, double y, double tol, boolean secret, double limit) {
        int[] d = field(x, y, secret);
        int k = here();
        if (k < 0 || d[k] == Integer.MAX_VALUE) return false;
        double end = w.time + limit;
        while (Math.hypot(w.p.x - x, w.p.y - y) > tol) {
            if (w.time > end) throw new IllegalStateException(String.format("stuck at %.0f,%.0f in %s heading for %.0f,%.0f", w.p.x, w.p.y, w.p.sec, x, y));
            if (w.finished) return true;
            k = here();
            // look a few cells downhill for a smoother line
            for (int s = 0; k >= 0 && s < 3; s++) {
                int b = k;
                for (int dj = -1; dj <= 1; dj++) for (int di = -1; di <= 1; di++) { int n = k + dj * nx + di; if (n >= 0 && n < d.length && d[n] < d[b]) b = n; }
                k = b;
            }
            if (k < 0) { step(x, y, Double.NaN); continue; }
            boolean last = d[k] <= 0;
            double tx = last ? x : ox + k % nx * G, ty = last ? y : oy + k / nx * G;
            // doors open to a push in the direction of travel
            double a = Math.atan2(ty - w.p.y, tx - w.p.x);
            Level.Hit h = lv.trace(w.p.sec, w.p.x, w.p.y, w.p.z + 34, Math.cos(a), Math.sin(a), 0, 64, true);
            Level.Mover m = h.wall != null && h.wall.next != null ? h.wall.next.mover : null;
            if (m != null && m.kind == Level.Mover.Kind.DOOR && m.target == m.lo) { push(a); continue; }
            step(tx, ty, Double.NaN);
        }
        return true;
    }

    private void push(double a) {
        busy = true;
        for (int i = 0; i < 60 && Math.abs(Math.atan2(Math.sin(a - w.p.ang), Math.cos(a - w.p.ang))) > 0.05; i++) step(Double.NaN, Double.NaN, a);
        c.use = true;
        step(Double.NaN, Double.NaN, a);
        busy = false;
        for (int i = 0; i < 25; i++) step(Double.NaN, Double.NaN, a);
    }

    @Override void run() {
        Set<Object> done = new HashSet<>();
        for (int guard = 0; guard < 30 && !w.finished; guard++) {
            boolean moved = false;
            for (World.Item i : List.copyOf(w.items)) if (!moved && (i.type.equals("brass") || i.type.equals("blue")) && walk(i.x, i.y, 24, false, 120)) {
                clear(8);
                if (!w.p.keys.contains(i.type)) throw new IllegalStateException("touched the " + i.type + " key but did not get it");
                moved = true;
            }
            if (!moved) for (Level.Sector s : lv.sectors) for (Level.Wall q : s.walls) for (Level.Decal d : q.decals) {
                if (moved || d.action == null || d.on || !done.add(d)) continue;
                double u = -d.u, bx = q.ex * u, by = q.ey * u, off = (q.x1 - bx) * -q.ey + (q.y1 - by) * q.ex;   // point on the wall line at d.u
                double px = bx - q.ey * (off + 30), py = by + q.ex * (off + 30);
                if (!s.contains(px, py)) { done.remove(d); continue; }
                if (!walk(px, py, 14, false, 120)) { done.remove(d); continue; }
                push(Math.atan2(-q.ex, q.ey));
                if (!d.on) throw new IllegalStateException("lever did not move");
                for (int i = 0; i < 120; i++) step(Double.NaN, Double.NaN, Double.NaN);   // let the gate rise
                moved = true;
            }
            if (moved) continue;
            Level.Sector e = lv.sectors.stream().filter(s -> s.exit).findFirst().orElseThrow();
            if (w.exitOpen()) { if (!walk(e.cx(), e.cy(), 10, false, 150)) throw new IllegalStateException("exit cannot be reached; keys " + w.p.keys); for (int i = 0; i < 30 && !w.finished; i++) step(e.cx(), e.cy(), Double.NaN); }
            else fight(e.parent);
        }
        if (!w.finished) throw new IllegalStateException("ran out of ideas");
    }

    /** Circle the arena, detouring for supplies, until the boss is down. */
    private void fight(Level.Sector arena) {
        double end = w.time + 400;
        if (w.p.sec != arena && !walk(arena.cx() - 200, arena.cy() + 100, 60, false, 120)) throw new IllegalStateException("arena cannot be reached; keys " + w.p.keys);
        for (int i = 0; !w.exitOpen(); i++) {
            if (w.time > end) throw new IllegalStateException("boss outlasted the runner");
            double a = i * 0.9, x = arena.cx() + Math.cos(a) * (arena.x1 - arena.x0) * 0.36, y = arena.cy() + Math.sin(a) * (arena.y1 - arena.y0) * 0.36;
            for (World.Item o : w.items) if (o.sec == arena && (i % 2 == 0 ? w.p.hp < 70 && (o.type.equals("medkit") || o.type.equals("thermos")) : List.of("shells", "harpoons", "cells", "rivets").contains(o.type))) { x = o.x; y = o.y; break; }
            double until = w.time + 1.6;
            while (w.time < until && !w.exitOpen() && Math.hypot(w.p.x - x, w.p.y - y) > 22) step(x, y, Double.NaN);
        }
    }

    static String play(int l, int skill, boolean god) {
        Runner b = new Runner(Campaign.world(l, skill, null), god);
        String r;
        try { b.run(); r = "ok  "; } catch (IllegalStateException e) { r = "FAIL " + e.getMessage().split("\n")[0]; }
        return String.format("%2d %-24s %s  %ds kills %d/%d hp %.0f ammo %s warn %s", l + 1, Campaign.name(l), r, (int) b.w.time, b.w.kills, b.w.totalKills, b.w.p.hp, Arrays.toString(b.w.p.ammo), b.lv.warnings);
    }

    public static void main(String[] a) {
        Textures.init(); Sprites.init();
        int lo = a.length > 2 ? Integer.parseInt(a[2]) : 2, hi = a.length > 3 ? Integer.parseInt(a[3]) : Campaign.COUNT;
        String[] out = new String[hi + 1];
        IntStream.rangeClosed(lo, hi).parallel().forEach(l -> { try { out[l] = play(l - 1, Integer.parseInt(a[0]), a[1].equals("1")); } catch (RuntimeException e) { out[l] = l + " CRASH " + e + " " + Arrays.toString(Arrays.copyOf(e.getStackTrace(), 5)); } });
        for (int l = lo; l <= hi; l++) System.out.println(out[l]);
    }
}
