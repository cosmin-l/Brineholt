package brineholt;

import java.awt.image.*;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;

/** Plays the level through the same controls a person has. Args: skill god(0/1) shots(0/1) */
class Bot {
    final World w;
    final World.Ctl c = new World.Ctl();
    final Random r = new Random(3);
    final double dt = 1 / 60.0;
    boolean shots, busy;
    double tol = 20;
    int nshot, frames;
    double stuck, dodge = 1, lx, ly, useT, minHp = 100;
    final BufferedImage img = new BufferedImage(640, 400, BufferedImage.TYPE_INT_RGB);
    final int[] fb = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
    final Renderer ren = new Renderer(fb, 640);
    final Hud hud;
    final StringBuilder log = new StringBuilder();

    final java.util.List<byte[]> saves = new ArrayList<>();

    Bot(int skill, boolean god) { this(new World(new Level(Main.mapText(), Textures::get), skill), god); }

    Bot(World world, boolean god) {
        w = world;
        w.god = god;
        hud = new Hud(fb);
        ren.sky = Textures.sky;
    }

    private static double norm(double a) { return Math.atan2(Math.sin(a), Math.cos(a)); }

    void shot(String n) {
        if (!shots) return;
        w.view(ren); ren.render(); hud.play(w, false);
        try { ImageIO.write(img, "png", new File("build/shots/bot_" + n + ".png")); } catch (Exception e) { throw new RuntimeException(e); }
    }

    /** One tick heading for a point (or standing still if NaN), fighting whatever is in view. */
    void step(double tx, double ty, double face) {
        World.Player p = w.p;
        World.Mob t = null;
        double bd = 750;
        for (World.Mob m : w.mobs) {
            double d = Math.hypot(m.x - p.x, m.y - p.y);
            if (!busy && m.st != World.St.DEAD && d < bd && w.lv.sees(p.sec, p.x, p.y, p.z + p.eye, m.x, m.y, m.z + m.h * 0.6)) { bd = d; t = m; }
        }
        double want = t != null ? Math.atan2(t.y - p.y, t.x - p.x) : !Double.isNaN(face) ? face : Double.isNaN(tx) ? p.ang : Math.atan2(ty - p.y, tx - p.x);
        c.yaw = Math.max(-0.12, Math.min(0.12, norm(want - p.ang)));
        double wp = t == null ? 0 : (t.z + t.h * 0.55 - p.z - p.eye + 4) / Math.max(20, bd) * Renderer.K;
        c.pitch = Math.max(-12, Math.min(12, wp - p.pitch));
        c.fire = t != null && Math.abs(norm(want - p.ang)) < 0.1;
        c.weapon = t == null ? -1 : t.boss && p.ammo[5] > 0 && p.guns[5] && bd > 220 ? 5 : p.guns[2] && p.ammo[2] > 0 && bd < 330 ? 2 : p.guns[3] && p.ammo[3] > 0 && bd < 440 ? 3 : p.ammo[1] > 0 ? 1 : p.ammo[2] > 0 ? 2 : p.guns[3] && p.ammo[3] > 0 ? 3 : 0;
        if (c.weapon == p.want) c.weapon = -1;
        c.fwd = c.side = 0;
        c.jump = false;
        if (!Double.isNaN(tx)) {
            double a = Math.atan2(ty - p.y, tx - p.x) - p.ang;
            if (stuck > 0.4) a += 1.3 * dodge;
            c.fwd = Math.cos(a); c.side = -Math.sin(a);
            if (Math.hypot(p.x - lx, p.y - ly) < 0.5) stuck += dt; else stuck = Math.max(0, stuck - dt * 0.4);
            if (stuck > 0.25) c.jump = r.nextInt(12) == 0;
            if (stuck > 1.4) { stuck = 0; dodge = -dodge; }
        } else if (t != null) c.side = Math.sin(w.time * 1.3) > 0 ? 1 : -1;
        lx = p.x; ly = p.y;
        w.tick(dt, c);
        if (w.freshCheckpoint) { w.freshCheckpoint = false; saves.add(w.checkpoint); }
        c.use = false;
        minHp = Math.min(minHp, p.hp);
        if (p.dead) throw new IllegalStateException("bot died to " + p.killer + " in " + p.sec + " at " + (int) w.time + "s\n" + log);
        if (shots && t != null && c.fire && p.seq >= 0 && frames++ % 90 == 0 && nshot < 40) shot("fight" + nshot++);
    }

    void go(double x, double y, String layer) { go(x, y, layer, 60); }

    void go(double x, double y, String layer, double limit) {
        Level.Sector goal = w.lv.find(x, y, layer);
        double end = w.time + limit;
        while (Math.hypot(w.p.x - x, w.p.y - y) > tol || w.p.sec != goal && !near(goal)) {
            if (w.time > end) throw new IllegalStateException("could not reach " + goal + " (" + x + "," + y + "), stuck in " + w.p.sec + " " + (int) w.p.x + "," + (int) w.p.y + "\n" + log);
            double[] q = w.path(w.p.sec, w.p.x, w.p.y, goal, x, y, true);
            if (q == null) q = new double[]{x, y};
            // doors: nudge them open when we are up against one
            doorAhead();
            step(q[0], q[1], Double.NaN);
        }
        log.append(String.format("%4ds %-9s hp %3.0f ar %3.0f kills %d ammo %s%n", (int) w.time, w.p.sec, w.p.hp, w.p.armor, w.kills, Arrays.toString(w.p.ammo)));
    }

    /** Reach a spot on the upper level, riding the hall lift again whenever a fight ends over the rail. */
    void upstairs(double x, double y) {
        for (int tries = 0; tries < 6; tries++) {
            if (w.p.z < 150) {
                Level.Sector l = w.lv.need("hlift");
                go(1984, 975, "0"); clear(8);
                if (l.floor > 48) { go(1984, 985, "0"); use(90); while (l.floor > 48) step(Double.NaN, Double.NaN, Double.NaN); }
                go(1984, 1056, "0"); ride("hlift", true, 90);
            }
            double end = w.time + 40;
            while (w.time < end && w.p.z > 150 && Math.hypot(w.p.x - x, w.p.y - y) > tol) {
                double[] q = w.path(w.p.sec, w.p.x, w.p.y, w.lv.find(x, y, "0"), x, y, true);
                if (Math.hypot(w.p.x - q[0], w.p.y - q[1]) > 0) doorAhead();
                step(q[0], q[1], Double.NaN);
            }
            if (w.p.z > 150 && Math.hypot(w.p.x - x, w.p.y - y) <= tol) return;
        }
        throw new IllegalStateException("could not stay upstairs\n" + log);
    }

    private void doorAhead() {
        Level.Hit h = w.lv.trace(w.p.sec, w.p.x, w.p.y, w.p.z + 34, Math.cos(w.p.ang), Math.sin(w.p.ang), 0, 70, true);
        if (h.wall != null && h.wall.next != null && h.wall.next.mover != null && h.wall.next.mover.kind == Level.Mover.Kind.DOOR && w.time > useT) { c.use = true; useT = w.time + 1; }
    }

    /** Ride up to the office, starting over if something knocks us out of the lift. */
    void toOffice() {
        Level.Sector l = w.lv.need("olift");
        for (int tries = 0; tries < 5; tries++) {
            go(2130, 112, "0"); clear(8);
            if (l.floor > 1) { go(2172, 112, "0"); use(0); while (l.floor > 0) step(Double.NaN, Double.NaN, Double.NaN); }
            go(2224, 112, "0"); ride("olift", true, 0);
            if (w.p.z > 150) { go(2224, 200, "2"); return; }
        }
        throw new IllegalStateException("never made it to the office\n" + log);
    }

    private boolean near(Level.Sector s) { return s.contains(w.p.x, w.p.y); }

    void clear(double secs) {
        double end = w.time + secs, quiet = 0;
        while (w.time < end && quiet < 0.8) {
            boolean seen = false;
            for (World.Mob m : w.mobs) if (m.st != World.St.DEAD && m.st != World.St.IDLE && Math.hypot(m.x - w.p.x, m.y - w.p.y) < 750 && w.lv.sees(w.p.sec, w.p.x, w.p.y, w.p.z + w.p.eye, m.x, m.y, m.z + m.h * 0.6)) seen = true;
            quiet = seen ? 0 : quiet + dt;
            step(Double.NaN, Double.NaN, Double.NaN);
        }
    }

    void use(double deg) {
        double a = Math.toRadians(deg);
        busy = true;
        for (int i = 0; i < 300; i++) {
            step(Double.NaN, Double.NaN, a);
            if (Math.abs(norm(a - w.p.ang)) < 0.03) { c.use = true; step(Double.NaN, Double.NaN, a); busy = false; return; }
        }
        throw new IllegalStateException("never lined up to use at " + w.p.sec);
    }

    void ride(String lift, boolean up, double deg) {
        Level.Sector s = w.lv.need(lift);
        double z = up ? s.mover.hi : s.mover.lo, end = w.time + 25;
        clear(8);
        if (s.floor != z) use(deg);
        while (s.floor != z) { step(Double.NaN, Double.NaN, Double.NaN); if (w.time > end) throw new IllegalStateException("lift " + lift + " did not arrive"); }
    }

    void grab(double x, double y, String layer) { go(x, y, layer); clear(6); }

    void run() {
        grab(180, 400, "0"); shot("street"); grab(860, 380, "0"); grab(520, 60, "0"); grab(500, -140, "0"); grab(450, -140, "0");
        go(352, 420, "0"); go(352, 520, "0"); clear(10); shot("bar");
        grab(520, 740, "0"); grab(60, 620, "0"); grab(-30, 690, "0");
        go(610, 672, "0"); go(700, 670, "0"); clear(8); shot("store");
        go(830, 670, "0"); go(1072, 700, "0"); clear(6); go(1072, 0, "1"); clear(6); go(1072, -145, "1"); clear(12); shot("hub");
        grab(1180, -150, "1"); grab(1088, -256, "1"); shot("isle");
        go(1192, -256, "1"); go(1192, -320, "1"); go(1300, -320, "1"); clear(5); go(1376, -100, "0"); clear(12); shot("yard");
        go(1206, 320, "0"); use(180);
        go(1880, 96, "0"); go(1970, 96, "0"); clear(8); shot("lobby"); go(2130, 112, "0");
        toOffice(); go(2150, 200, "2"); clear(8);
        tol = 5; go(2070, 88, "2"); tol = 20; check("brass"); shot("office"); go(2150, 220, "2");
        go(2224, 200, "2"); go(2224, 112, "0"); ride("olift", false, 0); go(2130, 112, "0"); go(1890, 40, "0"); clear(15);
        go(1600, 400, "0"); use(90); go(1600, 500, "0"); clear(15); shot("hall");
        go(2010, 520, "0"); go(2016, 940, "0"); clear(10);
        upstairs(1700, 1056); clear(10); shot("mezz"); upstairs(1160, 1010); clear(6); tol = 5; upstairs(1130, 1056); tol = 20; check("blue"); shot("ctrl");
        clear(6); go(1310, 1056, "0"); clear(8);
        while (w.p.z > 150) step(1500, 960, Double.NaN);      // vault the rail, it is quicker
        go(2020, 940, "0"); clear(6); go(2020, 784, "0"); use(0); go(2110, 784, "0"); clear(10); shot("cold");
        go(2120, 650, "0"); go(2400, 640, "0"); clear(8); go(2400, 520, "0"); go(2380, 400, "0"); shot("pier");
        finale();
    }

    /** From the foot of the pier ramp to the boat. */
    void finale() {
        double end = w.time + 240;
        double[][] ring = {{2400, 400}, {2620, 300}, {2640, 100}, {2400, -60}, {2400, 180}};
        for (int i = 0; !w.bossDead; i = (i + 1) % ring.length) {
            if (w.time > end) throw new IllegalStateException("boss outlasted the bot");
            double until = w.time + 2.4;
            while (w.time < until && !w.bossDead && Math.hypot(w.p.x - ring[i][0], w.p.y - ring[i][1]) > 24) step(ring[i][0], ring[i][1], Double.NaN);
            if (i == 2) shot("boss" + nshot++);
        }
        shot("bossdead");
        go(2880, 192, "0");
        for (int i = 0; i < 600 && !w.finished; i++) step(3150, 192, Double.NaN);
        if (!w.finished) throw new IllegalStateException("boat did not end the level");
    }

    private void check(String k) { if (!w.p.keys.contains(k)) throw new IllegalStateException("no " + k + " key\n" + log); }

    public static void main(String[] a) {
        Textures.init(); Sprites.init();
        Bot b = new Bot(Integer.parseInt(a[0]), a[1].equals("1"));
        b.shots = a[2].equals("1");
        long t = System.nanoTime();
        String res;
        try { b.run(); res = "FINISHED"; } catch (IllegalStateException e) { res = "FAILED " + e.getMessage(); }
        System.out.println(b.log);
        System.out.printf("%s game %ds kills %d/%d secrets %d/%d hp %.0f min %.0f  (ran in %d ms)%n", res, (int) b.w.time, b.w.kills, b.w.totalKills, b.w.secrets, b.w.totalSecrets, b.w.p.hp, b.minHp, (System.nanoTime() - t) / 1000000);
    }
}
