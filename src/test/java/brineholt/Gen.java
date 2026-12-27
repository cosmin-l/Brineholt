package brineholt;

import java.nio.file.*;
import java.util.*;

/**
 * Builds maps/shift2..24 from hand-drawn floor plans. Rooms sit on even columns and rows, connectors between them:
 *   - |  open passage     =  door     b  brass door     u  blue door     G  gate (lever in room l)     ?  secret door
 * Rooms: S start, E exit, B boss, k brass key, K blue key, l lever, w weapon, x secret, o outdoors, h pillared hall,
 * p pool, r raised dais, c crates, m machinery, b lounge, g sunken pit, v cold vault.
 * The output is ordinary map text and may be edited by hand; rerunning this tool overwrites it.
 */
final class Gen {
    record Theme(String sky, String[] walls, String out, String[] floors, String outFloor, String[] ceils, String hall, String hallFloor,
                 String door, String liquid, String box, String boxTop, String pillar, String tint, double light, String[] mobs, String[] signs) {}

    static final String[] SW = {"drudge", "snapper"};
    static final Theme TOWN = new Theme("sky", new String[]{"brick", "barwall", "officewall"}, "facade", new String[]{"floorwood", "concrete", "carpet"}, "asphalt", new String[]{"beams", "plaster"}, "brickdark", "concrete", "dwood", "slime", "crate", "cratetop", "brickdark", "1.08,0.98,0.88", 0.62, new String[]{"drudge", "drudge", "snapper", "lampray"}, new String[]{"smissing", "sshift", "window"});
    static final Theme WORKS = new Theme("skystorm", new String[]{"hallwall", "corr", "corrred"}, "corr", new String[]{"tread", "concrete"}, "concrete", new String[]{"roofing", "beams"}, "hallwall", "tread", "dsteel", "vat", "crate", "cratetop", "machine", "1,1.02,0.98", 0.62, new String[]{"drudge", "stoker", "snapper", "bellows"}, new String[]{"sdanger", "swork", "pipe"});
    static final Theme SEWER = new Theme("skynight", new String[]{"sewer", "brickdark", "sewer"}, "brickdark", new String[]{"sewerfloor", "concrete"}, "sewerfloor", new String[]{"concrete"}, "sewer", "sewerfloor", "dsteel", "slime", "machine", "tread", "sewer", "0.88,1.12,0.88", 0.62, new String[]{"snapper", "urchin", "lampray", "drudge"}, new String[]{"stide", "pipe", "sdanger"});
    static final Theme ICE = new Theme("skystorm", new String[]{"ice", "ice", "tile"}, "corr", new String[]{"icefloor", "checker"}, "concrete", new String[]{"ice", "roofing"}, "ice", "icefloor", "dsteel", "sea", "carcass", "cratetop", "carcass", "0.84,0.98,1.2", 0.66, new String[]{"drudge", "bellows", "snapper", "lampray"}, new String[]{"scold", "swork", "pipe"});
    static final Theme SHIP = new Theme("skynight", new String[]{"hull", "cabin", "hull"}, "hull", new String[]{"tread", "floorwood", "grating"}, "dock", new String[]{"roofing", "beams"}, "hull", "grating", "dsteel", "sea", "crate", "cratetop", "machine", "1.05,0.97,0.9", 0.62, new String[]{"drudge", "stoker", "urchin", "bellows"}, new String[]{"stide", "pipe", "sshift"});
    static final Theme MANOR = new Theme("skystorm", new String[]{"officewall", "barwall", "cabin"}, "brickdark", new String[]{"floorwood", "carpet", "checker"}, "slabs", new String[]{"plaster", "beams"}, "barwall", "carpet", "dwood", "sea", "desk", "desk", "counter", "1.1,0.98,0.84", 0.6, new String[]{"drudge", "lampray", "urchin", "snapper"}, new String[]{"mirror", "window", "smissing"});
    static final Theme RIG = new Theme("skystorm", new String[]{"rigwall", "hallwall", "corrred"}, "rigwall", new String[]{"grating", "tread"}, "tread", new String[]{"roofing"}, "rigwall", "grating", "dsteel", "sea", "corrred", "tread", "machine", "1,1,1", 0.64, new String[]{"stoker", "bellows", "drudge", "urchin"}, new String[]{"sdanger", "swork", "pipe"});
    static final Theme TEMPLE = new Theme("skydeep", new String[]{"temple", "temple", "sewer"}, "temple", new String[]{"templefloor"}, "templefloor", new String[]{"concrete", "templefloor"}, "temple", "templefloor", "dsteel", "sea", "temple", "templefloor", "temple", "0.85,1.1,1.05", 0.62, new String[]{"lampray", "drudge", "bellows", "urchin"}, new String[]{"stide"});
    static final Theme ABYSS = new Theme("skydeep", new String[]{"flesh", "coral", "coral"}, "coral", new String[]{"abyssfloor"}, "abyssfloor", new String[]{"flesh", "abyssfloor"}, "flesh", "abyssfloor", "dsteel", "vat", "coral", "abyssfloor", "coral", "1.02,0.95,1.1", 0.66, new String[]{"lampray", "urchin", "stoker", "bellows"}, new String[]{"smissing"});

    record Plan(int no, Theme t, String boss, String grid) {}

    static final List<Plan> PLANS = List.of(
        new Plan(2, TOWN, null, "S-o=h\n..|.|\nk-b.c\n....b\n..w-E"),
        new Plan(3, TOWN, null, "S=c-h?x\n..|.|..\nk-o.mbK\n..|....\n..guE.."),
        new Plan(4, WORKS, null, "k=h-S-o\n..|...|\nx?c...l\n..|...|\n..mGr.p\n....|..\n....E.."),
        new Plan(5, TOWN, null, "S-b=h-k\n..|.|..\n..o.p?x\n..b....\nK-m=c..\n....u..\n....g-E"),
        new Plan(6, SEWER, null, "S=p-h-k\n..G.|..\nx?g.l..\n..|....\n..rbp-E"),
        new Plan(7, SEWER, null, "E...S-p\nu...|.|\nh-gbr.k\n|...|..\nK.x?m.."),
        new Plan(8, SEWER, "harbourmaster", "S-p=c\n|.|..\nk.h-w\n..b..\n..r=B"),
        new Plan(9, ICE, null, "S=v-v-k\n..|.|..\nx?m.v..\n....b..\n..h-g-E"),
        new Plan(10, ICE, null, "k-v=S=o\n....|.|\n..cbm.l\n..|....\nK-vGw..\n..u....\n..E...."),
        new Plan(11, SHIP, null, "S-c=c-g\n..|...|\n..k.x?m\n......b\n..E=h-r"),
        new Plan(12, SHIP, null, "S=m-m-l\n|...|..\nw.k-h..\n....b..\nK=p-r..\nG......\nvuE...."),
        new Plan(13, SHIP, "lampwick", "..k=o..\n....|..\nS-h-o?x\n..|....\n..cbB.."),
        new Plan(14, MANOR, null, "S=b-b=k\n..|.|..\nx?o.h..\n....b..\nK=r-b..\nu......\ng-E...."),
        new Plan(15, MANOR, null, "S-r-r-r\n......|\nk-h=l-r\n|...G..\nw...r-g\n....b..\n....E.."),
        new Plan(16, MANOR, null, "S-p=h-o\n|...|..\nk...b?x\n....b..\nK-g=r..\n..u....\n..E-w.."),
        new Plan(17, RIG, null, "S-o-o=k\n..|.|..\n..m.c..\n..b....\nl-r-mGE\n..?....\n..x...."),
        new Plan(18, RIG, "lampwick", "..w-k..\n..|....\nS=m-o-m\n....|..\n..x?h..\n....b..\n....o=B"),
        new Plan(19, RIG, null, "k-g-S=h\n......|\nK-mbo-c\n|...|..\nr...w..\nu......\nE......"),
        new Plan(20, TEMPLE, null, "S-g-p-k\n..|.|..\nx?h.r..\n..b....\n..p-h-E"),
        new Plan(21, TEMPLE, null, "lGh-h=K\n|.|.|.|\nS-h-h.w\n..b.|..\n..r.k..\n..u....\n..E...."),
        new Plan(22, ABYSS, null, "S-g=p-g\n..|...|\n..k.K-h\n..|.b..\n..p.r?x\n....u..\n....E.."),
        new Plan(23, ABYSS, null, "S=h-o-p\n..|...|\nk-p.x?g\n|......\ng-rbh-K\n....u..\n..l-o..\n....G..\n....E.."),
        new Plan(24, ABYSS, "fathom", "S-w=p\n..|..\nk-h-w\n..b..\n..r=B"));

    static final int PITCH = 896;

    static final class Room {
        char k; int r, c, x, y, hw, hh, f, ceil; String n; boolean out; int cut, depth = -1;
        final List<int[]> busy = new ArrayList<>();
        final Set<Character> sides = new HashSet<>();
    }

    record Link(Room a, Room b, char kind, boolean horiz) {}

    final Plan p;
    final Theme t;
    final Random rnd;
    final StringBuilder o = new StringBuilder(), tail = new StringBuilder();
    final List<Room> rooms = new ArrayList<>();
    final List<Link> links = new ArrayList<>();
    int uid, gunsPlaced;

    Gen(Plan p) { this.p = p; t = p.t; rnd = new Random(p.no * 7919L); }

    private int pick(int a, int b) { return a + rnd.nextInt(b - a + 1); }
    private String any(String[] s) { return s[rnd.nextInt(s.length)]; }
    private void ln(String f, Object... a) { o.append(String.format(Locale.ROOT, f, a)).append('\n'); }
    private void tl(String f, Object... a) { tail.append(String.format(Locale.ROOT, f, a)).append('\n'); }

    String build() {
        String[] g = p.grid.split("\n");
        Room[][] at = new Room[g.length][16];
        for (int r = 0; r < g.length; r += 2) for (int c = 0; c < g[r].length(); c += 2) {
            char k = g[r].charAt(c);
            if (k == '.' || k == '-' || k == '|') continue;
            Room m = at[r][c] = new Room();
            m.k = k; m.r = r; m.c = c; m.n = "" + k + r / 2 + c / 2;
            m.x = c / 2 * PITCH; m.y = -r / 2 * PITCH;
            m.hw = 32 * pick(8, 11); m.hh = 32 * pick(7, 10);
            if (k == 'x') { m.hw = 128; m.hh = 128; }
            if (k == 'E') { m.hw = 224; m.hh = 224; }
            if (k == 'o') { m.hw = 352; m.hh = 320; }
            m.out = k == 'o' || k == 'B' || k == 'E' && rnd.nextBoolean() || k == 'S' && rnd.nextInt(3) > 0;
            m.ceil = m.out ? 420 : 32 * pick(6, 9);
            m.cut = k == 'x' ? 0 : new int[]{0, 0, 64, 96}[rnd.nextInt(4)];
            rooms.add(m);
        }
        for (int r = 0; r < g.length; r++) for (int c = 0; c < g[r].length(); c++) {
            char k = g[r].charAt(c);
            if (k == '.' || r % 2 == 0 && c % 2 == 0) continue;
            boolean h = r % 2 == 0;
            Room a = h ? at[r][c - 1] : at[r - 1][c], b = h ? at[r][c + 1] : at[r + 1][c];
            if (a == null || b == null) throw new IllegalStateException("plan " + p.no + " dangling connector " + r + "," + c);
            links.add(new Link(a, b, k, h));
            a.sides.add(h ? 'e' : 's'); b.sides.add(h ? 'w' : 'n');
        }
        elevate();
        ln("title Shift %d: %s", p.no, Campaign.name(p.no - 1));
        ln("# Built by Gen from its floor plan; edit freely, but rerunning Gen overwrites it.");
        for (String s : g) ln("#    %s", s);
        ln("sky %s\n", t.sky);
        for (Room m : rooms) room(m);
        for (Link l : links) passage(l);
        return o + "\n" + tail;
    }

    /** Breadth-first floor heights: neighbours differ by at most four or five steps. */
    private void elevate() {
        Room s = rooms.stream().filter(m -> m.k == 'S').findFirst().orElseThrow();
        s.depth = 0;
        Deque<Room> q = new ArrayDeque<>(List.of(s));
        while (!q.isEmpty()) {
            Room a = q.poll();
            for (Link l : links) {
                Room b = l.a == a ? l.b : l.b == a ? l.a : null;
                if (b == null || b.depth >= 0) continue;
                b.depth = a.depth + 1;
                b.f = l.kind == '?' || l.kind == 'G' ? a.f : a.f + 16 * pick(-5, 4);
                q.add(b);
            }
        }
        for (Room m : rooms) if (m.depth < 0) throw new IllegalStateException("plan " + p.no + " room " + m.n + " unreachable");
    }

    // ------------------------------------------------------------------ passages

    private void passage(Link l) {
        Room a = l.a, b = l.b;
        String id = a.n + b.n;
        // along-axis extent of the gap between the two rooms, and the fixed cross axis
        int from = l.horiz ? a.x + a.hw : a.y - a.hh, to = l.horiz ? b.x - b.hw : b.y + b.hh, mid = l.horiz ? a.y : a.x;
        int sg = l.horiz ? 1 : -1, len = Math.abs(to - from), wide = l.kind == '?' ? 32 : 64;
        int s = from;
        String wt = l.kind == '?' ? (a.k == 'x' ? wallOf.get(b) : wallOf.get(a)) : t.hall;
        double li = t.light * (0.72 + rnd.nextDouble() * 0.2);
        if ("=bu?".indexOf(l.kind) >= 0) {
            boolean keyed = l.kind == 'b' || l.kind == 'u', end = b.k == 'B' || a.k == 'B';
            String tex = l.kind == 'b' ? "dbrass" : l.kind == 'u' ? "dblue" : l.kind == '?' ? wt : t.door;
            boolean flip = l.kind == '?' && a.k == 'x';         // secret doors sit flush with the public room
            int d0 = flip ? to - sg * 16 : from, f = flip ? b.f : a.f;
            box("d" + id, l.horiz, d0, d0 + sg * 16, mid, wide, String.format("f=%d door=%s open=%d %s ft=%s wt=%s light=%.2f", f, tex, f + 112,
                    keyed ? "stay key=" + (l.kind == 'b' ? "brass" : "blue") : l.kind == '?' ? "quiet" : "", t.hallFloor, l.kind == '?' ? wt : t.door, li));
            if (keyed || end) tl("checkpoint d%s", id);
            if (flip) to -= sg * 16; else s += sg * 16;
            len -= 16;
        }
        int d = b.f - a.f;
        if (d == 0) {
            box("c" + id, l.horiz, s, to, mid, wide, String.format("f=%d c=%d ft=%s ct=%s wt=%s light=%.2f%s", a.f, a.f + 136, t.hallFloor, t.ceils[0], wt, li, rnd.nextInt(5) == 0 ? " flicker" : ""));
            if (l.kind == 'G') tl("mask c%s %s gate blocks gate=g%s", id, b.n, "1");
        } else {
            int n = Math.max(1, (Math.abs(d) + 15) / 16);
            char dir = l.horiz ? 'e' : 's';
            int x0 = l.horiz ? s : mid - wide, x1 = l.horiz ? to : mid + wide, y0 = l.horiz ? mid - wide : to, y1 = l.horiz ? mid + wide : s;
            String cs = l.horiz ? String.format("%d,%d,%d,%d,%d,%d", s, mid, a.f + 136, to, mid, b.f + 136) : String.format("%d,%d,%d,%d,%d,%d", mid, s, a.f + 136, mid, to, b.f + 136);
            ln("stairs c%s %d %d %d %d %c %d %d %d cs=%s ft=%s ct=%s wt=%s light=%.2f tint=%s", id, x0, y0, x1, y1, dir, n, a.f, b.f, cs, t.hallFloor, t.ceils[0], wt, li, t.tint);
        }
    }

    private void box(String n, boolean h, int a, int b, int mid, int wide, String opt) {
        int lo = Math.min(a, b), hi = Math.max(a, b);
        if (h) ln("rect %s %d %d %d %d %s tint=%s", n, lo, mid - wide, hi, mid + wide, opt, t.tint);
        else ln("rect %s %d %d %d %d %s tint=%s", n, mid - wide, lo, mid + wide, hi, opt, t.tint);
    }

    // ------------------------------------------------------------------ rooms

    private final Map<Room, String> wallOf = new HashMap<>();

    private void sub(Room m, String kind, int x0, int y0, int x1, int y1, String opt) {
        ln("rect s%d %d %d %d %d in=%s %s", uid++, m.x + x0, m.y + y0, m.x + x1, m.y + y1, m.n, opt);
        m.busy.add(new int[]{x0, y0, x1, y1});
    }

    private void crate(Room m, int x, int y, int h) { sub(m, "crate", x, y, x + 64, y + 64, String.format("f=%d ft=%s lt=%s", m.f + h, t.boxTop, t.box)); }

    private void pillar(Room m, int x0, int y0, int x1, int y1, String tex) {
        ln("pillar %s %d %d %d %d %s", m.n, m.x + x0, m.y + y0, m.x + x1, m.y + y1, tex);
        m.busy.add(new int[]{x0, y0, x1, y1});
    }

    private void room(Room m) {
        String wt = m.out ? t.out : any(t.walls), ft = m.out ? t.outFloor : any(t.floors), ct = m.out ? "sky" : any(t.ceils);
        if (m.k == 'v' && t == ICE) { wt = "ice"; ft = "icefloor"; }
        if (m.k == 'B' && p.no == 24) { m.x += 400; m.y -= 380; m.hw = 720; m.hh = 700; wt = "flesh"; ft = "abyssfloor"; m.ceil = 512; m.cut = 192; }
        else if (m.k == 'B') { m.x += 180; m.y -= 190; m.hw = 520; m.hh = 510; m.cut = 96; }
        wallOf.put(m, wt);
        double li = t.light * (0.85 + rnd.nextDouble() * 0.3) * (m.out ? 1.1 : 1);
        String opt = String.format("f=%d c=%d ft=%s ct=%s wt=%s lt=%s light=%.2f tint=%s%s%s", m.f, m.f + m.ceil, ft, ct, wt, m.out ? ft : wt, li, t.tint,
                m.k == 'x' ? " secret" : "", m.k == 'v' && t == ICE ? " icy" : "");
        int a = m.x - m.hw, b = m.y - m.hh, c = m.x + m.hw, d = m.y + m.hh, q = m.cut;
        ln("\n# --- %s: %s", m.n, KIND.get(m.k));
        if (q == 0) ln("rect %s %d %d %d %d %s", m.n, a, b, c, d, opt);
        else ln("poly %s %d,%d %d,%d %d,%d %d,%d %d,%d %d,%d %d,%d %d,%d %s", m.n, a + q, b, c - q, b, c, b + q, c, d - q, c - q, d, a + q, d, a, d - q, a, b + q, opt);
        // keep the doorways and the approach to them clear
        m.busy.add(new int[]{-m.hw, -80, -m.hw + 90, 80}); m.busy.add(new int[]{m.hw - 90, -80, m.hw, 80});
        m.busy.add(new int[]{-80, -m.hh, 80, -m.hh + 90}); m.busy.add(new int[]{-80, m.hh - 90, 80, m.hh});
        furnish(m);
        decorate(m, wt);
        populate(m);
        supplies(m);
    }

    private static final Map<Character, String> KIND = Map.ofEntries(Map.entry('S', "start"), Map.entry('E', "way out"), Map.entry('B', "boss arena"), Map.entry('k', "brass key"), Map.entry('K', "blue key"),
            Map.entry('l', "gate lever"), Map.entry('w', "weapon"), Map.entry('x', "secret"), Map.entry('o', "outdoors"), Map.entry('h', "pillared hall"), Map.entry('p', "pool"), Map.entry('r', "raised dais"),
            Map.entry('c', "crate store"), Map.entry('m', "machinery"), Map.entry('b', "lounge"), Map.entry('g', "sunken pit"), Map.entry('v', "vault"));

    private void furnish(Room m) {
        int W = m.hw, H = m.hh, F = m.f;
        switch (m.k) {
            case 'S' -> { tl("start %d %d %d", m.x, m.y, startAngle(m)); m.busy.add(new int[]{-50, -50, 50, 50}); stack(m); }
            case 'E' -> {
                sub(m, "pad", -40, -40, 40, 40, String.format("f=%d ft=hazard lt=hazard exit light=0.95 pulse", F + 12));
                for (int i = -1; i <= 1; i += 2) for (int j = -1; j <= 1; j += 2) pillar(m, i * 120 - 16, j * 120 - 16, i * 120 + 16, j * 120 + 16, t.pillar);
            }
            case 'h' -> {
                int px = W / 2 + 10, py = H / 2 + 10, s = 16 + 8 * pick(1, 3);
                for (int i = -1; i <= 1; i += 2) for (int j = -1; j <= 1; j += 2) pillar(m, i * px - s, j * py - s, i * px + s, j * py + s, t.pillar);
                if (rnd.nextBoolean()) sub(m, "rug", -56, -56, 56, 56, String.format("f=%d ft=%s lt=%s light=%.2f", F + 8, t.floors[0], t.pillar, t.light * 1.3));
            }
            case 'p' -> {
                boolean hot = t.liquid.equals("vat");
                int id = uid;
                sub(m, "pool", -W + 116, -H + 112, W - 116, H - 112, String.format("f=%d ft=%s lt=%s wade pulse light=%.2f%s", F - 20, t.liquid, t.hall, t.light * 1.2, hot ? " dmg=9" : ""));
                ln("rect s%d %d %d %d %d in=s%d f=%d ft=%s lt=%s", uid++, m.x - 48, m.y - 40, m.x + 48, m.y + 40, id, F + 4, t.floors[0], t.pillar);
                tl("thing %s %d %d", rnd.nextBoolean() ? "medkit" : "vest", m.x, m.y);
                m.busy.add(new int[]{-W + 90, -H + 90, W - 90, H - 90});
            }
            case 'r', 'w', 'k', 'K' -> {
                int h = m.k == 'r' ? 64 : 24, id = uid;
                if (m.k == 'r') {
                    sub(m, "dais", -104, -72, 104, 72, String.format("f=%d ft=%s lt=%s", F + h, t.floors[0], t.pillar));
                    sub(m, "ramp", -168, -40, -104, 40, String.format("fs=%d,%d,%d,%d,%d,%d ft=%s lt=%s", m.x - 168, m.y, F, m.x - 104, m.y, F + h, t.hallFloor, t.pillar));
                    sub(m, "ramp", 104, -40, 168, 40, String.format("fs=%d,%d,%d,%d,%d,%d ft=%s lt=%s", m.x + 168, m.y, F, m.x + 104, m.y, F + h, t.hallFloor, t.pillar));
                    if (rnd.nextBoolean()) tl("mask %s s%d rail", m.n, id);
                    tl("thing %s %d %d", any(new String[]{"cells", "harpoons", "medkit", "charges"}), m.x, m.y);
                } else {
                    sub(m, "plinth", -40, -40, 40, 40, String.format("f=%d ft=%s lt=%s light=0.95 pulse", F + h, t.floors[0], t.pillar));
                    if (m.k == 'w') { int g = p.no < 4 ? 3 : p.no < 7 ? 5 : gunsPlaced % 2 == 0 ? 3 : 5; gunsPlaced++; tl("thing gun%d %d %d", g, m.x, m.y); }
                    else tl("thing %s %d %d", m.k == 'k' ? "brass" : "blue", m.x, m.y);
                }
                stack(m);
            }
            case 'l' -> {
                char side = freeSide(m);
                int lx = side == 'e' ? m.x + W : side == 'w' ? m.x - W : m.x, ly = side == 'n' ? m.y + H : side == 's' ? m.y - H : m.y;
                tl("switch %d %d %d swoff 32 32 on=%s texon=swon action=gate:g1", lx, ly, F + 48, m.n);
                stack(m);
            }
            case 'c' -> {
                for (int i = -3; i <= 2; i++) for (int j = -3; j <= 2; j++) {
                    int x = i * 88 + 12, y = j * 88 + 12;
                    if (Math.abs(x + 32) < 76 || Math.abs(y + 32) < 76 || x < -W + 24 + m.cut || x + 64 > W - 24 - m.cut || y < -H + 24 + m.cut || y + 64 > H - 24 - m.cut || rnd.nextInt(4) == 0) continue;
                    crate(m, x, y, new int[]{32, 64, 64, 96}[rnd.nextInt(4)]);
                }
            }
            case 'm' -> {
                for (int j = -1; j <= 1; j += 2) {
                    int y = j * (H / 2 + 24);
                    sub(m, "belt", -W + 110, y - 28, W - 110, y + 28, String.format("f=%d ft=belt lt=machine scroll=%d,0", F + 24, j * 70));
                }
                if (rnd.nextBoolean()) sub(m, "crusher", -44, -44, 44, 44, String.format("f=%d crush=%d,%d ft=hazard lt=hazard", F + 8, F + 14, F + 150));
                else pillar(m, -40, -40, 40, 40, "machine");
            }
            case 'b' -> {
                sub(m, "counter", -W + 100, H - 130, -100, H - 100, String.format("f=%d ft=counter lt=counter", F + 40));
                sub(m, "table", 104, -H + 100, 168, -H + 150, String.format("f=%d ft=felt lt=counter", F + 28));
                sub(m, "table", -168, -H + 100, -104, -H + 150, String.format("f=%d ft=counter lt=counter", F + 28));
                for (int x = -W + 116; x < -100; x += 44) tl("thing stool %d %d", m.x + x, m.y + H - 146);
                tl("thing bottle %d %d z=%d", m.x - W + 130, m.y + H - 115, F + 40);
                tl("thing %s %d %d", rnd.nextBoolean() ? "jukebox" : "brew", m.x + W / 2 + 40, m.y + H - 28 - m.cut);
                m.busy.add(new int[]{W / 2 + 10, H - 60 - m.cut, W / 2 + 70, H});
            }
            case 'g' -> {
                sub(m, "pit", -96, -H + 104, 96, H - 104, String.format("f=%d ft=%s lt=%s light=%.2f", F - 56, t.floors[t.floors.length - 1], t.pillar, t.light * 0.8));
                sub(m, "ramp", -160, -48, -96, 48, String.format("fs=%d,%d,%d,%d,%d,%d ft=%s lt=%s", m.x - 160, m.y, F, m.x - 96, m.y, F - 56, t.hallFloor, t.pillar));
                sub(m, "ramp", 96, -48, 160, 48, String.format("fs=%d,%d,%d,%d,%d,%d ft=%s lt=%s", m.x + 160, m.y, F, m.x + 96, m.y, F - 56, t.hallFloor, t.pillar));
                tl("thing %s %d %d", any(new String[]{"shells", "cells", "thermos"}), m.x, m.y - 40);
            }
            case 'v' -> { for (int i = -1; i <= 1; i += 2) pillar(m, i * (W / 2 + 8) - 24, -H / 2 - 20, i * (W / 2 + 8) + 24, H / 2 + 20, t == ICE ? "carcass" : t.pillar); }
            case 'o' -> {
                stack(m); stack(m);
                for (int i = -1; i <= 1; i += 2) { tl("thing lamp %d %d", m.x + i * 130, m.y + H - 40); m.busy.add(new int[]{i * 130 - 20, H - 60, i * 130 + 20, H}); }
                if (rnd.nextBoolean() && t != ABYSS && t != TEMPLE) sub(m, "hulk", -110, 100, 20, 170, String.format("f=%d ft=tread lt=%s", F + 60, t == RIG || t == SHIP ? "corrred" : "truck"));
            }
            case 'x' -> {
                String[] loot = {"medkit", "vest", "harpoons", "charges", "cells"};
                for (int i = 0; i < 4; i++) tl("thing %s %d %d", loot[(i + p.no) % 5], m.x + (i % 2 * 2 - 1) * 60, m.y + (i / 2 * 2 - 1) * 60);
            }
            case 'B' -> arena(m);
            default -> { }
        }
    }

    private void arena(Room m) {
        int W = m.hw, H = m.hh, F = m.f;
        boolean fin = p.no == 24;
        m.busy.add(new int[]{-W, H - 360, -W + 300, H});
        for (int i = -1; i <= 1; i += 2) for (int j = -1; j <= 1; j += 2) pillar(m, i * W / 2 - 36, j * H / 2 - 36, i * W / 2 + 36, j * H / 2 + 36, t.pillar);
        if (fin) for (int i = -1; i <= 1; i += 2) { pillar(m, i * 620 - 30, -30, i * 620 + 30, 30, "coral"); pillar(m, -30, i * 590 - 30, 30, i * 590 + 30, "coral"); }
        int ex = W - (fin ? 130 : 90), ey = -H + (fin ? 210 : 130);
        sub(m, "pad", ex - 40, ey - 40, ex + 40, ey + 40, String.format("f=%d ft=hazard lt=hazard exit light=0.95 pulse", F + 12));
        tl("thing %s %d %d a=135 g=boss", p.boss, m.x + (fin ? 60 : 40), m.y - 40);
        m.busy.add(new int[]{-140, -160, 200, 120});
        tl("enter %s spawn:boss;music:boss;msg:%s", m.n, switch (p.boss) {
            case "harbourmaster" -> "THE_HARBOURMASTER_WANTS_TO_SEE_YOUR_MOORING_PERMIT.";
            case "lampwick" -> p.no == 13 ? "SOMETHING_ENORMOUS_HAS_BEEN_KEEPING_THE_LIGHT_ON." : "OLD_LAMPWICK'S_TWIN._OF_COURSE_THERE_WAS_A_TWIN.";
            default -> "MOTHER_FATHOM_OPENS_ALL_THREE_EYES.";
        });
        String[] kit = {"rivets", "shells", "shells", "cells", "cells", "harpoons", "harpoons", "charges", "medkit", "medkit", "thermos", "vest"};
        for (int n = 0; n < (fin ? 2 : 1); n++) for (String s : kit) { int[] q = spot(m, 30); if (q != null) tl("thing %s %d %d", s, q[0], q[1]); }
        for (int i = 0; i < (fin ? 7 : 4); i++) { int[] q = spot(m, 40); if (q != null) tl("thing barrel %d %d", q[0], q[1]); }
    }

    private char freeSide(Room m) {
        for (char s : new char[]{'n', 'e', 'w', 's'}) if (!m.sides.contains(s)) return s;
        throw new IllegalStateException("no blank wall in " + m.n);
    }

    private int startAngle(Room m) { return m.sides.contains('e') ? 0 : m.sides.contains('s') ? 270 : m.sides.contains('w') ? 180 : 90; }

    /** A climbable corner stack: one tall crate, one low, with something on top. */
    private void stack(Room m) {
        int sx = rnd.nextBoolean() ? 1 : -1, sy = rnd.nextBoolean() ? 1 : -1, e = 20 + m.cut;
        int x = sx > 0 ? m.hw - e - 64 : -m.hw + e, y = sy > 0 ? m.hh - e - 64 : -m.hh + e;
        if (Math.abs(x + 32) < 150 || Math.abs(y + 32) < 120 || hits(m, x - 70, y, x + 134, y + 64)) return;
        crate(m, x, y, 64);
        crate(m, x - sx * 64, y, 32);
        tl("thing %s %d %d", any(new String[]{"shells", "rivets", "charges", "sardines"}), m.x + x + 32, m.y + y + 32);
    }

    private boolean hits(Room m, int x0, int y0, int x1, int y1) {
        for (int[] b : m.busy) if (x0 < b[2] && x1 > b[0] && y0 < b[3] && y1 > b[1]) return true;
        return false;
    }

    /** A free floor position at least r from walls and furniture, now reserved; null when the room is full. */
    private int[] spot(Room m, int r) {
        for (int i = 0; i < 300; i++) {
            int x = pick(-m.hw + r + 12, m.hw - r - 12), y = pick(-m.hh + r + 12, m.hh - r - 12);
            if (m.cut > 0 && Math.abs(x) + Math.abs(y) > m.hw + m.hh - m.cut - r * 1.5) continue;
            if (hits(m, x - r, y - r, x + r, y + r)) continue;
            m.busy.add(new int[]{x - 14, y - 14, x + 14, y + 14});
            return new int[]{m.x + x, m.y + y};
        }
        return null;
    }

    private void decorate(Room m, String wt) {
        if (m.k == 'x') return;
        int off = Math.min(m.hw, m.hh) - m.cut > 170 ? (int) (100 + (m.hw - m.cut - 100) / 2.0) : 0;
        if (off > 0 && !m.out) for (int s = -1; s <= 1; s += 2) if (rnd.nextInt(3) > 0) {
            String d = any(t.signs);
            int[] z = switch (d) { case "pipe" -> new int[]{28, 128}; case "smissing" -> new int[]{40, 52}; case "window", "mirror" -> new int[]{64, 60}; default -> new int[]{84, 34}; };
            boolean top = rnd.nextBoolean();
            tl("decal %d %d %d %s %d %d on=%s", m.x + s * off, m.y + (top ? m.hh : -m.hh), m.f + (z[1] > 100 ? 64 : 76), d, z[0], z[1], m.n);
        }
        // name the way onward
        for (Link l : links) if ((l.a == m || l.b == m) && (l.a.k == 'E' || l.b.k == 'E') && m.k != 'E') {
            boolean fromA = l.a == m;
            int x = l.horiz ? m.x + (fromA ? m.hw : -m.hw) : m.x, y = l.horiz ? m.y : m.y + (fromA ? -m.hh : m.hh);
            if (m.ceil > 150) tl("decal %d %d %d sexit 64 20 on=%s", x, y, m.f + 152, m.n);
        }
        if (rnd.nextInt(3) == 0 && t == ABYSS && m.out) tl("thing clerk %d %d", m.x + 60, m.y + m.hh - 60);
        if (m.k == 'v' && t == ICE) for (int i = -1; i <= 1; i += 2) tl("thing fish %d %d z=%d", m.x + i * 40, m.y + i * 90, m.f + 100);
    }

    // ------------------------------------------------------------------ inhabitants and supplies

    private static double cost(String m) { return switch (m) { case "snapper", "urchin" -> 1; case "drudge" -> 1.2; case "lampray" -> 2; case "stoker" -> 2.4; default -> 4; }; }

    private String mob() {
        for (int i = 0; ; i++) {
            String s = any(t.mobs);
            if (s.equals("stoker") && p.no < 4 || s.equals("urchin") && p.no < 5) continue;
            if (s.equals("bellows") && (p.no < 4 || rnd.nextInt(3) > 0)) continue;
            return s;
        }
    }

    private double spent;

    private void populate(Room m) {
        spent = 0;
        if ("SxB".indexOf(m.k) >= 0) return;
        double budget = (m.k == 'E' ? 2 : 3.2) + p.no * 0.07 + m.depth * 0.12;
        mobs(m, budget, "");
        if (m.k == 'k' || m.k == 'K') {
            String g = "amb" + m.n;
            mobs(m, budget * 0.6, " g=" + g);
            tl("take %s spawn:%s;msg:%s", m.k == 'k' ? "brass" : "blue", g, m.k == 'k' ? "BRASS_KEY._AND_COMPANY." : "BLUE_KEY._SOMETHING_NOTICED.");
        } else if (m.depth > 2 && rnd.nextInt(4) == 0) {
            mobs(m, 2.5, " g=enter" + m.n);
            tl("enter %s spawn:enter%s", m.n, m.n);
        }
    }

    private void mobs(Room m, double budget, String opt) {
        while (budget > 0.6) {
            String s = mob();
            if (cost(s) > budget + 0.8) { s = rnd.nextBoolean() ? "drudge" : "snapper"; }
            int[] q = spot(m, 22);
            if (q == null) return;
            tl("thing %s %d %d a=%d%s", s, q[0], q[1], pick(0, 7) * 45, opt);
            budget -= cost(s);
            spent += cost(s);
        }
    }

    private void supplies(Room m) {
        if (m.k == 'x' || m.k == 'B') return;
        // about one ammo pickup per two and a half points of trouble, health in most rooms
        int n = m.k == 'S' ? 2 : (int) Math.ceil(spent / 2.5);
        for (int i = 0; i < n; i++) {
            int[] q = spot(m, 18);
            if (q == null) break;
            tl("thing %s %d %d", p.no < 4 ? any(new String[]{"rivets", "shells", "shells"}) : any(new String[]{"rivets", "shells", "shells", "cells", "charges", "harpoons"}), q[0], q[1]);
        }
        for (int i = 0; i < 2 && m.k != 'S'; i++) { int[] q = spot(m, 18); if (q != null) tl("thing %s %d %d", rnd.nextInt(4) == 0 ? "medkit" : rnd.nextBoolean() ? "thermos" : "sardines", q[0], q[1]); }
        if (m.depth > 0 && rnd.nextInt(3) == 0) { int[] q = spot(m, 24); if (q != null) tl("thing barrel %d %d", q[0], q[1]); }
        if (m.depth % 4 == 3) { int[] q = spot(m, 18); if (q != null) tl("thing vest %d %d", q[0], q[1]); }
    }

    public static void main(String[] a) throws Exception {
        for (Plan p : PLANS) Files.writeString(Path.of("src/main/resources/maps/shift" + p.no + ".map"), new Gen(p).build());
        System.out.println("wrote " + PLANS.size() + " maps");
    }
}
