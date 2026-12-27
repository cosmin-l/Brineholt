package brineholt;

import brineholt.Level.*;
import java.util.*;

/** Everything that moves: physics, player, enemies, weapons, doors and scripted events. */
final class World {
    static final double GRAV = 820, STEP = 24;

    /** One tick of player intent; filled by the keyboard/mouse or by a test bot. */
    static final class Ctl {
        double fwd, side, yaw, pitch;
        boolean jump, crouch, fire, use, walk;
        int weapon = -1, cycle;
    }

    static class Body {
        double x, y, z, vx, vy, vz, ang, r = 14, h = 56, ground, roof;
        Sector sec;
        boolean gone, fly, hitWall, onGround, mob;
    }

    static final class Player extends Body {
        double pitch, hp = 100, armor, eye = 48, bob, roll, hurtT, grinT, pickT, stepT, deadT, shake, stepUp;
        boolean dead, crouch;
        final boolean[] guns = {true, true, false, false, false, false};
        final int[] ammo = {0, 48, 0, 0, 0, 0};
        final Set<String> keys = new LinkedHashSet<>();
        int gun = 1, want = 1, seq = -1;
        double seqT, raise = 1;
        String killer = "";
    }

    static final String[] GUN = {"PIPE WRENCH", "RIVET PISTOL", "TWIN-PIPE SCATTERGUN", "ARC WELDER", "BLASTING CHARGES", "HARPOON LAUNCHER"};
    static final int[] MAX = {0, 200, 50, 300, 15, 20};
    private static final int[][] SEQ = {{1, 2, 2, 1}, {1, 2, 0}, {1, 2, 3, 4, 5}, {1, 2}, {1, 2, 3}, {1, 2, 3}};
    private static final double[][] DUR = {{.09, .08, .08, .1}, {.05, .08, .09}, {.07, .14, .2, .3, .2}, {.045, .045}, {.16, .09, .3}, {.08, .35, .4}};
    private static final int[] FIRE_AT = {1, 0, 0, 0, 1, 0};

    enum St { IDLE, CHASE, ATTACK, PAIN, DEAD }

    static final class Mob extends Body {
        String type;
        Sprites.Set8 art;
        double maxHp;
        Sector home;
        boolean again;
        St st = St.IDLE;
        double hp, speed, t, think, cool, strafe, anim, scale = 1, seeT, stuck, lx, ly;
        boolean leapt, boss;
        int calls;
        double wx, wy;
        boolean hasWay;
    }

    static final class Item extends Body { String type; double t; }

    static final class Prop extends Body { String type; double hp = 1e9, t; int uses; }

    static final class Shot extends Body {
        String type;
        Tex tex;
        double life = 6, dmg, scale = 1;
        Body owner;
        boolean glow;
    }

    static final class Fx extends Body {
        Tex[] tex;
        double t, life, grav, bounce, light = -1;
        boolean glow, stick, sleep;
    }

    final Level lv;
    final Player p = new Player();
    final List<Mob> mobs = new ArrayList<>();
    final List<Item> items = new ArrayList<>();
    final List<Prop> props = new ArrayList<>();
    final List<Shot> shots = new ArrayList<>();
    final List<Fx> fx = new ArrayList<>();
    final Random rnd = new Random(7);
    final int skill;
    double time, flash, msgT, bigT;
    String msg = "", big = "";
    int kills, totalKills, secrets, totalSecrets;
    boolean bossDead, finished, god;
    int level;
    private double supplyT = 15;
    /** Latest snapshot (null before the first checkpoint); freshCheckpoint asks the shell to store it. */
    byte[] checkpoint;
    boolean freshCheckpoint;
    private double noise = -1;
    private final Deque<Decal> marks = new ArrayDeque<>();

    World(Level lv, int skill) {
        this.lv = lv;
        this.skill = skill;
        p.x = lv.startX; p.y = lv.startY; p.ang = lv.startAng; p.sec = lv.startSec;
        p.z = p.sec.floorAt(p.x, p.y);
        for (Spawn s : lv.spawns) {
            if (isMob(s.type())) { totalKills++; if (s.group() == null) addMob(s); }
            else if (PROPS.contains(s.type())) {
                Prop b = place(new Prop(), s);
                b.type = s.type();
                b.r = switch (b.type) { case "barrel" -> 11; case "jukebox", "brew" -> 14; case "lamp" -> 4; case "bollard" -> 7; default -> 0; };
                b.h = b.type.equals("barrel") ? 38 : 60;
                if (b.type.equals("barrel")) b.hp = 18;
                if (b.type.equals("bottle")) { b.hp = 1; b.r = 4; b.h = 14; }
                props.add(b);
            } else {
                Item i = place(new Item(), s);
                i.type = s.type();
                Sprites.get(i.type);
                items.add(i);
            }
        }
        for (Sector s : lv.sectors) if (s.secret) totalSecrets++;
    }

    private static final Set<String> PROPS = Set.of("barrel", "lamp", "stool", "bottle", "jukebox", "toilet", "fish", "brew", "bollard", "clerk");

    private static boolean isMob(String t) { return NAMES.containsKey(t); }

    private static <T extends Body> T place(T b, Spawn s) {
        b.x = s.x(); b.y = s.y(); b.z = s.z(); b.ang = s.ang(); b.sec = s.sec();
        return b;
    }

    Mob addMob(Spawn s) {
        Mob m = place(new Mob(), s);
        m.mob = true;
        m.type = s.type();
        m.art = Sprites.MOBS.get(switch (m.type) { case "harbourmaster" -> "bellows"; case "lampwick" -> "lampray"; default -> m.type; });
        switch (m.type) {
            case "drudge" -> { m.hp = 45; m.speed = 95; m.h = 58; }
            case "snapper" -> { m.hp = 28; m.speed = 205; m.h = 28; }
            case "lampray" -> { m.hp = 70; m.speed = 95; m.h = 46; m.r = 16; m.fly = true; m.z += 30; }
            case "bellows" -> { m.hp = 170; m.speed = 70; m.h = 70; m.r = 17; }
            case "urchin" -> { m.hp = 24; m.speed = 235; m.h = 26; m.r = 12; }
            case "stoker" -> { m.hp = 115; m.speed = 80; m.h = 66; m.r = 17; }
            case "harbourmaster" -> { m.hp = 1900; m.speed = 95; m.h = 138; m.r = 34; m.scale = 1.95; m.boss = true; }
            case "lampwick" -> { m.hp = 2300; m.speed = 120; m.h = 120; m.r = 40; m.scale = 2.6; m.fly = m.boss = true; m.z += 30; }
            case "fathom" -> { m.hp = 6500; m.speed = 62; m.h = 235; m.r = 66; m.boss = true; }
            default -> { m.hp = 1300; m.speed = 115; m.h = 112; m.r = 32; m.boss = true; }
        }
        if (skill == 0) m.hp *= 0.75;
        m.maxHp = m.hp;
        for (Spawn o : lv.spawns) if (o.type().equals(m.type)) m.home = o.sec();
        if (skill == 2) m.speed *= 1.2;
        m.think = rnd.nextDouble();
        mobs.add(m);
        return m;
    }

    // ------------------------------------------------------------------ helpers

    void say(String s) { msg = s; msgT = 4; }

    void sound(String n, double x, double y, double vol) {
        double dx = x - p.x, dy = y - p.y, d = Math.hypot(dx, dy);
        double v = vol * Math.max(0, 1 - d / 1300) / (1 + d / 260);
        if (v < 0.01) return;
        double side = d < 1 ? 0 : (dx * Math.sin(p.ang) - dy * Math.cos(p.ang)) / d;
        Audio.play(n, v, side * Math.min(0.75, d / 200), 0.94 + rnd.nextDouble() * 0.12);
    }

    private void here(String n, double vol) { Audio.play(n, vol, 0, 0.97 + rnd.nextDouble() * 0.06); }

    private static double norm(double a) { return Math.atan2(Math.sin(a), Math.cos(a)); }

    private double r(double a) { return (rnd.nextDouble() * 2 - 1) * a; }

    // ------------------------------------------------------------------ physics

    private final List<Sector> touch = new ArrayList<>();

    private boolean passable(Body b, Wall w, double cx, double cy) {
        Sector n = w.next;
        if (n == null || w.shut()) return false;
        double nf = n.floorAt(cx, cy), nc = n.ceilAt(cx, cy);
        if (nf > b.z + STEP || nc - Math.max(nf, b.z) < b.h) return false;
        if (b instanceof Mob m && !m.fly) return nf > b.z - 70 && n.damage == 0 && (!m.boss || !n.wade && (n == m.home || n.parent == m.home) && nf <= m.home.floor + 24);
        return true;
    }

    /** Move the body's centre to (nx,ny), pushing it out of walls; records ground and roof under its footprint. */
    private void stepTo(Body b, double nx, double ny) {
        b.hitWall = false;
        for (int it = 0; it < 5; it++) {
            boolean moved = false;
            touch.clear();
            touch.add(b.sec);
            double g = -1e9, c = 1e9;
            for (int i = 0; i < touch.size(); i++) {
                Sector s = touch.get(i);
                for (Wall w : s.walls) {
                    double u = Math.max(0, Math.min(w.len, (nx - w.x1) * w.ex + (ny - w.y1) * w.ey));
                    double cx = w.x1 + w.ex * u, cy = w.y1 + w.ey * u, dx = nx - cx, dy = ny - cy, d = Math.hypot(dx, dy);
                    if (d >= b.r - 1e-6) continue;
                    if (passable(b, w, cx, cy)) {
                        if (!touch.contains(w.next)) touch.add(w.next);
                        g = Math.max(g, w.next.floorAt(cx, cy));
                        c = Math.min(c, w.next.ceilAt(cx, cy));
                        continue;
                    }
                    if (s != b.sec && w.next == b.sec) continue;
                    if (d < 1e-6) { dx = -w.ey; dy = w.ex; d = 1; nx += dx * b.r; ny += dy * b.r; }
                    else { nx = cx + dx / d * b.r; ny = cy + dy / d * b.r; }
                    moved = b.hitWall = true;
                }
            }
            if (!moved || it == 4) { b.ground = g; b.roof = c; break; }
        }
        Sector s = lv.locate(b.sec, nx, ny, 2);
        if (s == null) { nx = b.x; ny = b.y; s = b.sec; b.hitWall = true; }
        b.sec = s;
        b.x = nx; b.y = ny;
        b.ground = Math.max(b.ground, s.floorAt(nx, ny));
        b.roof = Math.min(b.roof, s.ceilAt(nx, ny));
    }

    private void move(Body b, double dt) {
        double dx = b.vx * dt, dy = b.vy * dt;
        int n = 1 + (int) (Math.hypot(dx, dy) / (b.r * 0.4));
        for (int i = 0; i < n; i++) {
            double nx = b.x + dx / n, ny = b.y + dy / n;
            for (Body o : solids) {
                if (o == b || o.gone) continue;
                double rr = b.r + o.r, ox = nx - o.x, oy = ny - o.y, d2 = ox * ox + oy * oy;
                if (d2 >= rr * rr || b.z >= o.z + o.h || o.z >= b.z + b.h) continue;
                double cur = (b.x - o.x) * (b.x - o.x) + (b.y - o.y) * (b.y - o.y);
                if (d2 > cur + 1e-9) continue;       // already separating
                double d = Math.sqrt(d2);
                if (d < 1e-3) continue;
                nx = o.x + ox / d * rr; ny = o.y + oy / d * rr;
                b.hitWall = true;
            }
            stepTo(b, nx, ny);
        }
        boolean was = b.onGround;
        if (b.fly) {
            b.z = Math.max(b.ground + 6, Math.min(b.roof - b.h, b.z + b.vz * dt));
            return;
        }
        if (was && b.vz <= 0 && b.z > b.ground && b.z - b.ground <= STEP + 1) b.z = b.ground;
        if (b.z > b.ground + 1e-6 || b.vz > 0) {
            b.vz -= GRAV * dt;
            b.z += b.vz * dt;
            b.onGround = false;
            if (b.z + b.h > b.roof) { b.z = Math.max(b.ground, b.roof - b.h); if (b.vz > 0) b.vz = 0; }
        }
        if (b.z <= b.ground) {
            if (b instanceof Player && b.ground > b.z) p.stepUp = Math.min(30, p.stepUp + b.ground - b.z);
            b.z = b.ground;
            if (!b.onGround && b instanceof Player && b.vz < -330) {
                here("thwack", 0.35);
                if (b.vz < -640) hurtPlayer((-b.vz - 640) * 0.12, "GRAVITY");
            }
            b.vz = 0;
            b.onGround = true;
        }
    }

    private final List<Body> solids = new ArrayList<>();

    // ------------------------------------------------------------------ tick

    void tick(double dt, Ctl c) {
        time += dt;
        flash = Math.max(0, flash - dt * 6);
        msgT -= dt;
        bigT -= dt;
        solids.clear();
        if (!p.dead) solids.add(p);
        for (Mob m : mobs) if (m.st != St.DEAD) solids.add(m);
        for (Prop b : props) if (b.r > 0 && !b.type.equals("bottle")) solids.add(b);
        movers(dt);
        supply(dt);
        player(dt, c);
        for (int i = 0; i < mobs.size(); i++) mob(mobs.get(i), dt);
        for (int i = 0; i < shots.size(); i++) shot(shots.get(i), dt);
        shots.removeIf(s -> s.gone);
        for (Prop b : props) {
            b.t += dt;
            if (b.type.equals("barrel") && b.hp <= 0 && b.hp > -1e8) { b.hp += 0; if ((b.vz += dt) > 0.12) { b.gone = true; explode(b.x, b.y, b.z + 18, b.sec, 170, 95, null); } }
        }
        props.removeIf(b -> b.gone);
        for (Item i : items) item(i, dt);
        items.removeIf(i -> i.gone);
        for (Fx f : fx) fxTick(f, dt);
        fx.removeIf(f -> f.gone);
        noise = -1;
        if (p.sec.checkpoint && !p.dead && !finished) {   // last, so the snapshot is a whole tick
            p.sec.checkpoint = false;
            checkpoint = SaveGame.save(this);
            freshCheckpoint = true;
            big = "CHECKPOINT"; bigT = 1.8;
            here("key", 0.5);
        }
    }

    // ------------------------------------------------------------------ doors, lifts, lights, scripts

    private void movers(double dt) {
        for (Sector s : lv.sectors) {
            if (s.flicker) s.light = s.baseLight * (Math.sin(time * 9 + s.id) + Math.sin(time * 23.7) > 1.1 ? 0.45 : 1);
            if (s.pulse) s.light = s.baseLight * (0.85 + 0.2 * Math.sin(time * 3 + s.id));
            Mover m = s.mover;
            if (m == null) continue;
            switch (m.kind) {
                case DOOR -> {
                    if (s.ceil != m.target) {
                        if (m.target < s.ceil && occupied(s)) { m.target = m.hi; m.wait = 2; }
                        s.ceil = toward(s.ceil, m.target, m.speed * dt);
                    } else if (s.ceil == m.hi && !m.stay && (m.wait -= dt) <= 0) {
                        if (occupied(s)) m.wait = 1;
                        else { m.target = m.lo; if (!m.quiet) sound("door", s.cx(), s.cy(), 0.7); }
                    }
                }
                case LIFT -> s.floor = toward(s.floor, m.target, m.speed * 0.8 * dt);
                case CRUSHER -> {
                    if (s.ceil == m.target) {
                        if ((m.wait -= dt) <= 0) { m.target = m.target == m.lo ? m.hi : m.lo; m.wait = 0.8; }
                        else if (m.wait > 0.75 && s.ceil == m.lo) { sound("crush", s.cx(), s.cy(), 0.9); m.wait = 0.75; }
                    }
                    s.ceil = toward(s.ceil, m.target, (m.target == m.lo ? 420 : 90) * dt);
                }
            }
        }
        for (Sector s : lv.sectors) for (Wall w : s.walls) if (w.gate != null) w.lift = toward(w.lift, w.liftTo, dt * 0.6);
    }

    private static double toward(double a, double b, double d) { return a < b ? Math.min(b, a + d) : Math.max(b, a - d); }

    private boolean occupied(Sector s) {
        for (Body b : solids) {
            if (b.x + b.r < s.x0 || b.x - b.r > s.x1 || b.y + b.r < s.y0 || b.y - b.r > s.y1) continue;
            if (b.sec == s) return true;
            for (Wall w : s.walls) if (w.next == b.sec && Level.segDist(w, b.x, b.y) < b.r) return true;
        }
        return false;
    }

    private boolean open(Sector s, boolean byPlayer) {
        Mover m = s.mover;
        if (m.crack) { if (byPlayer) say("CRACKED ALL THE WAY THROUGH. SOMETHING LOUD WOULD FINISH IT."); return false; }
        if (m.key != null && !p.keys.contains(m.key)) {
            if (byPlayer) { say(m.key.equals("brass") ? "LOCKED. IT WANTS A BRASS KEY." : "FROZEN SHUT. NEEDS THE BLUE VALVE KEY."); here("locked", 0.7); }
            return false;
        }
        if (m.target != m.hi) { m.target = m.hi; sound(m.quiet ? "crush" : "door", s.cx(), s.cy(), 0.8); }
        m.wait = 4;
        return true;
    }

    private void toggleLift(Sector s) {
        Mover m = s.mover;
        if (s.floor != m.target) return;
        m.target = m.target == m.lo ? m.hi : m.lo;
        sound("lift", s.cx(), s.cy(), 0.9);
    }

    private void use() {
        double dx = Math.cos(p.ang), dy = Math.sin(p.ang);
        for (Prop b : props) {
            double d = Math.hypot(b.x - p.x, b.y - p.y);
            if (d < 64 && Math.abs(b.z - p.z) < 60 && ((b.x - p.x) * dx + (b.y - p.y) * dy) / Math.max(1, d) > 0.75 && useProp(b)) return;
        }
        Hit h = lv.trace(p.sec, p.x, p.y, p.z + p.h * 0.6, dx, dy, 0, 110, true);
        if (h.dist < 76 && h.wall != null) {
            double u = h.wall.along(h.x, h.y);
            for (Decal d : h.wall.decals) if (d.action != null && Math.abs(u - d.u) < d.w) {
                if (d.on) return;
                d.on = true;
                here("switch", 0.9);
                run(d.action.replace('_', ' '));
                return;
            }
            Sector n = h.wall.next;
            if (n != null && n.mover != null) {
                if (n.mover.kind == Mover.Kind.DOOR) { open(n, true); return; }
                if (n.mover.kind == Mover.Kind.LIFT) { toggleLift(n); return; }
            }
        }
        if (h.sec.mover != null && h.sec.mover.kind == Mover.Kind.LIFT) { toggleLift(h.sec); return; }
        if (p.sec.mover != null && p.sec.mover.kind == Mover.Kind.LIFT) { toggleLift(p.sec); return; }
        // a slit of light under an opening door also counts as the door
        if (h.sec.mover != null && h.sec.mover.kind == Mover.Kind.DOOR) { open(h.sec, true); return; }
        for (Mob m : mobs) if (m.st == St.DEAD && Math.hypot(m.x - p.x, m.y - p.y) < 40) { say("NOPE. NOT CHECKING THOSE POCKETS."); return; }
    }

    private boolean useProp(Prop b) {
        switch (b.type) {
            case "toilet" -> {
                here("flush", 0.8);
                if (b.uses++ == 0) { heal(5, 100); say("EVEN HAUNTED PLUMBING IS A COMFORT. +5"); } else say("THE SEA GIVES IT RIGHT BACK.");
            }
            case "jukebox" -> { here("clank", 0.8); say(b.uses++ % 2 == 0 ? "B-9: \"LOW TIDE LULLABY\". SAME AS EVERY OTHER BUTTON." : "IT ATE YOUR COIN. MONSTERS EVERYWHERE."); }
            case "brew" -> {
                if (b.uses < 3 && p.hp < 100) { b.uses++; heal(15, 100); here("steam", 0.9); say("BREAK ROOM COFFEE. TECHNICALLY A LIQUID. +15"); }
                else { here("locked", 0.5); say(b.uses < 3 ? "SAVE IT FOR WHEN IT HURTS." : "OUT OF ORDER, LIKE EVERYTHING ELSE HERE."); }
            }
            case "clerk" -> say("HE CLOCKED OUT EARLY.");
            default -> { return false; }
        }
        return true;
    }

    void run(String script) {
        for (String a : script.split(";")) {
            String v = a.substring(a.indexOf(':') + 1);
            switch (a.substring(0, a.indexOf(':'))) {
                case "msg" -> say(v);
                case "music" -> Audio.music(v.equals("boss") ? Campaign.bossMusic(level) : v);
                case "gate" -> {
                    for (Sector s : lv.sectors) for (Wall w : s.walls) if (v.equals(w.gate)) w.liftTo = 1;
                    here("gate", 0.9);
                    say("A GATE RATTLES OPEN.");
                }
                case "light" -> { Sector s = lv.need(v); s.scrollX = s.scrollY = 0; }
                case "spawn" -> {
                    for (Spawn s : lv.spawns) if (v.equals(s.group())) {
                        Mob m = addMob(s);
                        wake(m, m.boss);
                        puff(m.x, m.y, m.z + 20, m.sec, 14);
                        sound("fizz", m.x, m.y, 1);
                    }
                }
                default -> throw new IllegalArgumentException("script " + a);
            }
        }
    }

    // ------------------------------------------------------------------ player

    private void heal(double n, double max) { p.hp = Math.max(p.hp, Math.min(max, p.hp + n)); }

    private void player(double dt, Ctl c) {
        p.hurtT -= dt; p.grinT -= dt; p.pickT -= dt;
        p.shake = Math.max(0, p.shake - dt * 2.5);
        p.stepUp = Math.max(0, p.stepUp - (p.stepUp * 9 + 10) * dt);
        if (p.dead) {
            p.deadT += dt;
            p.eye = Math.max(10, p.eye - dt * 60);
            p.roll = Math.min(1, p.roll + dt * 2);
            p.vx *= Math.exp(-4 * dt); p.vy *= Math.exp(-4 * dt);
            p.h = 12;
            move(p, dt);
            return;
        }
        p.ang = norm(p.ang + c.yaw);
        p.pitch = Math.max(-230, Math.min(230, p.pitch + c.pitch));
        // crouch and stand
        boolean cr = c.crouch || p.crouch && p.roof - p.z < 56;
        p.crouch = cr;
        p.h = cr ? 30 : 56;
        p.eye += ((cr ? 24 : 48) - p.eye) * Math.min(1, dt * 12);
        double sp = cr ? 120 : c.walk ? 160 : 310;
        boolean wading = p.sec.wade && p.z <= p.ground + 2;
        if (wading) sp *= 0.6;
        double l = Math.hypot(c.fwd, c.side), f = l > 1 ? c.fwd / l : c.fwd, s = l > 1 ? c.side / l : c.side;
        double wx = (Math.cos(p.ang) * f + Math.sin(p.ang) * s) * sp, wy = (Math.sin(p.ang) * f - Math.cos(p.ang) * s) * sp;
        if (p.onGround) { wx += p.sec.scrollX; wy += p.sec.scrollY; }
        double acc = p.onGround ? p.sec.icy ? 2.6 : 12 : 2.5, k = 1 - Math.exp(-acc * dt);
        p.vx += (wx - p.vx) * k; p.vy += (wy - p.vy) * k;
        if (c.jump && p.onGround && !cr) { p.vz = 300; p.onGround = false; here("jump", 0.5); }
        move(p, dt);
        double v = Math.hypot(p.vx - (p.onGround ? p.sec.scrollX : 0), p.vy - (p.onGround ? p.sec.scrollY : 0));
        if (p.onGround && v > 40) {
            p.bob += dt * v * 0.034;
            if ((p.stepT += dt * v) > 105) { p.stepT = 0; here(wading ? "splash" : "step", wading ? 0.7 : 0.8); }
        }
        if (p.sec.damage > 0 && p.z <= p.sec.floorAt(p.x, p.y) + 2) { hurtPlayer(p.sec.damage * dt * 2, "THE HOT BRINE"); if (rnd.nextDouble() < dt * 6) here("steam", 0.6); }
        if (p.roof - p.ground < p.h - 1 && p.z + p.h > p.roof) {
            if (p.roof - p.ground < 28) hurtPlayer(dt * 260, "HEAVY MACHINERY");
            else { p.crouch = true; p.h = 28; }
        }
        // sector events
        if (p.sec.onEnter != null) { String e = p.sec.onEnter; p.sec.onEnter = null; run(e); }
        if (p.sec.secret && !p.sec.found && p.z < p.sec.floorAt(p.x, p.y) + 4) {
            p.sec.found = true; secrets++; here("secret", 0.9); big = "A SECRET PLACE"; bigT = 2.5;
        }
        if (p.sec.exit) { if (exitOpen()) finished = true; else if (msgT < 1) say(level == 0 ? "THE BOAT'S CHAINED UP. THE FOREMAN HAS THE ONLY OPINION THAT COUNTS." : "NOT YET. SOMETHING BIG STILL HAS AN OPINION."); }
        for (Item i : items) if (!i.gone && Math.hypot(i.x - p.x, i.y - p.y) < 36 && i.z < p.z + 58 && i.z > p.z - 26) take(i);
        if (c.use) use();
        weapon(dt, c);
    }

    private void take(Item i) {
        String s = null, snd = "item";
        switch (i.type) {
            case "sardines" -> { if (p.hp < 100) { heal(10, 100); s = "SARDINES. STILL IN DATE. +10"; } }
            case "thermos" -> { if (p.hp < 100) { heal(25, 100); s = "SOMEBODY'S HOT SOUP. YOURS NOW. +25"; } }
            case "medkit" -> { if (p.hp < 150) { heal(50, 150); s = "FIRST AID CASE. +50"; } }
            case "vest" -> { if (p.armor < 100) { p.armor = Math.min(100, p.armor + 50); s = "BRASS DIVING VEST. +50 ARMOR"; snd = "clank"; } }
            case "rivets" -> { if (ammo(1, 24)) { s = "BOX OF RIVETS"; snd = "ammo"; } }
            case "shells" -> { if (ammo(2, 8)) { s = "SCATTERGUN SHELLS"; snd = "ammo"; } }
            case "cells" -> { if (ammo(3, 60)) { s = "WELDER BATTERY"; snd = "ammo"; } }
            case "charges" -> { if (ammo(4, 3)) { s = "BLASTING CHARGES"; snd = "ammo"; gun(4); } }
            case "harpoons" -> { if (ammo(5, 4)) { s = "HARPOONS"; snd = "ammo"; } }
            case "gun2" -> { ammo(2, 10); gun(2); s = "TWIN-PIPE SCATTERGUN! PLUMBING WITH INTENT."; snd = "weapon"; }
            case "gun3" -> { ammo(3, 100); gun(3); s = "ARC WELDER! TIME TO JOIN A FEW THINGS."; snd = "weapon"; }
            case "gun5" -> { ammo(5, 6); gun(5); s = "HARPOON LAUNCHER! THIS ONE'S FOR MANAGEMENT."; snd = "weapon"; }
            case "brass", "blue" -> { p.keys.add(i.type); snd = "key"; s = i.type.equals("brass") ? "BRASS KEY" : "BLUE VALVE KEY"; }
            default -> throw new IllegalStateException(i.type);
        }
        if (s == null) return;
        i.gone = true;
        say(s);
        p.pickT = 0.25;
        if (snd.equals("weapon") || snd.equals("key")) p.grinT = 2;
        here(snd, 0.8);
        String e = lv.onTake.remove(i.type);
        if (e != null) run(e);
    }

    private boolean ammo(int g, int n) {
        if (p.ammo[g] >= MAX[g]) return false;
        p.ammo[g] = Math.min(MAX[g], p.ammo[g] + n);
        return true;
    }

    private void gun(int g) { if (!p.guns[g]) { p.guns[g] = true; if (g != 4) p.want = g; } }

    private boolean usable(int g) { return p.guns[g] && (g == 0 || p.ammo[g] > 0); }

    private void weapon(double dt, Ctl c) {
        if (c.weapon >= 0 && c.weapon < 6 && p.guns[c.weapon]) {
            if (usable(c.weapon)) p.want = c.weapon; else say(GUN[c.weapon] + ": EMPTY");
        }
        for (int i = 0, g = p.want; c.cycle != 0 && i < 6; i++) { g = Math.floorMod(g + Integer.signum(c.cycle), 6); if (usable(g)) { p.want = g; break; } }
        if (p.seq < 0) {
            if (p.want != p.gun) {
                if ((p.raise -= dt * 6) <= 0) { p.gun = p.want; p.raise = 0; }
                return;
            }
            p.raise = Math.min(1, p.raise + dt * 6);
            if (p.raise < 1) return;
            if (!usable(p.gun)) { for (int g : new int[]{2, 3, 5, 1, 0}) if (usable(g)) { p.want = g; break; } return; }
            if (!c.fire) return;
            p.seq = 0;
            p.seqT = 0;
            if (p.gun == 0) here("swing", 0.8);
            if (p.gun == 4) here("fuse", 0.8);
            if (FIRE_AT[p.gun] == 0) fire();
            return;
        }
        p.seqT += dt;
        while (p.seq >= 0 && p.seqT >= DUR[p.gun][p.seq]) {
            p.seqT -= DUR[p.gun][p.seq];
            if (++p.seq >= SEQ[p.gun].length) { p.seq = -1; break; }
            if (p.seq == FIRE_AT[p.gun]) fire();
            if (p.gun == 2 && p.seq == 2) here("reload", 0.8);
        }
    }

    Tex gunFrame() { return Sprites.GUNS[p.gun][p.seq < 0 ? p.gun == 4 && p.ammo[4] == 0 ? 3 : 0 : SEQ[p.gun][p.seq]]; }

    private void fire() {
        if (p.gun > 0) p.ammo[p.gun]--;
        double px = p.x, py = p.y, pz = p.z + p.eye - 4;
        double slope = p.pitch / Renderer.K;
        switch (p.gun) {
            case 0 -> {
                Mob best = null;
                double bd = 72;
                for (Mob m : mobs) if (m.st != St.DEAD) {
                    double d = Math.hypot(m.x - px, m.y - py) - m.r;
                    if (d < bd && Math.abs(norm(Math.atan2(m.y - py, m.x - px) - p.ang)) < 0.6 && m.z < p.z + 80 && m.z + m.h > p.z - 20) { bd = d; best = m; }
                }
                if (best != null) { hurt(best, 24 + rnd.nextInt(10), p.x, p.y, false); here("thwack", 1); blood(best.x, best.y, best.z + best.h * 0.6, best.sec, 6); }
                else bullet(p, px, py, pz, p.ang, slope, 70, 20, true);
                noise = 200;
            }
            case 1 -> { bullet(p, px, py, pz, p.ang + r(0.008), slope + r(0.008), 2400, 13, false); muzzle(0.35, "rivet", 0.8); casing(); }
            case 2 -> { for (int i = 0; i < 9; i++) bullet(p, px, py, pz, p.ang + r(0.075), slope + r(0.055), 1800, 11, false); muzzle(0.75, "scatter", 1); p.shake = 0.5; p.vx -= Math.cos(p.ang) * 70; p.vy -= Math.sin(p.ang) * 70; }
            case 3 -> { arc(px, py, pz, slope); muzzle(0.3, "arc", 0.75); }
            case 4 -> { Shot s = launch(p, "charge", Sprites.get("charge"), pz, 520, slope + 0.25, 100); s.life = 1.6; s.vx += p.vx * 0.5; s.vy += p.vy * 0.5; here("swing", 0.5); }
            default -> { launch(p, "harpoon", Sprites.get("bolt"), pz - 4, 950, slope, 120).glow = false; muzzle(0.6, "harpoon", 1); p.shake = 0.4; }
        }
    }

    private void muzzle(double f, String snd, double v) { flash = Math.max(flash, f); here(snd, v); noise = 900; }

    private void casing() {
        Fx f = part("shell", p.x + Math.cos(p.ang) * 14 + Math.sin(p.ang) * 7, p.y + Math.sin(p.ang) * 14 - Math.cos(p.ang) * 7, p.z + p.eye - 9, p.sec);
        f.vx = Math.sin(p.ang) * 80 + r(20); f.vy = -Math.cos(p.ang) * 80 + r(20); f.vz = 120; f.life = 4;
    }

    private Shot launch(Body from, String type, Tex t, double z, double speed, double slope, double dmg) {
        Shot s = new Shot();
        s.owner = from; s.type = type; s.tex = t; s.dmg = dmg;
        s.sec = from.sec; s.x = from.x; s.y = from.y; s.z = z; s.ang = from.ang;
        double n = Math.sqrt(1 + slope * slope);
        s.vx = Math.cos(from.ang) * speed / n; s.vy = Math.sin(from.ang) * speed / n; s.vz = slope * speed / n;
        s.r = 5; s.h = 8;
        shots.add(s);
        return s;
    }

    /** First body the segment meets before {@code max}; its distance is left in {@link #bodyDist}. */
    private Body firstBody(Body ignore, double x, double y, double z, double dx, double dy, double dz, double max, double fat) {
        Body best = null;
        bodyDist = max;
        double hl = Math.hypot(dx, dy);
        if (hl < 1e-6) return null;
        for (int pass = 0; pass < 2; pass++)
            for (Body b : pass == 0 ? solids : props) {
                if (b == ignore || b.gone || b.r == 0 || b instanceof Mob m && m.st == St.DEAD) continue;
                if (b instanceof Mob && ignore instanceof Mob) continue;
                double t = ((b.x - x) * dx + (b.y - y) * dy) / (hl * hl);
                double off = Math.abs((b.x - x) * dy - (b.y - y) * dx) / hl, rr = b.r + fat;
                if (off > rr) continue;
                t -= Math.sqrt(rr * rr - off * off) / hl;
                if (t < -rr / hl || t >= bodyDist) continue;
                double hz = z + dz * Math.max(0, t);
                if (hz < b.z - fat || hz > b.z + b.h + fat) continue;
                if (t < 0) t = 0;
                bodyDist = t;
                best = b;
            }
        return best;
    }

    private double bodyDist;

    private void bullet(Body from, double x, double y, double z, double ang, double slope, double range, double dmg, boolean melee) {
        double n = Math.sqrt(1 + slope * slope), dx = Math.cos(ang) / n, dy = Math.sin(ang) / n, dz = slope / n;
        Hit h = lv.trace(from.sec, x, y, z, dx, dy, dz, range, false);
        Body b = firstBody(from, x, y, z, dx, dy, dz, h.dist, from == p ? 3 : 0);
        double end = b != null ? bodyDist : h.dist;
        for (Wall g : h.glass) if (glassDist(g, x, y, dx, dy) < end) shatter(g);
        double hx = x + dx * (end - 2), hy = y + dy * (end - 2), hz = z + dz * (end - 2);
        if (b instanceof Mob m) { hurt(m, dmg * (0.8 + rnd.nextDouble() * 0.4), from.x, from.y, false); blood(hx, hy, hz, m.sec, 3); }
        else if (b instanceof Prop q) hitProp(q, dmg, hx, hy, hz);
        else if (b == p) hurtPlayer(dmg, from instanceof Mob m ? name(m) : "?");
        else if (h.kind != Hit.Kind.NONE && h.kind != Hit.Kind.SKY) {
            for (int i = 0; i < 2; i++) { Fx f = part(i == 0 ? "ember" : "debris", hx, hy, hz, h.sec); f.vx = -dx * 60 + r(60); f.vy = -dy * 60 + r(60); f.vz = r(70) + 40; }
            if (h.wall != null) mark(h.wall, h.x, h.y, h.z, melee ? "scorch" : "hole", melee ? 10 : 5);
            if (melee) { here("clank", 0.8); if (h.wall != null && h.wall.next != null && h.wall.next.mover != null && h.wall.next.mover.crack) say("SOLID ICE. IT NEEDS A BIGGER BANG."); }
            else if (rnd.nextInt(3) == 0) sound("ping", hx, hy, 0.6);
        }
    }

    private static double glassDist(Wall w, double x, double y, double dx, double dy) {
        double wx = w.x2 - w.x1, wy = w.y2 - w.y1, den = dx * wy - dy * wx;
        return den == 0 ? 1e9 : ((w.x1 - x) * wy - (w.y1 - y) * wx) / den;
    }

    private void shatter(Wall w) {
        if (w.mask == null) return;
        w.mask = w.twin.mask = null;
        w.blocks = w.twin.blocks = false;
        double mx = (w.x1 + w.x2) / 2, my = (w.y1 + w.y2) / 2;
        sound("glass", mx, my, 1);
        double z0 = Math.max(w.sec.floorAt(mx, my), w.next.floorAt(mx, my)), z1 = Math.min(w.sec.ceilAt(mx, my), w.next.ceilAt(mx, my));
        for (int i = 0; i < 40; i++) {
            double u = rnd.nextDouble() * w.len;
            Fx f = part("shard", w.x1 + w.ex * u - w.ey * 2, w.y1 + w.ey * u + w.ex * 2, z0 + (z1 - z0) * rnd.nextDouble(), w.sec);
            f.vx = r(110); f.vy = r(110); f.vz = r(90); f.life = 2 + rnd.nextDouble() * 2;
        }
    }

    private void arc(double x, double y, double z, double slope) {
        double ang = p.ang;
        Mob t = null;
        double bd = 460;
        for (Mob m : mobs) if (m.st != St.DEAD) {   // current finds its own way to ground
            double d = Math.hypot(m.x - x, m.y - y), a = Math.abs(norm(Math.atan2(m.y - y, m.x - x) - p.ang));
            if (d < bd && a < 0.2 + 12 / d && Math.abs((m.z + m.h * 0.5 - z) / d - slope) < 0.3 + m.h * 0.5 / d && lv.sees(p.sec, x, y, z, m.x, m.y, m.z + m.h * 0.6)) { bd = d; t = m; }
        }
        double ex, ey, ez;
        if (t != null) { ex = t.x; ey = t.y; ez = t.z + t.h * 0.6; hurt(t, 8 + rnd.nextInt(5), x, y, false); }
        else {
            double n = Math.sqrt(1 + slope * slope), dx = Math.cos(ang) / n, dy = Math.sin(ang) / n, dz = slope / n;
            Hit h = lv.trace(p.sec, x, y, z, dx, dy, dz, 420, false);
            Body b = firstBody(p, x, y, z, dx, dy, dz, h.dist, 3);
            double e = b != null ? bodyDist : h.dist;
            if (b instanceof Prop q) hitProp(q, 9, x + dx * e, y + dy * e, z + dz * e);
            for (Wall g : h.glass) shatter(g);
            ex = x + dx * e; ey = y + dy * e; ez = z + dz * e;
        }
        double sx = x + Math.cos(ang) * 20 + Math.sin(ang) * 5, sy = y + Math.sin(ang) * 20 - Math.cos(ang) * 5, sz = z - 7;
        int n = (int) Math.max(6, Math.hypot(ex - sx, ey - sy) / 11);
        for (int i = 1; i <= n; i++) {
            double u = i / (double) n, w = Math.sin(u * Math.PI) * 9;
            Fx f = part("arc", sx + (ex - sx) * u + r(w), sy + (ey - sy) * u + r(w), sz + (ez - sz) * u + r(w), p.sec);
            f.life = 0.05; f.grav = 0; f.vx = f.vy = f.vz = 0; f.sleep = true;
        }
        Fx f = part("arcball", ex, ey, ez - 10, p.sec);
        f.life = 0.06; f.glow = true; f.sleep = true;
    }

    // ------------------------------------------------------------------ damage

    static final Map<String, String> NAMES = Map.of("drudge", "A DRUDGE", "snapper", "A SNAPPER", "lampray", "A LAMPRAY", "bellows", "A BELLOWS DIVER", "stoker", "A STOKER",
            "urchin", "A ROLLING URCHIN", "foreman", "THE FOREMAN", "harbourmaster", "THE HARBOURMASTER", "lampwick", "OLD LAMPWICK", "fathom", "MOTHER FATHOM");

    static String name(Mob m) { return NAMES.get(m.type); }


    void hurtPlayer(double d, String by) {
        if (p.dead || god) return;
        d *= skill == 0 ? 0.55 : skill == 1 ? 1 : 1.5;
        double a = Math.min(p.armor, d * 0.5);
        p.armor -= a;
        p.hp -= d - a;
        if (p.hurtT < 0.1 || d > 5) { if (p.hurtT < 0.15) here("hurt", 0.8); p.hurtT = 0.45; }
        if (d > 5) p.shake = Math.min(1, p.shake + d * 0.015);
        if (p.hp <= 0) { p.hp = 0; p.dead = true; p.killer = by; here("die", 1); p.seq = -1; }
    }

    private static final String[] QUIPS = {"THAT'S A WRAP, DOCKSIDE.", "CLOCK OUT, SLIMEBALL.", "FILLETED.", "AND THAT'S WHY WE WEAR HARD HATS.", "CATCH OF THE DAY.", "GRIEVANCE FILED.", "BACK TO THE BUCKET."};

    private void hurt(Mob m, double d, double fx, double fy, boolean blast) {
        if (m.st == St.DEAD) return;
        m.hp -= d;
        double a = Math.atan2(m.y - fy, m.x - fx), k = Math.min(220, d * 3) * (m.boss ? 0.1 : 1);
        m.vx += Math.cos(a) * k; m.vy += Math.sin(a) * k;
        if (m.hp <= 0) {
            kills++;
            m.st = St.DEAD;
            m.t = 0;
            m.fly = false;
            m.onGround = false;
            sound(m.type + "_die", m.x, m.y, 1);
            if (m.type.equals("urchin")) { m.gone = true; explode(m.x, m.y, m.z + 12, m.sec, 90, 24, m); return; }
            if (!m.boss && (m.hp < -45 || blast && m.hp < -10)) {
                m.gone = true;
                sound("splat", m.x, m.y, 1);
                for (int i = 0; i < 9; i++) { Fx f = part("gib" + i % 3, m.x + r(8), m.y + r(8), m.z + m.h * rnd.nextDouble(), m.sec); f.vx = Math.cos(a) * 90 + r(170); f.vy = Math.sin(a) * 90 + r(170); f.vz = 130 + rnd.nextDouble() * 220; f.life = 9; f.bounce = 0.35; }
                blood(m.x, m.y, m.z + m.h / 2, m.sec, 26);
            } else blood(m.x, m.y, m.z + m.h / 2, m.sec, 10);
            if (m.boss) {
                bossDead = true;
                big = name(m) + " IS RETIRED"; bigT = 5;
                say(level == 0 ? "THE BOAT'S YOURS. EAST END OF THE JETTY." : m.type.equals("fathom") ? "THE SEA LETS GO. THE WAY OUT IS LIT." : "THE WAY OUT IS CLEAR.");
                p.grinT = 5;
                for (Mob o : mobs) if (o != m && o.st != St.DEAD && (o.sec.sky || o.sec == m.home)) hurt(o, 500, m.x, m.y, true);
            } else if (rnd.nextInt(7) == 0) { say(QUIPS[rnd.nextInt(QUIPS.length)]); p.grinT = 1.5; }
            // bodies of the armed give a little something back
            if (m.type.equals("drudge") && rnd.nextInt(3) == 0) drop("rivets", m); else if (m.type.equals("bellows")) drop("shells", m);
            return;
        }
        if (m.st == St.IDLE) wake(m, true);
        double chance = m.boss ? d > 80 ? 0.12 : 0 : m.type.equals("bellows") ? 0.18 : 0.45;
        if (rnd.nextDouble() < chance && m.st != St.PAIN) { m.st = St.PAIN; m.t = 0.28; sound(m.type + "_pain", m.x, m.y, 0.9); }
    }

    private void drop(String type, Mob m) {
        Item i = new Item();
        i.type = type; i.x = m.x + r(6); i.y = m.y + r(6); i.sec = lv.locate(m.sec, i.x, i.y, 1);
        if (i.sec == null) { i.sec = m.sec; i.x = m.x; i.y = m.y; }
        i.z = m.z + 10;
        items.add(i);
    }

    private void hitProp(Prop q, double d, double x, double y, double z) {
        if (q.type.equals("bottle")) { q.gone = true; sound("glass", x, y, 0.6); for (int i = 0; i < 8; i++) { Fx f = part("shard", q.x, q.y, q.z + 6, q.sec); f.vx = r(80); f.vy = r(80); f.vz = 60 + r(50); } return; }
        for (int i = 0; i < 3; i++) { Fx f = part("ember", x, y, z, q.sec); f.vx = r(80); f.vy = r(80); f.vz = 40 + r(60); }
        if (q.type.equals("barrel")) { if (q.hp > 0 && (q.hp -= d) <= 0) q.vz = 0; else sound("clank", x, y, 0.5); }
        else sound("clank", x, y, 0.5);
    }

    void explode(double x, double y, double z, Sector s, double rad, double dmg, Body owner) {
        Fx b = part(Sprites.BOOM, x, y, z - 62, s);
        b.life = 0.62; b.grav = 0; b.sleep = true; b.light = 3;
        for (int i = 0; i < 16; i++) { Fx f = part(i % 3 == 0 ? "debris" : "ember", x, y, z, s); f.vx = r(300); f.vy = r(300); f.vz = 60 + rnd.nextDouble() * 260; f.life = 1.4; f.bounce = 0.4; }
        for (int i = 0; i < 5; i++) { Fx f = part(Sprites.SMOKE, x + r(30), y + r(30), z + r(14), s); f.life = 1 + rnd.nextDouble(); f.grav = -40; f.vx = r(20); f.vy = r(20); f.vz = 30; }
        sound("boom", x, y, 1.6);
        double pd = Math.hypot(p.x - x, p.y - y);
        if (pd < 700) { flash = Math.max(flash, 0.9 * (1 - pd / 700)); p.shake = Math.max(p.shake, 1 - pd / 700); }
        noise = 1100;
        for (Body o : new ArrayList<>(solids)) {
            double cz = o.z + o.h / 2, d = Math.max(0, Math.sqrt((o.x - x) * (o.x - x) + (o.y - y) * (o.y - y) + (cz - z) * (cz - z)) - o.r);
            if (d > rad || o.gone || !lv.sees(s, x, y, z, o.x, o.y, cz)) continue;
            double k = dmg * (1 - d / rad * 0.8), a = Math.atan2(o.y - y, o.x - x);
            if (o instanceof Mob m) hurt(m, m.boss && owner == m ? 0 : k, x, y, true);
            else if (o == p) { hurtPlayer(k * (owner == p ? 0.5 : 0.7), owner == p ? "YOUR OWN ENTHUSIASM" : owner instanceof Mob m ? name(m) : "A RED BARREL"); p.vx += Math.cos(a) * k * 4; p.vy += Math.sin(a) * k * 4; p.vz += k * 2.2; p.onGround = false; }
            else if (o instanceof Prop q && q.type.equals("barrel") && q.hp > 0) { q.hp = 0; q.vz = 0; }
        }
        for (Sector c : lv.sectors) for (Wall w : c.walls) {
            if (w.next == null) continue;
            double d = Level.segDist(w, x, y), mx = (w.x1 + w.x2) / 2, my = (w.y1 + w.y2) / 2;
            if (d > rad * 0.8) continue;
            if (w.glass && w.mask != null && Math.abs(c.floor - z) < 150) shatter(w);
            Mover m = w.next.mover;
            if (m != null && m.crack && m.target == m.lo && Math.abs(w.next.floor - z) < 100) {
                m.crack = false; m.speed = 900; m.target = m.hi;
                sound("glass", mx, my, 1); sound("crush", mx, my, 1);
                say("THE ICE GIVES WAY.");
                for (int i = 0; i < 40; i++) { Fx f = part("shard", mx + r(8), my + r(26), w.next.floor + rnd.nextDouble() * 90, c); f.vx = r(160); f.vy = r(160); f.vz = r(150); f.life = 4; }
            }
        }
        Hit g = lv.trace(s, x, y, z, 1, 0, 0, 60, false);
        for (int i = 1; i < 4 && g.wall == null; i++) g = lv.trace(s, x, y, z, Math.cos(i * Math.PI / 2), Math.sin(i * Math.PI / 2), 0, 60, false);
        if (g.wall != null) mark(g.wall, g.x, g.y, g.z, "scorch", 64);
    }

    private void mark(Wall w, double x, double y, double z, String tex, double size) {
        if (w.sec.sky && z > w.sec.floor + 360) return;
        Decal d = new Decal();
        d.wall = w; d.u = w.along(x, y); d.z = z; d.w = d.h = size; d.tex = Textures.get(tex);
        w.decals.add(d);
        marks.add(d);
        if (marks.size() > 160) { Decal o = marks.poll(); o.wall.decals.remove(o); }
    }

    private void shot(Shot s, double dt) {
        if ((s.life -= dt) <= 0) {
            s.gone = true;
            if (s.type.equals("charge") || s.type.equals("harpoon") || s.type.equals("bomb")) explode(s.x, s.y, s.z + 4, s.sec, 190, s.dmg, s.owner);
            return;
        }
        boolean lob = s.type.equals("charge") || s.type.equals("bomb");
        if (lob) s.vz -= GRAV * 0.7 * dt;
        double sp = Math.sqrt(s.vx * s.vx + s.vy * s.vy + s.vz * s.vz), d = sp * dt;
        if (sp < 8) return;
        double dx = s.vx / sp, dy = s.vy / sp, dz = s.vz / sp;
        Hit h = lv.trace(s.sec, s.x, s.y, s.z, dx, dy, dz, d + 3, false);
        Body b = firstBody(s.owner, s.x, s.y, s.z, dx, dy, dz, Math.min(d, h.dist), s.r);
        for (Wall g : h.glass) shatter(g);
        if (b != null) {
            s.x += dx * Math.max(0, bodyDist - 2); s.y += dy * Math.max(0, bodyDist - 2); s.z += dz * Math.max(0, bodyDist - 2);
            Sector n = lv.locate(s.sec, s.x, s.y, 2);
            if (n != null) s.sec = n;
            s.gone = true;
            if (lob || s.type.equals("harpoon")) {
                if (b instanceof Mob m && s.type.equals("harpoon")) hurt(m, 60, s.x - dx, s.y - dy, true);
                explode(s.x, s.y, s.z, s.sec, 190, s.dmg, s.owner);
            } else if (b == p) hurtPlayer(s.dmg, s.owner instanceof Mob m ? name(m) : "?");
            else if (b instanceof Prop q) hitProp(q, s.dmg, s.x, s.y, s.z);
            return;
        }
        if (h.kind == Hit.Kind.NONE) {
            s.x += s.vx * dt; s.y += s.vy * dt; s.z += s.vz * dt;
            Sector n = lv.locate(h.sec, s.x, s.y, 1);
            s.sec = n != null ? n : h.sec;
            if (s.type.equals("harpoon") && rnd.nextInt(2) == 0) { Fx f = part(Sprites.SMOKE, s.x, s.y, s.z - 8, s.sec); f.life = 0.5; f.grav = -20; f.vx = f.vy = f.vz = 0; }
            if (s.type.equals("charge") && rnd.nextInt(3) == 0) { Fx f = part("ember", s.x, s.y, s.z + 10, s.sec); f.life = 0.3; }
            return;
        }
        double back = Math.max(0, h.dist - 3);
        s.x += dx * back; s.y += dy * back; s.z += dz * back;
        s.sec = lv.locate(h.sec, s.x, s.y, 2) instanceof Sector q ? q : s.sec;
        if (lob && s.type.equals("charge")) {
            if (h.kind == Hit.Kind.WALL) { double nx = -h.wall.ey, ny = h.wall.ex, dot = s.vx * nx + s.vy * ny; s.vx = (s.vx - 2 * dot * nx) * 0.5; s.vy = (s.vy - 2 * dot * ny) * 0.5; }
            else { s.vz = -s.vz * 0.4; s.vx *= 0.7; s.vy *= 0.7; }
            if (sp > 90) sound("bounce", s.x, s.y, 0.7); else if (h.kind == Hit.Kind.FLOOR) s.vx = s.vy = s.vz = 0;
            return;
        }
        s.gone = true;
        if (h.kind == Hit.Kind.SKY) return;
        if (lob || s.type.equals("harpoon")) explode(s.x, s.y, s.z, s.sec, 190, s.dmg, s.owner);
        else for (int i = 0; i < 5; i++) { Fx f = part("ember", s.x, s.y, s.z, s.sec); f.vx = r(80); f.vy = r(80); f.vz = r(80); }
    }

    // ------------------------------------------------------------------ enemies

    private void wake(Mob m, boolean loud) {
        if (m.st != St.IDLE) return;
        m.st = St.CHASE;
        m.cool = 0.5 + rnd.nextDouble();
        if (loud || rnd.nextInt(3) > 0) sound(m.type + "_see", m.x, m.y, 0.9);
    }

    private void mob(Mob m, double dt) {
        m.cool -= dt;
        m.seeT -= dt;
        if (m.st == St.DEAD) {
            if (m.gone) return;
            m.t += dt;
            m.vx *= Math.exp(-5 * dt); m.vy *= Math.exp(-5 * dt);
            if (m.t < 3) move(m, dt);
            else if (m.sec.mover != null) m.z = m.sec.floorAt(m.x, m.y);
            return;
        }
        double dx = p.x - m.x, dy = p.y - m.y, d = Math.hypot(dx, dy), to = Math.atan2(dy, dx);
        boolean sees = false;
        if ((m.think -= dt) <= 0 || m.st == St.ATTACK) {
            sees = !p.dead && d < 1500 && lv.sees(m.sec, m.x, m.y, m.z + m.h * 0.8, p.x, p.y, p.z + p.eye);
            if (sees) m.seeT = 0.35;
        }
        if (m.st == St.IDLE) {
            if (m.think <= 0) m.think = 0.2;
            if (sees && (d < 170 || Math.abs(norm(to - m.ang)) < 1.3) && d < 1100) wake(m, false);
            else if (noise > 0 && d < noise && heard(m.sec, 3)) wake(m, false);
            move(m, dt);
            return;
        }
        switch (m.st) {
            case PAIN -> {
                damp(m, dt);
                if ((m.t -= dt) <= 0) m.st = St.CHASE;
            }
            case ATTACK -> attack(m, dt, d, to);
            default -> chase(m, dt, d, to);
        }
        if (m.fly && m.st != St.PAIN) m.vz = Math.max(-70, Math.min(70, (p.z + 22 + Math.sin(time * 2 + m.x) * 10 - m.z) * 2));
        move(m, dt);
        if (m.roof - m.ground < m.h * 0.6 && m.sec.mover != null && m.sec.mover.kind == Mover.Kind.CRUSHER) hurt(m, 400 * dt + 5, m.x - 1, m.y, true);
    }

    /** Does the bang carry from the player to this sector through open portals? */
    private boolean heard(Sector s, int depth) {
        if (s == p.sec) return true;
        if (depth == 0) return false;
        for (Wall w : s.walls) if (w.next != null && w.next.ceil - w.next.floor > 8 && heard(w.next, depth - 1)) return true;
        return false;
    }

    private static void damp(Mob m, double dt) { double k = Math.exp(-6 * dt); m.vx *= k; m.vy *= k; }

    private void chase(Mob m, double dt, double d, double to) {
        m.anim += dt * m.speed * 0.045;
        if (p.dead) { damp(m, dt); return; }
        boolean sees = m.seeT > 0;
        if (m.think <= 0) {
            m.think = 0.25 + rnd.nextDouble() * 0.1;
            m.strafe = rnd.nextInt(4) == 0 ? r(1.1) : m.strafe * 0.6;
            if (Math.hypot(m.x - m.lx, m.y - m.ly) < m.speed * 0.06) m.strafe = rnd.nextBoolean() ? 1.7 : -1.7;
            m.lx = m.x; m.ly = m.y;
            m.hasWay = false;
            if (!sees || m.sec != p.sec && !m.fly) {
                double[] w = path(m.sec, m.x, m.y, p.sec, p.x, p.y, false);
                if (w != null) { m.wx = w[0]; m.wy = w[1]; m.hasWay = true; }
            }
        }
        if (sees && m.cool <= 0 && !(m.type.equals("urchin") && d > 58) && !(m.type.equals("snapper") && (d > 170 || Math.abs(p.z - m.z) > 50))) {
            m.st = St.ATTACK; m.t = 0; m.leapt = false;
            m.again = false;
            m.calls = m.boss ? (d < m.r + 100 && !m.fly ? 2 : m.type.equals("fathom") ? new int[]{0, 0, 1, 3}[rnd.nextInt(4)] : rnd.nextInt(3) == 0 ? 1 : 0) : 0;
            return;
        }
        double a = m.hasWay ? Math.atan2(m.wy - m.y, m.wx - m.x) : to;
        double keep = switch (m.type) { case "lampray", "stoker" -> 190; case "bellows" -> 150; case "harbourmaster" -> 160; case "lampwick" -> 240; case "fathom" -> 250; case "foreman" -> 90; case "drudge" -> 60; default -> 26; };
        double sp = m.speed;
        if (sees && !m.hasWay && d < keep) { a = to + Math.PI * 0.55; sp *= 0.7; }
        a += m.strafe;
        double k = 1 - Math.exp(-8 * dt);
        m.vx += (Math.cos(a) * sp - m.vx) * k; m.vy += (Math.sin(a) * sp - m.vy) * k;
        m.ang = norm(m.ang + Math.max(-6 * dt, Math.min(6 * dt, norm((sees ? to : a) - m.ang))));
        // the night shift knows how doors work
        if (m.hitWall) for (Wall w : m.sec.walls)
            if (w.next != null && w.next.mover != null && w.next.mover.kind == Mover.Kind.DOOR && w.next.mover.key == null && !w.next.mover.quiet && Level.segDist(w, m.x, m.y) < m.r + 4 && w.next.mover.target == w.next.mover.lo) open(w.next, false);
    }

    private void attack(Mob m, double dt, double d, double to) {
        m.t += dt;
        damp(m, dt);
        if (!m.leapt) m.ang = norm(m.ang + Math.max(-7 * dt, Math.min(7 * dt, norm(to - m.ang))));
        double z = m.z + m.h * 0.62, slope = (p.z + p.eye * 0.7 - z) / Math.max(1, d);
        boolean go = !m.leapt && m.t > (m.type.equals("snapper") ? 0.22 : 0.42);
        switch (m.type) {
            case "snapper" -> {
                if (go) { m.leapt = true; m.vx = Math.cos(to) * 420; m.vy = Math.sin(to) * 420; m.vz = 190; m.onGround = false; sound("snapper_see", m.x, m.y, 0.8); }
                if (m.leapt && m.calls == 0 && d < m.r + p.r + 8 && Math.abs(p.z - m.z) < 50) { m.calls = 1; hurtPlayer(9, name(m)); here("splat", 0.6); }
                if (m.leapt && !m.onGround) { m.vx *= Math.exp(5.6 * dt); m.vy *= Math.exp(5.6 * dt); }
                if (m.t > 0.85) { m.st = St.CHASE; m.cool = 0.5 + rnd.nextDouble() * 0.6; }
            }
            case "drudge" -> {
                if (go) {
                    m.leapt = true;
                    if (d < 62 && Math.abs(p.z - m.z) < 50) { hurtPlayer(11, name(m)); here("thwack", 0.8); }
                    else { launch(m, "hook", Sprites.get("hook"), z, 430, slope, 9); sound("swing", m.x, m.y, 0.9); }
                }
                if (m.t > 0.8) { m.st = St.CHASE; m.cool = 1.1 + rnd.nextDouble() * 1.3; }
            }
            case "lampray" -> {
                if (m.t > 0.42 + m.calls * 0.16 && m.calls < 3) { m.calls++; m.leapt = true; m.ang = to; orb(m, z, 330, slope, 8, r(0.05)); }
                if (m.t > 1.1) { m.st = St.CHASE; m.cool = 1.4 + rnd.nextDouble() * 1.2; }
            }
            case "bellows" -> {
                if (go) {
                    m.leapt = true;
                    for (int i = 0; i < 6; i++) bullet(m, m.x, m.y, z, m.ang + r(0.1), slope + r(0.05), 1200, 4.5, false);
                    Fx f = part(Sprites.SPARK, m.x + Math.cos(m.ang) * 26, m.y + Math.sin(m.ang) * 26, z - 6, m.sec); f.life = 0.12; f.grav = 0; f.sleep = true; f.vx = f.vy = f.vz = 0;
                    sound("scatter", m.x, m.y, 1);
                }
                if (m.t > 0.9) { m.st = St.CHASE; m.cool = 1.2 + rnd.nextDouble(); }
            }
            case "stoker" -> {
                if (m.t > 0.45 + m.calls * 0.22 && m.calls < 2) {
                    m.calls++; m.leapt = true; m.ang = to;
                    Shot f = launch(m, "orb", Sprites.get("orb"), z - 10, 360, slope + 0.05, 13);
                    f.glow = true; f.dmg = 10;
                    sound("harpoon", m.x, m.y, 0.6);
                }
                if (m.t > 1.1) { m.st = St.CHASE; m.cool = 1.3 + rnd.nextDouble(); }
            }
            case "urchin" -> { if (m.t > 0.18) hurt(m, 999, m.x, m.y, false); }
            default -> boss(m, d, z, slope, to);
        }
    }

    private void orb(Mob m, double z, double sp, double slope, double dmg, double off) {
        double a = m.ang;
        m.ang += off;
        Shot s = launch(m, "orb", Sprites.get("orb"), z, sp, slope, dmg);
        s.glow = true;
        m.ang = a;
        sound("orb", m.x, m.y, 0.8);
    }

    private void boss(Mob m, double d, double z, double slope, double to) {
        boolean angry = m.hp < m.maxHp * 0.45, queen = m.type.equals("fathom");
        if (!m.leapt && m.t > 0.5) {
            m.leapt = true;
            m.ang = to;
            if (m.calls == 2) {
                if (d < m.r + 105 && Math.abs(p.z - m.z) < 90) { hurtPlayer(queen ? 32 : 24, name(m)); p.vx += Math.cos(to) * 420; p.vy += Math.sin(to) * 420; p.vz = 190; p.onGround = false; }
                here("crush", 1); p.shake = 0.8;
            } else if (m.calls == 3 || m.calls == 1 && m.fly) ring(m, queen ? 22 : 16, slope, d);
            else if (m.calls == 1) {
                int n = queen ? 2 : 1;
                for (int i = -n; i <= n; i++) {
                    m.ang = to + i * 0.22;
                    launch(m, "bomb", Sprites.get("charge"), Math.min(z, m.z + 90) + 20, Math.max(160, Math.min(620, d * 0.62)), 0.85, 45).life = 4;
                }
                m.ang = to;
                sound("harpoon", m.x, m.y, 1);
            } else if (m.type.equals("harbourmaster")) {
                for (int i = 0; i < 9; i++) bullet(m, m.x, m.y, z, to + r(0.13), slope + r(0.04), 1500, 4, false);
                sound("scatter", m.x, m.y, 1.2);
            } else {
                int n = queen ? 4 : m.fly ? 3 : 2;
                for (int i = -n; i <= n; i++) orb(m, z, queen ? 430 : 400, slope, 9, i * 0.13);
            }
        }
        if (angry && !m.again && m.t > 0.85 && (queen || m.fly)) { m.again = true; m.ang = to; if (rnd.nextBoolean()) ring(m, 14, slope, d); else for (int i = -2; i <= 2; i++) orb(m, z, 520, slope, 8, i * 0.1); }
        if (m.t > 1) {
            m.st = St.CHASE;
            m.cool = (angry ? 0.5 : 1.1) + rnd.nextDouble() * 0.7;
            long pets = mobs.stream().filter(o -> o.st != St.DEAD && !o.boss && (o.sec == m.home || o.sec.parent == m.home)).count();
            if (m.hp < m.maxHp * 0.66 && pets < (queen ? 4 : 2) && rnd.nextInt(3) == 0) {   // calls in a couple of temps
                String[] who = queen ? new String[]{"urchin", "snapper", "drudge", "lampray"} : m.type.equals("harbourmaster") ? new String[]{"drudge", "urchin"} : new String[]{"snapper"};
                for (int i = 0; i < 2; i++) {
                    double a = to + (i == 0 ? 2 : -2), x = m.x + Math.cos(a) * (m.r + 34), y = m.y + Math.sin(a) * (m.r + 34);
                    Sector s = lv.locate(m.sec, x, y, 1);
                    if (s == null || s != m.home || s.wade) continue;
                    Mob o = addMob(new Spawn(who[rnd.nextInt(who.length)], x, y, s.floorAt(x, y), to, null, s));
                    totalKills++;
                    wake(o, true);
                    puff(x, y, o.z + 10, s, 8);
                }
            }
        }
    }

    /** Orbs in every direction: find the gap or find some cover. */
    private void ring(Mob m, int n, double slope, double d) {
        double a = m.ang, z = Math.min(m.z + m.h * 0.62, m.z + 60), s = (p.z + p.eye * 0.7 - z) / Math.max(60, d);
        for (int i = 0; i < n; i++) {
            m.ang = a + (i + 0.5) * 2 * Math.PI / n;
            Shot o = launch(m, "orb", Sprites.get("arcball"), z, 270, s, 10);
            o.glow = true;
        }
        m.ang = a;
        sound("fizz", m.x, m.y, 1.2);
    }

    boolean exitOpen() { return bossDead || lv.spawns.stream().noneMatch(s -> List.of("foreman", "harbourmaster", "lampwick", "fathom").contains(s.type())); }

    /** Bosses soak up a lot; if the player is running dry mid-fight, more ammunition washes in. */
    private void supply(double dt) {
        if ((supplyT -= dt) > 0) return;
        supplyT = 9;
        for (Mob m : mobs) if (m.boss && m.st != St.DEAD && p.ammo[1] < 60 && p.ammo[2] < 8 && p.ammo[3] < 60 && p.ammo[5] < 3) {
            Sector h = m.home;
            for (int k = 0, put = 0; k < 40 && put < 2; k++) {
                double x = h.x0 + 60 + rnd.nextDouble() * (h.x1 - h.x0 - 120), y = h.y0 + 60 + rnd.nextDouble() * (h.y1 - h.y0 - 120);
                if (!h.contains(x, y) || h.wade) continue;
                Item i = new Item();
                i.type = new String[]{"rivets", "shells", "cells", "harpoons"}[rnd.nextInt(4)];
                i.x = x; i.y = y; i.sec = h; i.z = h.floorAt(x, y);
                items.add(i);
                puff(x, y, i.z + 8, h, 6);
                put++;
            }
            return;
        }
    }

    /** Next waypoint (x, y) from a sector towards another via the portal graph, or null. */
    double[] path(Sector a, double ax, double ay, Sector b, double bx, double by, boolean athletic) {
        if (a == b) return new double[]{bx, by};
        int n = lv.sectors.size();
        double[] cost = new double[n], px = new double[n], py = new double[n];
        Wall[] via = new Wall[n];
        boolean[] done = new boolean[n];
        Arrays.fill(cost, 1e18);
        cost[a.id] = 0; px[a.id] = ax; py[a.id] = ay;
        while (true) {
            int c = -1;
            for (int i = 0; i < n; i++) if (!done[i] && cost[i] < 1e17 && (c < 0 || cost[i] < cost[c])) c = i;
            if (c < 0) return null;
            if (c == b.id) break;
            done[c] = true;
            Sector s = lv.sectors.get(c);
            for (Wall w : s.walls) {
                Sector t = w.next;
                if (t == null || done[t.id] || w.shut() || t.damage > 0) continue;
                double q = Math.max(0, Math.min(w.len, (px[c] - w.x1) * w.ex + (py[c] - w.y1) * w.ey)), mx = w.x1 + w.ex * q, my = w.y1 + w.ey * q;
                double rise = t.floorAt(mx, my) - s.floorAt(mx, my);
                boolean lift = t.mover != null && t.mover.kind == Mover.Kind.LIFT || s.mover != null && s.mover.kind == Mover.Kind.LIFT;
                if (lift && !athletic) continue;
                if (!lift && rise > (athletic ? 40 : STEP)) continue;
                if (!athletic && rise < -70) continue;
                Mover m = t.mover;
                if (m != null && (m.crack || m.kind == Mover.Kind.CRUSHER || m.quiet && !athletic || m.key != null && m.target != m.hi && !(athletic && p.keys.contains(m.key)))) continue;
                if ((m == null || m.kind != Mover.Kind.DOOR) && t.ceilAt(mx, my) - t.floorAt(mx, my) < 58) continue;
                double nc = cost[c] + Math.hypot(mx - px[c], my - py[c]) + (rise > STEP ? 200 : 0) + 1
                        + (t == b ? 1.3 * Math.hypot(mx - bx, my - by) : 0);   // the last leg counts too, or ring-shaped rooms confuse it
                if (nc < cost[t.id]) { cost[t.id] = nc; px[t.id] = mx; py[t.id] = my; via[t.id] = w; }
            }
        }
        Wall w = via[b.id];
        while (w.sec != a) w = via[w.sec.id];
        // aim a little past the portal, at the point of it nearest to us
        double u = (ax - w.x1) * w.ex + (ay - w.y1) * w.ey, m = Math.min(26, w.len / 2);
        u = Math.max(m, Math.min(w.len - m, u));
        return new double[]{w.x1 + w.ex * u + w.ey * 18, w.y1 + w.ey * u - w.ex * 18};
    }

    // ------------------------------------------------------------------ items and particles

    private void item(Item i, double dt) {
        i.t += dt;
        double f = i.sec.floorAt(i.x, i.y);
        if (i.z > f && i.sec.parent == null || i.z > f + 60) i.z = Math.max(f, i.z - 200 * dt);
        if (i.z < f) i.z = f;
    }

    private Fx part(String t, double x, double y, double z, Sector s) { return part(new Tex[]{Sprites.get(t)}, x, y, z, s); }

    private Fx part(Tex[] t, double x, double y, double z, Sector s) {
        Fx f = new Fx();
        f.tex = t; f.x = x; f.y = y; f.z = z; f.sec = s; f.life = 0.7; f.grav = GRAV * 0.8; f.bounce = 0.25;
        if (fx.size() < 700) fx.add(f);
        return f;
    }

    private void blood(double x, double y, double z, Sector s, int n) {
        for (int i = 0; i < n; i++) { Fx f = part("blood", x, y, z, s); f.vx = r(110); f.vy = r(110); f.vz = r(90) + 70; f.life = 1.6; f.stick = true; }
        double a = rnd.nextDouble() * 6.283;
        Hit h = lv.trace(s, x, y, z, Math.cos(a), Math.sin(a), 0, 90, false);
        if (h.wall != null && n > 2) mark(h.wall, h.x, h.y, h.z, "splat", 26 + rnd.nextInt(20));
    }

    private void puff(double x, double y, double z, Sector s, int n) {
        for (int i = 0; i < n; i++) { Fx f = part(i % 2 == 0 ? new Tex[]{Sprites.get("arc")} : Sprites.SMOKE, x + r(16), y + r(16), z + r(24), s); f.life = 0.9; f.grav = -60; f.vx = r(50); f.vy = r(50); f.vz = r(40); }
    }

    private void fxTick(Fx f, double dt) {
        if ((f.t += dt) >= f.life) { f.gone = true; return; }
        if (f.sleep) return;
        f.vz -= f.grav * dt;
        double nx = f.x + f.vx * dt, ny = f.y + f.vy * dt;
        Sector s = lv.locate(f.sec, nx, ny, 1);
        if (s == null || f.z < s.floorAt(nx, ny) - 2 && s != f.sec) { f.vx *= -0.4; f.vy *= -0.4; }
        else { f.x = nx; f.y = ny; f.sec = s; }
        f.z += f.vz * dt;
        double fl = f.sec.floorAt(f.x, f.y), ce = f.sec.ceilAt(f.x, f.y);
        if (f.z > ce - 3) { f.z = ce - 3; f.vz = 0; }
        if (f.z <= fl) {
            f.z = fl;
            f.vz = f.stick || Math.abs(f.vz) < 60 ? 0 : -f.vz * f.bounce;
            f.vx *= 0.5; f.vy *= 0.5;
            if (f.vz == 0) f.vx = f.vy = 0;
        }
    }

    // ------------------------------------------------------------------ drawing

    void view(Renderer r) {
        double sh = p.shake * p.shake * 7;
        r.x = p.x; r.y = p.y; r.cam = p.sec;
        r.ang = p.ang + Math.sin(time * 71) * sh * 0.002;
        r.pitch = p.pitch + Math.sin(time * 53) * sh;
        r.z = p.z + p.eye - p.stepUp + (p.onGround ? Math.sin(p.bob * 2) * 1.6 * Math.min(1, Math.hypot(p.vx, p.vy) / 250) : 0);
        r.z = Math.max(p.sec.floorAt(p.x, p.y) + 3, Math.min(p.sec.ceilAt(p.x, p.y) - 3, r.z));
        r.time = time;
        r.sky = lv.sky;
        r.flash = flash;
        r.vis.clear();
        for (Mob m : mobs) if (!m.gone) {
            int a = Math.floorMod((int) Math.round(norm(Math.atan2(p.y - m.y, p.x - m.x) - m.ang) / (Math.PI / 4)), 8);
            Tex t = switch (m.st) {
                case DEAD -> m.art.die[Math.min(4, (int) (m.t / (m.boss ? 0.3 : 0.11)))];
                case PAIN -> m.art.pain[a];
                case ATTACK -> m.art.attack[m.leapt && m.t < 0.75 ? 1 : 0][a];
                case IDLE -> m.fly ? m.art.walk[(int) (time * 3) & 3][a] : m.art.walk[0][a];
                default -> m.art.walk[(int) m.anim & 3][a];
            };
            add(r, m, t, m.z, m.sec.light, false);
            r.vis.get(r.vis.size() - 1).scale *= m.scale;
        }
        for (Item i : items) add(r, i, Sprites.get(i.type), i.z + (i.type.startsWith("gun") || i.type.length() == 5 && p.keys != null && i.type.equals("brass") || i.type.equals("blue") ? 5 + Math.sin(time * 3 + i.x) * 3 : 0), Math.max(0.55, i.sec.light) + (Math.sin(time * 5) > 0.8 ? 0.25 : 0), false);
        for (Prop b : props) add(r, b, Sprites.get(b.type), b.z, b.sec.light, false);
        for (Shot s : shots) add(r, s, s.type.equals("harpoon") ? Sprites.SPARK[0] : s.tex, s.z - 7, 1.2, s.glow);
        for (Fx f : fx) add(r, f, f.tex[Math.min(f.tex.length - 1, (int) (f.t / f.life * f.tex.length))], f.z, f.light > 0 ? f.light : f.sec.light + 0.15, f.glow);
    }

    private static void add(Renderer r, Body b, Tex t, double z, double light, boolean glow) {
        Renderer.Vis v = new Renderer.Vis();
        v.tex = t; v.x = b.x; v.y = b.y; v.z = z; v.scale = t.scale; v.light = light; v.glow = glow;
        v.r = b.sec.tr; v.g = b.sec.tg; v.b = b.sec.tb;
        r.vis.add(v);
    }
}
