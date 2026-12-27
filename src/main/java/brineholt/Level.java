package brineholt;

import java.util.*;
import java.util.function.Function;

/**
 * Sector/wall/portal world, in the manner of mid-90s "2.5D" engines: every sector is a set of wall
 * loops with its own (optionally sloped, optionally moving) floor and ceiling. Sectors are joined by
 * portals, never by position, so rooms may freely overlap on the map as long as they are on
 * different layers. See maps/README in the project README for the text format.
 */
final class Level {

    static final class Wall {
        double x1, y1, x2, y2, len, ex, ey;
        Sector sec, next;
        Wall twin;
        Tex mid, up, low, mask;
        boolean blocks, glass, seen;
        String gate;
        /** 0 = shut, 1 = fully raised (gates only). */
        double lift, liftTo;
        double shade;
        final List<Decal> decals = new java.util.concurrent.CopyOnWriteArrayList<>();

        /** Coordinate along the wall growing to the viewer's right, aligned to the world grid. */
        double along(double x, double y) { return -(x * ex + y * ey); }

        boolean shut() { return mask != null && blocks && lift < 0.8; }
    }

    /** Wall-aligned sprite: signs, switches, bullet holes. */
    static final class Decal {
        Wall wall;
        double u, z, w, h;
        Tex tex, texOn;
        String action;
        boolean on, burn;
    }

    static final class Mover {
        enum Kind { DOOR, LIFT, CRUSHER }
        Kind kind;
        double lo, hi, target, speed = 120, wait;
        String key;
        Tex face;
        boolean stay, crack, quiet;
    }

    static final class Sector {
        int id;
        String name;
        Set<String> layers;
        final List<double[]> edges = new ArrayList<>();
        Wall[] walls;
        double floor, ceil, ref;
        double fgx, fgy, fox, foy, cgx, cgy, cox, coy;
        Tex floorTex, ceilTex, wt, lt, ut;
        boolean checkpoint, sky, wade, exit, secret, found, flicker, pulse, icy;
        double light = 0.7, baseLight = 0.7, tr = 1, tg = 1, tb = 1;
        double damage, scrollX, scrollY;
        Mover mover;
        String onEnter;
        Sector parent;
        double x0 = 1e9, y0 = 1e9, x1 = -1e9, y1 = -1e9;

        double floorAt(double x, double y) { return floor + (x - fox) * fgx + (y - foy) * fgy; }

        double ceilAt(double x, double y) { return ceil + (x - cox) * cgx + (y - coy) * cgy; }

        boolean contains(double x, double y) {
            if (x < x0 || x > x1 || y < y0 || y > y1) return false;
            boolean in = false;
            for (Wall w : walls)
                if ((w.y1 > y) != (w.y2 > y) && x < (w.x2 - w.x1) * (y - w.y1) / (w.y2 - w.y1) + w.x1) in = !in;
            return in;
        }

        double cx() { return (x0 + x1) / 2; }
        double cy() { return (y0 + y1) / 2; }
        @Override public String toString() { return name; }
    }

    record Spawn(String type, double x, double y, double z, double ang, String group, Sector sec) {}

    final List<Sector> sectors = new ArrayList<>();
    final Map<String, Sector> byName = new HashMap<>();
    final List<Spawn> spawns = new ArrayList<>();
    final Map<String, String> onTake = new HashMap<>();
    final List<String> warnings = new ArrayList<>();
    String title = "";
    double startX, startY, startAng;
    Sector startSec;

    Tex sky;
    private final Function<String, Tex> tex;

    Level(String text, Function<String, Tex> tex) {
        this.sky = tex.apply("sky");
        this.tex = n -> n.equals("sky") ? sky : tex.apply(n);
        List<String[]> late = new ArrayList<>();
        int n = 0;
        for (String raw : text.split("\n")) {
            n++;
            int c = raw.indexOf('#');
            String line = (c >= 0 ? raw.substring(0, c) : raw).trim();
            if (line.isEmpty()) continue;
            String[] t = line.split("\\s+");
            try {
                switch (t[0]) {
                    case "title" -> title = line.substring(6);
                    case "sky" -> sky = tex.apply(t[1]);
                    case "rect" -> {
                        double a = num(t[2]), b = num(t[3]), e = num(t[4]), f = num(t[5]);
                        sector(t[1], new double[]{a, b, e, b, e, f, a, f}, opts(t, 6));
                    }
                    case "poly" -> {
                        int k = 2;
                        while (k < t.length && !t[k].contains("=")) k++;
                        double[] p = new double[(k - 2) * 2];
                        for (int i = 2; i < k; i++) {
                            String[] xy = t[i].split(",");
                            p[i * 2 - 4] = num(xy[0]);
                            p[i * 2 - 3] = num(xy[1]);
                        }
                        sector(t[1], p, opts(t, k));
                    }
                    case "stairs" -> stairs(t);
                    case "pillar" -> {
                        double a = num(t[2]), b = num(t[3]), e = num(t[4]), f = num(t[5]);
                        hole(need(t[1]), new double[]{a, b, e, b, e, f, a, f}, t[6]);
                    }
                    default -> late.add(t);
                }
            } catch (RuntimeException ex) {
                throw new IllegalArgumentException("map line " + n + ": " + line + " -> " + ex, ex);
            }
        }
        link();
        for (String[] t : late) {
            try {
                late(t);
            } catch (RuntimeException ex) {
                throw new IllegalArgumentException("map: " + String.join(" ", t) + " -> " + ex, ex);
            }
        }
    }

    private static double num(String s) { return Double.parseDouble(s); }

    private static Map<String, String> opts(String[] t, int from) {
        Map<String, String> m = new HashMap<>();
        for (int i = from; i < t.length; i++) {
            int e = t[i].indexOf('=');
            m.put(e < 0 ? t[i] : t[i].substring(0, e), e < 0 ? "1" : t[i].substring(e + 1));
        }
        return m;
    }

    Sector need(String name) {
        Sector s = byName.get(name);
        if (s == null) throw new IllegalArgumentException("no sector " + name);
        return s;
    }

    private Sector sector(String name, double[] p, Map<String, String> o) {
        Sector s = new Sector();
        s.id = sectors.size();
        s.name = name;
        if (byName.put(name, s) != null) throw new IllegalArgumentException("duplicate " + name);
        sectors.add(s);
        double area = 0;
        int n = p.length / 2;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            area += p[i * 2] * p[j * 2 + 1] - p[j * 2] * p[i * 2 + 1];
        }
        Sector par = o.containsKey("in") ? need(o.get("in")) : null;
        s.parent = par;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            double[] e = area > 0 ? new double[]{p[i * 2], p[i * 2 + 1], p[j * 2], p[j * 2 + 1]}
                    : new double[]{p[j * 2], p[j * 2 + 1], p[i * 2], p[i * 2 + 1]};
            s.edges.add(e);
            if (par != null) par.edges.add(new double[]{e[2], e[3], e[0], e[1], -1});
        }
        s.layers = o.containsKey("layer") ? Set.of(o.get("layer").split(",")) : par != null ? par.layers : Set.of("0");
        s.floor = o.containsKey("f") ? num(o.get("f")) : par != null ? par.floor : 0;
        s.ceil = o.containsKey("c") ? num(o.get("c")) : par != null ? par.ceil : s.floor + 128;
        s.ref = s.floor;
        s.wt = o.containsKey("wt") ? tex.apply(o.get("wt")) : par != null ? par.wt : tex.apply("brick");
        s.lt = o.containsKey("lt") ? tex.apply(o.get("lt")) : s.wt;
        s.ut = o.containsKey("ut") ? tex.apply(o.get("ut")) : s.wt;
        s.floorTex = o.containsKey("ft") ? tex.apply(o.get("ft")) : par.floorTex;
        String ct = o.get("ct");
        s.sky = ct != null ? ct.equals("sky") : par != null && par.sky;
        s.ceilTex = ct != null ? tex.apply(ct) : par != null ? par.ceilTex : tex.apply("plaster");
        if (o.containsKey("light")) s.baseLight = num(o.get("light"));
        else if (par != null) s.baseLight = par.baseLight;
        s.light = s.baseLight;
        if (o.containsKey("tint")) {
            String[] c = o.get("tint").split(",");
            s.tr = num(c[0]); s.tg = num(c[1]); s.tb = num(c[2]);
        } else if (par != null) { s.tr = par.tr; s.tg = par.tg; s.tb = par.tb; }
        if (o.containsKey("fs")) {
            double[] g = slope(o.get("fs"));
            s.fox = g[0]; s.foy = g[1]; s.floor = s.ref = g[2]; s.fgx = g[3]; s.fgy = g[4];
        }
        if (o.containsKey("cs")) {
            double[] g = slope(o.get("cs"));
            s.cox = g[0]; s.coy = g[1]; s.ceil = g[2]; s.cgx = g[3]; s.cgy = g[4];
        }
        s.wade = o.containsKey("wade");
        s.exit = o.containsKey("exit");
        s.secret = o.containsKey("secret");
        s.flicker = o.containsKey("flicker");
        s.pulse = o.containsKey("pulse");
        s.icy = o.containsKey("icy");
        s.damage = o.containsKey("dmg") ? num(o.get("dmg")) : 0;
        if (o.containsKey("scroll")) {
            String[] c = o.get("scroll").split(",");
            s.scrollX = num(c[0]); s.scrollY = num(c[1]);
        }
        if (o.containsKey("door")) {
            Mover m = s.mover = new Mover();
            m.kind = Mover.Kind.DOOR;
            m.lo = m.target = s.ceil = s.floor;
            m.hi = num(o.get("open"));
            m.face = tex.apply(o.get("door"));
            m.key = o.get("key");
            m.stay = o.containsKey("stay");
            m.crack = o.containsKey("crack");
            m.quiet = o.containsKey("quiet");
            m.speed = 170;
        } else if (o.containsKey("lift")) {
            Mover m = s.mover = new Mover();
            String[] c = o.get("lift").split(",");
            m.kind = Mover.Kind.LIFT;
            m.lo = num(c[0]); m.hi = num(c[1]);
            m.target = s.floor;
        } else if (o.containsKey("crush")) {
            Mover m = s.mover = new Mover();
            String[] c = o.get("crush").split(",");
            m.kind = Mover.Kind.CRUSHER;
            m.lo = m.target = num(c[0]); m.hi = num(c[1]);
            m.face = tex.apply("hazard");
        }
        return s;
    }

    /** "x0,y0,z0,x1,y1,z1" -> origin, base height and gradient of the plane rising along that line. */
    private static double[] slope(String v) {
        String[] c = v.split(",");
        double x0 = num(c[0]), y0 = num(c[1]), z0 = num(c[2]), dx = num(c[3]) - x0, dy = num(c[4]) - y0;
        double g = (num(c[5]) - z0) / (dx * dx + dy * dy);
        return new double[]{x0, y0, z0, dx * g, dy * g};
    }

    private void hole(Sector s, double[] p, String wt) {
        Tex t = tex.apply(wt);
        int n = p.length / 2;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            s.edges.add(new double[]{p[j * 2], p[j * 2 + 1], p[i * 2], p[i * 2 + 1], holeTex.size()});
        }
        holeTex.add(t);
    }

    private final List<Tex> holeTex = new ArrayList<>();

    /** stairs name x0 y0 x1 y1 dir n zFrom zTo opts... (climbs or descends towards dir) */
    private void stairs(String[] t) {
        double x0 = num(t[2]), y0 = num(t[3]), x1 = num(t[4]), y1 = num(t[5]);
        char d = t[6].charAt(0);
        int n = Integer.parseInt(t[7]);
        double z0 = num(t[8]), z1 = num(t[9]);
        for (int i = 0; i < n; i++) {
            double a = (double) i / n, b = (i + 1.0) / n;
            double[] r = switch (d) {
                case 'e' -> new double[]{x0 + (x1 - x0) * a, y0, x0 + (x1 - x0) * b, y1};
                case 'w' -> new double[]{x1 - (x1 - x0) * b, y0, x1 - (x1 - x0) * a, y1};
                case 'n' -> new double[]{x0, y0 + (y1 - y0) * a, x1, y0 + (y1 - y0) * b};
                default -> new double[]{x0, y1 - (y1 - y0) * b, x1, y1 - (y1 - y0) * a};
            };
            Map<String, String> o = opts(t, 10);
            o.put("f", "" + (z0 + (z1 - z0) * (i + 1) / n));
            sector(t[1] + i, new double[]{r[0], r[1], r[2], r[1], r[2], r[3], r[0], r[3]}, o);
        }
    }

    private static boolean same(double a, double b) { return Math.abs(a - b) < 1e-6; }

    private void link() {
        // 1. split every edge at any vertex lying on it, so neighbours share identical edges
        Set<List<Double>> verts = new LinkedHashSet<>();
        for (Sector s : sectors) for (double[] e : s.edges) { verts.add(List.of(e[0], e[1])); verts.add(List.of(e[2], e[3])); }
        for (Sector s : sectors) {
            List<double[]> out = new ArrayList<>();
            for (double[] e : s.edges) {
                double dx = e[2] - e[0], dy = e[3] - e[1], l2 = dx * dx + dy * dy;
                TreeSet<Double> cuts = new TreeSet<>();
                for (List<Double> v : verts) {
                    double px = v.get(0) - e[0], py = v.get(1) - e[1], u = (px * dx + py * dy) / l2;
                    if (u > 1e-6 && u < 1 - 1e-6 && Math.abs(px * dy - py * dx) < 1e-6 * l2) cuts.add(u);
                }
                double ax = e[0], ay = e[1], tag = e.length > 4 ? e[4] : -1;
                cuts.add(1.0);
                for (double u : cuts) {
                    double bx = u == 1 ? e[2] : e[0] + dx * u, by = u == 1 ? e[3] : e[1] + dy * u;
                    // snap to the vertex that caused the cut
                    for (List<Double> v : verts) if (same(v.get(0), bx) && same(v.get(1), by)) { bx = v.get(0); by = v.get(1); break; }
                    out.add(new double[]{ax, ay, bx, by, tag});
                    ax = bx; ay = by;
                }
            }
            // 2. opposite edges inside one sector cancel: that is how "in=" children carve their parent
            for (int i = 0; i < out.size(); i++)
                for (int j = i + 1; j < out.size(); j++) {
                    double[] a = out.get(i), b = out.get(j);
                    if (same(a[0], b[2]) && same(a[1], b[3]) && same(a[2], b[0]) && same(a[3], b[1])) {
                        out.remove(j); out.remove(i); i--;
                        break;
                    }
                }
            s.walls = new Wall[out.size()];
            for (int i = 0; i < s.walls.length; i++) {
                double[] e = out.get(i);
                Wall w = s.walls[i] = new Wall();
                w.sec = s;
                w.x1 = e[0]; w.y1 = e[1]; w.x2 = e[2]; w.y2 = e[3];
                w.len = Math.hypot(w.x2 - w.x1, w.y2 - w.y1);
                w.ex = (w.x2 - w.x1) / w.len; w.ey = (w.y2 - w.y1) / w.len;
                w.mid = e[4] >= 0 ? holeTex.get((int) e[4]) : s.wt;
                w.up = s.ut; w.low = s.lt;
                w.shade = 1 - 0.18 * Math.abs(w.ey) - 0.05 * (w.ex > 0 ? 1 : 0);
                s.x0 = Math.min(s.x0, w.x1); s.x1 = Math.max(s.x1, w.x1);
                s.y0 = Math.min(s.y0, w.y1); s.y1 = Math.max(s.y1, w.y1);
            }
        }
        // 3. join matching opposite edges of sectors sharing a layer
        for (Sector s : sectors) for (Wall w : s.walls) for (Sector o : sectors) {
            if (o == s || Collections.disjoint(o.layers, s.layers)) continue;
            for (Wall v : o.walls)
                if (same(w.x1, v.x2) && same(w.y1, v.y2) && same(w.x2, v.x1) && same(w.y2, v.y1)) {
                    if (w.next != null) warnings.add("ambiguous portal " + s + ": " + w.next + " / " + o);
                    w.next = o;
                    w.twin = v;
                    // the step face of a child sector carries the child's own look (crates, counters...)
                    if (o.parent == s) w.low = o.lt;
                }
        }
    }

    private void late(String[] t) {
        switch (t[0]) {
            case "edge" -> {   // edge sector n|s|e|w texture
                for (Wall w : need(t[1]).walls) {
                    double nx = w.ey, ny = -w.ex;
                    boolean hit = switch (t[2].charAt(0)) {
                        case 'n' -> ny > 0.7; case 's' -> ny < -0.7; case 'e' -> nx > 0.7; default -> nx < -0.7;
                    };
                    if (hit) { w.mid = w.up = tex.apply(t[3]); }
                }
            }
            case "mask" -> {   // mask sectorA sectorB texture [blocks] [glass] [gate=name]
                Sector b = need(t[2]);
                Map<String, String> o = opts(t, 4);
                int hits = 0;
                for (Wall w : need(t[1]).walls) if (w.next == b) {
                    hits++;
                    for (Wall v : new Wall[]{w, w.twin}) {
                        v.mask = tex.apply(t[3]);
                        v.glass = o.containsKey("glass");
                        v.blocks = v.glass || o.containsKey("blocks");
                        v.gate = o.get("gate");
                    }
                }
                if (hits == 0) throw new IllegalArgumentException("sectors not joined");
            }
            case "decal", "switch" -> {   // decal x y z texture width height [layer=] [action=]
                Map<String, String> o = opts(t, 7);
                double x = num(t[1]), y = num(t[2]);
                Wall best = null;
                double bd = 24;
                for (Sector s : sectors) {
                    if (!s.layers.contains(o.getOrDefault("layer", "0"))) continue;
                    if (o.containsKey("on") && !s.name.equals(o.get("on"))) continue;
                    for (Wall w : s.walls) {
                        double d = segDist(w, x, y);
                        if (d < bd - 1e-6) { bd = d; best = w; }
                    }
                }
                if (best == null) throw new IllegalArgumentException("no wall here");
                // attach to every collinear piece so splits in the wall do not cut the picture
                for (Wall w : best.sec.walls)
                    if (w == best || Math.abs(w.ex - best.ex) + Math.abs(w.ey - best.ey) < 1e-6
                            && Math.abs((w.x1 - best.x1) * best.ey - (w.y1 - best.y1) * best.ex) < 1e-6) {
                        Decal d = new Decal();
                        d.wall = w; d.u = w.along(x, y); d.z = num(t[3]);
                        d.tex = tex.apply(t[4]); d.w = num(t[5]); d.h = num(t[6]);
                        d.action = o.get("action");
                        if (o.containsKey("texon")) d.texOn = tex.apply(o.get("texon"));
                        w.decals.add(d);
                    }
            }
            case "enter" -> need(t[1]).onEnter = t[2].replace('_', ' ');
            case "checkpoint" -> need(t[1]).checkpoint = true;
            case "take" -> onTake.put(t[1], t[2].replace('_', ' '));
            case "start" -> {
                startX = num(t[1]); startY = num(t[2]); startAng = Math.toRadians(num(t[3]));
                startSec = find(startX, startY, "0");
            }
            case "thing" -> {
                Map<String, String> o = opts(t, 4);
                double x = num(t[2]), y = num(t[3]);
                Sector s = find(x, y, o.getOrDefault("layer", "0"));
                if (s == null) throw new IllegalArgumentException("outside the map");
                double z = o.containsKey("z") ? num(o.get("z")) : s.floorAt(x, y);
                spawns.add(new Spawn(t[1], x, y, z, Math.toRadians(num(o.getOrDefault("a", "0"))), o.get("g"), s));
            }
            default -> throw new IllegalArgumentException("unknown directive");
        }
    }

    Sector find(double x, double y, String layer) {
        for (Sector s : sectors) if (s.layers.contains(layer) && s.contains(x, y)) return s;
        return null;
    }

    static double segDist(Wall w, double x, double y) {
        double u = Math.max(0, Math.min(w.len, (x - w.x1) * w.ex + (y - w.y1) * w.ey));
        return Math.hypot(x - w.x1 - w.ex * u, y - w.y1 - w.ey * u);
    }

    /** Sector containing (x,y), looked for outward through portals from a known one; null if unreachable. */
    Sector locate(Sector from, double x, double y, int depth) {
        if (from.contains(x, y)) return from;
        if (depth == 0) return null;
        for (Wall w : from.walls) if (w.next != null && w.next.contains(x, y) && segDist(w, x, y) < 200) return w.next;
        if (depth > 1) for (Wall w : from.walls)
            if (w.next != null && segDist(w, x, y) < 48) {
                Sector s = locate(w.next, x, y, depth - 1);
                if (s != null) return s;
            }
        return null;
    }

    /** Result of a ray walked from portal to portal. */
    static final class Hit {
        enum Kind { NONE, WALL, FLOOR, CEIL, SKY }
        Kind kind = Kind.NONE;
        double dist, x, y, z;
        Sector sec;
        Wall wall;
        final List<Wall> glass = new ArrayList<>(2);
    }

    /**
     * Trace a 3D ray (dx,dy,dz normalised). Passes through glass, which is reported; other shut
     * masks let rays through (they are fences) unless {@code solidMasks}.
     */
    Hit trace(Sector s, double x, double y, double z, double dx, double dy, double dz, double max, boolean solidMasks) {
        Hit h = new Hit();
        double tin = 0;
        h.sec = s;
        for (int guard = 0; guard < 96; guard++) {
            double best = max;
            Wall bw = null;
            for (Wall w : s.walls) {
                double wx = w.x2 - w.x1, wy = w.y2 - w.y1, den = dx * wy - dy * wx;
                if (den <= 1e-12) continue;
                double ax = w.x1 - x, ay = w.y1 - y, t = (ax * wy - ay * wx) / den;
                if (t < tin - 1e-6 || t >= best) continue;
                double u = (ax * dy - ay * dx) / den;
                if (u < -1e-9 || u > 1 + 1e-9) continue;
                best = t;
                bw = w;
            }
            // floor and ceiling between tin and best: heights are linear in t, so solve directly
            double hf0 = z - s.floorAt(x, y), hfs = dz - (s.fgx * dx + s.fgy * dy);
            double hc0 = s.ceilAt(x, y) - z, hcs = s.cgx * dx + s.cgy * dy - dz;
            double tf = hfs < 0 ? hf0 / -hfs : 1e18, tc = hcs < 0 ? hc0 / -hcs : 1e18;
            if (hf0 + hfs * tin < 0) tf = tin;
            if (hc0 + hcs * tin < 0) tc = tin;
            if (tf <= best || tc <= best) {
                boolean f = tf <= tc;
                h.kind = f ? Hit.Kind.FLOOR : s.sky ? Hit.Kind.SKY : Hit.Kind.CEIL;
                return end(h, s, x, y, z, dx, dy, dz, Math.max(0, f ? tf : tc));
            }
            if (bw == null) return end(h, s, x, y, z, dx, dy, dz, max);
            double hx = x + dx * best, hy = y + dy * best, hz = z + dz * best;
            Sector n = bw.next;
            if (n == null || hz < n.floorAt(hx, hy) || hz > n.ceilAt(hx, hy) || solidMasks && bw.shut()) {
                h.kind = n != null && n.sky && s.sky && hz > n.ceilAt(hx, hy) ? Hit.Kind.SKY : Hit.Kind.WALL;
                h.wall = bw;
                return end(h, s, x, y, z, dx, dy, dz, best);
            }
            if (bw.glass && bw.mask != null) h.glass.add(bw);
            s = n;
            tin = best;
        }
        return end(h, s, x, y, z, dx, dy, dz, tin);
    }

    private static Hit end(Hit h, Sector s, double x, double y, double z, double dx, double dy, double dz, double t) {
        h.sec = s; h.dist = t; h.x = x + dx * t; h.y = y + dy * t; h.z = z + dz * t;
        return h;
    }

    boolean sees(Sector s, double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x, dy = ty - y, dz = tz - z, d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (d < 1) return true;
        return trace(s, x, y, z, dx / d, dy / d, dz / d, d, false).dist >= d - 0.5;
    }
}
