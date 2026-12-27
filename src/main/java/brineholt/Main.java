package brineholt;

import java.awt.*;
import java.awt.event.*;
import java.awt.image.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.prefs.Preferences;

/** Window, input, menus and the main loop. */
public final class Main {
    private enum Mode { TITLE, SKILL, OPTIONS, HELP, PLAY, PAUSE, DONE, FINALE }

    private final BufferedImage img = new BufferedImage(Hud.W, Hud.H, BufferedImage.TYPE_INT_RGB);
    private final int[] fb = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
    private final Preferences prefs = Preferences.userRoot().node("brineholt");
    private final boolean[] key = new boolean[1024];
    private final Object lock = new Object();
    private final java.util.ArrayDeque<Integer> presses = new java.util.ArrayDeque<>();
    private Frame frame;
    private Canvas canvas;
    private Robot robot;
    private Cursor blank;
    private volatile boolean fireHeld, focused = true, firePressed;
    private volatile int wheel;
    private boolean grabbed, full;
    private double sens = prefs.getDouble("sens", 1), doneT, clock;
    private boolean invert = prefs.getBoolean("invert", false), map;
    private Mode mode = Mode.TITLE, back = Mode.TITLE;
    private int sel, skill = 1;
    private World world, demo;
    private byte[] saved;
    private Hud hud;
    private Renderer ren;

    public static void main(String[] a) throws Exception {
        System.setProperty("sun.java2d.uiScale", "1");     // keep mouse capture exact on scaled displays
        new Main().run();
    }

    static String mapText() { return Campaign.text(0); }

    private void run() throws Exception {
        Audio.sfxVol = prefs.getDouble("sfx", 0.8);
        Audio.musicVol = prefs.getDouble("music", 0.5);
        window();
        Textures.init();
        hud = new Hud(fb);
        Thread art = new Thread(Sprites::init), snd = new Thread(Audio::init);
        art.start();
        snd.start();
        while (art.isAlive() || snd.isAlive()) {
            hud.loading(Math.min(1, Sprites.done.get() / (double) Sprites.total), art.isAlive() ? "GUTTING FISH..." : "TUNING THE FOGHORN...");
            present();
            Thread.sleep(30);
        }
        Audio.start();
        ren = new Renderer(fb, Hud.W);
        ren.sky = Textures.sky;
        demo = Campaign.world(0, 0, null);
        saved = SaveGame.read();
        if (SaveGame.load(saved) == null) saved = null;
        Audio.music("shift");
        long last = System.nanoTime();
        while (true) {
            long now = System.nanoTime();
            double dt = Math.min(0.05, (now - last) / 1e9);
            last = now;
            clock += dt;
            frame(dt);
            present();
            long spare = 16_300_000 - (System.nanoTime() - now);
            if (spare > 1_000_000) Thread.sleep(spare / 1_000_000);
        }
    }

    private int startAt, unlocked = Math.min(Campaign.COUNT - 1, prefs.getInt("unlocked", 0));
    /** State at the door of the current shift, for "restart". */
    private byte[] entry;

    // ------------------------------------------------------------------ window and input

    private void window() throws AWTException {
        frame = new Frame("BRINEHOLT");
        canvas = new Canvas();
        Rectangle scr = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        int k = Math.max(1, Math.min((scr.width - 40) / Hud.W, (scr.height - 60) / Hud.H));
        canvas.setPreferredSize(new Dimension(Hud.W * k, Hud.H * k));
        canvas.setBackground(Color.BLACK);
        canvas.setFocusTraversalKeysEnabled(false);
        frame.setBackground(Color.BLACK);
        frame.add(canvas);
        frame.pack();
        frame.setLocationRelativeTo(null);
        blank = Toolkit.getDefaultToolkit().createCustomCursor(new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), new Point(), "none");
        robot = new Robot();
        frame.addWindowListener(new WindowAdapter() { @Override public void windowClosing(WindowEvent e) { quit(); } });
        canvas.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent e) { focused = true; }
            @Override public void focusLost(FocusEvent e) { focused = false; fireHeld = false; java.util.Arrays.fill(key, false); }
        });
        canvas.addKeyListener(new KeyAdapter() {
            @Override public void keyPressed(KeyEvent e) {
                int c = e.getKeyCode();
                if (c < key.length) { if (!key[c]) synchronized (lock) { presses.add(c); } key[c] = true; }
                if (c == KeyEvent.VK_CONTROL) fireHeld = firePressed = true;
                e.consume();
            }
            @Override public void keyReleased(KeyEvent e) {
                if (e.getKeyCode() < key.length) key[e.getKeyCode()] = false;
                if (e.getKeyCode() == KeyEvent.VK_CONTROL) fireHeld = false;
            }
        });
        canvas.addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { canvas.requestFocus(); if (e.getButton() == 1) fireHeld = firePressed = true; }
            @Override public void mouseReleased(MouseEvent e) { if (e.getButton() == 1) fireHeld = false; }
        });
        canvas.addMouseWheelListener(e -> wheel += e.getWheelRotation());
        frame.setVisible(true);
        canvas.createBufferStrategy(2);
        canvas.requestFocus();
    }

    private void fullscreen() {
        full = !full;
        frame.dispose();
        frame.setUndecorated(full);
        frame.setExtendedState(full ? Frame.MAXIMIZED_BOTH : Frame.NORMAL);
        if (!full) { frame.pack(); frame.setLocationRelativeTo(null); }
        frame.setVisible(true);
        canvas.createBufferStrategy(2);
        canvas.requestFocus();
        grabbed = false;
    }

    private void quit() {
        prefs.putDouble("sens", sens); prefs.putBoolean("invert", invert);
        prefs.putDouble("sfx", Audio.sfxVol); prefs.putDouble("music", Audio.musicVol);
        System.exit(0);
    }

    private void present() {
        BufferStrategy bs = canvas.getBufferStrategy();
        if (bs == null) return;
        try {
            Graphics2D g = (Graphics2D) bs.getDrawGraphics();
            int cw = canvas.getWidth(), ch = canvas.getHeight();
            double k = Math.min(cw / (double) Hud.W, ch / (double) Hud.H);
            int w = (int) (Hud.W * k), h = (int) (Hud.H * k), x = (cw - w) / 2, y = (ch - h) / 2;
            g.setColor(Color.BLACK);
            if (x > 0) { g.fillRect(0, 0, x, ch); g.fillRect(x + w, 0, cw, ch); }
            if (y > 0) { g.fillRect(0, 0, cw, y); g.fillRect(0, y + h, cw, ch); }
            g.drawImage(img, x, y, w, h, null);
            g.dispose();
            bs.show();
        } catch (IllegalStateException e) { /* surface is being recreated */ }
    }

    /** Relative mouse motion since last frame; the hidden pointer is pinned to the canvas centre. */
    private Point mouse(boolean want) {
        if (!want || !focused || !canvas.isShowing()) {
            if (grabbed) { canvas.setCursor(Cursor.getDefaultCursor()); grabbed = false; }
            return new Point();
        }
        Point o = canvas.getLocationOnScreen();
        int cx = o.x + canvas.getWidth() / 2, cy = o.y + canvas.getHeight() / 2;
        PointerInfo pi = MouseInfo.getPointerInfo();
        Point d = pi == null ? new Point() : new Point(pi.getLocation().x - cx, pi.getLocation().y - cy);
        if (!grabbed) { canvas.setCursor(blank); grabbed = true; d = new Point(); robot.mouseMove(cx, cy); }
        else if (d.x != 0 || d.y != 0) robot.mouseMove(cx, cy);
        return d;
    }

    // ------------------------------------------------------------------ frame

    private final World.Ctl ctl = new World.Ctl();
    private boolean waitRelease;

    private void frame(double dt) {
        ctl.use = false;
        ctl.weapon = -1;
        ctl.cycle = 0;
        List<Integer> ks;
        synchronized (lock) { ks = List.copyOf(presses); presses.clear(); }
        for (int k : ks) press(k);
        boolean click = firePressed;
        firePressed = false;
        if (mode == Mode.PLAY && !focused) { mode = Mode.PAUSE; sel = 0; }
        Audio.quiet = mode != Mode.PLAY;
        Point m = mouse(mode == Mode.PLAY);
        int wh = wheel;
        wheel = 0;
        if (!fireHeld) waitRelease = false;
        if (mode == Mode.PLAY) {
            if (world.p.dead && world.p.deadT > 1.5 && click) { if (!restore(world.checkpoint)) restart(); return; }
            double sx = 0.0022 * sens;
            ctl.yaw = -m.x * sx + ((key[KeyEvent.VK_LEFT] ? 1 : 0) - (key[KeyEvent.VK_RIGHT] ? 1 : 0)) * 2.6 * dt;
            ctl.pitch = -m.y * sx * Renderer.K * (invert ? -1 : 1) + ((key[KeyEvent.VK_UP] ? 1 : 0) - (key[KeyEvent.VK_DOWN] ? 1 : 0)) * 420 * dt;
            ctl.fwd = (key[KeyEvent.VK_W] ? 1 : 0) - (key[KeyEvent.VK_S] ? 1 : 0);
            ctl.side = (key[KeyEvent.VK_D] ? 1 : 0) - (key[KeyEvent.VK_A] ? 1 : 0);
            ctl.jump = key[KeyEvent.VK_SPACE];
            ctl.crouch = key[KeyEvent.VK_C];
            ctl.walk = key[KeyEvent.VK_SHIFT];
            ctl.fire = (fireHeld || click) && !waitRelease;
            ctl.cycle = wh;
            int n = dt > 0.02 ? 2 : 1;
            for (int i = 0; i < n; i++) {
                world.tick(dt / n, ctl);
                ctl.yaw = ctl.pitch = 0; ctl.use = false; ctl.weapon = -1; ctl.cycle = 0;
            }
            if (world.freshCheckpoint) { world.freshCheckpoint = false; saved = world.checkpoint; if (!SaveGame.write(saved)) world.say("COULD NOT WRITE THE SAVE FILE. CHECKPOINT LASTS UNTIL YOU QUIT."); }
            if (world.finished) {
                if (world.level + 1 < Campaign.COUNT) SaveGame.write(saved = SaveGame.save(Campaign.world(world.level + 1, skill, world.p)));
                else { SaveGame.delete(); saved = null; }
                mode = Mode.DONE; doneT = 0; Audio.ui("secret"); unlocked = Math.max(unlocked, Math.min(Campaign.COUNT - 1, world.level + 1)); prefs.putInt("unlocked", unlocked); }
        } else if (mode == Mode.DONE) {
            doneT += dt;
            if (doneT > 2 && click) {
                if (world.level + 1 < Campaign.COUNT) enter(Campaign.world(world.level + 1, skill, world.p));
                else { mode = Mode.FINALE; doneT = 0; Audio.music("shift"); }
            }
        } else if (mode == Mode.FINALE) {
            doneT += dt;
            if (doneT > 8 && click) { mode = Mode.TITLE; world = null; sel = 0; }
        } else if (mode != Mode.HELP && click && !ks.contains(KeyEvent.VK_CONTROL)) choose(0);
        World w = world != null ? world : demo;
        if (w == demo) {
            demo.time = clock;
            demo.p.x = 420 + Math.cos(clock * 0.1) * 150; demo.p.y = 240 + Math.sin(clock * 0.1) * 40;
            demo.p.sec = demo.lv.find(demo.p.x, demo.p.y, "0");
            demo.p.ang = clock * 0.07;
            demo.p.z = 20;
        }
        w.view(ren);
        ren.render();
        if (world != null) hud.play(world, map && mode == Mode.PLAY);
        else java.util.Arrays.fill(fb, Hud.W * Renderer.H, fb.length, 0x080c10);
        switch (mode) {
            case PLAY -> { }
            case DONE -> hud.done(world, doneT);
            case FINALE -> hud.finale(doneT);
            case HELP -> hud.help();
            default -> { hud.dim(world == null ? 0.25 : 0.55); hud.title(); hud.menu(rows(), sel, clock); }
        }
    }

    private String[] rows() {
        return switch (mode) {
            case TITLE -> saved != null ? new String[]{"CONTINUE", "NEW SHIFT", "OPTIONS", "CONTROLS", "QUIT"} : new String[]{"NEW SHIFT", "OPTIONS", "CONTROLS", "QUIT"};
            case SKILL -> new String[]{"FIRST DAY", "OLD HAND", "DOUBLE SHIFT", "START AT SHIFT " + (startAt + 1) + (unlocked > 0 ? " <>" : "")};
            case PAUSE -> world.checkpoint != null ? new String[]{"RESUME", "LAST CHECKPOINT", "RESTART SHIFT", "OPTIONS", "CONTROLS", "ABANDON SHIFT"} : new String[]{"RESUME", "RESTART SHIFT", "OPTIONS", "CONTROLS", "ABANDON SHIFT"};
            default -> new String[]{"MOUSE SPEED " + Math.round(sens * 10), "INVERT LOOK " + (invert ? "ON" : "OFF"), "SOUND " + Math.round(Audio.sfxVol * 10), "MUSIC " + Math.round(Audio.musicVol * 10), "BACK"};
        };
    }

    private void press(int k) {
        if (k == KeyEvent.VK_F11 || k == KeyEvent.VK_ENTER && key[KeyEvent.VK_ALT]) { fullscreen(); return; }
        if (mode == Mode.PLAY) {
            if (k == KeyEvent.VK_ESCAPE) { mode = Mode.PAUSE; sel = 0; Audio.ui("menu"); }
            else if (k == KeyEvent.VK_TAB) map = !map;
            else if (k == KeyEvent.VK_E) ctl.use = true;
            else if (k >= KeyEvent.VK_1 && k <= KeyEvent.VK_6) ctl.weapon = k - KeyEvent.VK_1;
            return;
        }
        if (mode == Mode.DONE || mode == Mode.FINALE) return;
        int n = mode == Mode.HELP ? 1 : rows().length;
        switch (k) {
            case KeyEvent.VK_UP, KeyEvent.VK_W -> { sel = (sel + n - 1) % n; Audio.ui("menu"); }
            case KeyEvent.VK_DOWN, KeyEvent.VK_S -> { sel = (sel + 1) % n; Audio.ui("menu"); }
            case KeyEvent.VK_LEFT, KeyEvent.VK_A -> { if (mode == Mode.OPTIONS || mode == Mode.SKILL && sel == 3) choose(-1); }
            case KeyEvent.VK_RIGHT, KeyEvent.VK_D -> { if (mode == Mode.OPTIONS || mode == Mode.SKILL && sel == 3) choose(1); }
            case KeyEvent.VK_ENTER, KeyEvent.VK_SPACE -> { if (mode == Mode.HELP) go(back); else choose(0); }
            case KeyEvent.VK_ESCAPE -> {
                switch (mode) { case PAUSE -> resume(); case SKILL -> go(Mode.TITLE); case OPTIONS, HELP -> go(back); default -> { } }
            }
            default -> { }
        }
    }

    private void go(Mode m) { mode = m; sel = m == Mode.SKILL ? 1 : 0; Audio.ui("menu"); }

    private void resume() { mode = Mode.PLAY; waitRelease = true; }

    /** Step into a shift; arriving counts as its first checkpoint, so quitting between shifts loses nothing. */
    private void enter(World w) {
        world = w;
        entry = saved = w.checkpoint = SaveGame.save(w);
        SaveGame.write(saved);
        w.say(w.level == 0 ? "FIND A WAY TO THE PIER." : "FIND THE WAY OUT.");
        w.big = "SHIFT " + (w.level + 1) + ": " + Campaign.name(w.level);
        w.bigT = 3.5;
        map = false;
        Audio.music(Campaign.music(w.level));
        resume();
    }

    private void restart() {
        World w = SaveGame.load(entry);
        enter(w != null && w.level == world.level ? w : Campaign.world(world.level, skill, null));
    }


    /** Swap in the world held by a snapshot; false if there is none to use. */
    private boolean restore(byte[] data) {
        World w = SaveGame.load(data);
        if (w == null) return false;
        world = w;
        skill = w.skill;
        w.say("BACK ON THE CLOCK.");
        map = false;
        Audio.music(w.mobs.stream().anyMatch(m -> m.boss && m.st != World.St.DEAD) ? Campaign.bossMusic(w.level) : Campaign.music(w.level));
        resume();
        return true;
    }

    /** Activate (dir 0) or adjust (-1/+1) the selected row. */
    private void choose(int dir) {
        Audio.ui("select");
        switch (mode) {
            case SKILL -> {
                if (sel == 3) startAt = Math.floorMod(startAt + (dir == 0 ? 1 : dir), unlocked + 1);
                else { skill = sel; enter(Campaign.world(startAt, skill, null)); }
            }
            case TITLE, PAUSE -> {
                switch (rows()[sel]) {
                    case "CONTINUE" -> restore(saved);
                    case "NEW SHIFT" -> go(Mode.SKILL);
                    case "RESUME" -> resume();
                    case "LAST CHECKPOINT" -> restore(world.checkpoint);
                    case "RESTART SHIFT" -> restart();
                    case "OPTIONS" -> { back = mode; go(Mode.OPTIONS); }
                    case "CONTROLS" -> { back = mode; go(Mode.HELP); }
                    case "ABANDON SHIFT" -> { world = null; go(Mode.TITLE); Audio.music("shift"); }
                    default -> quit();
                }
            }
            case OPTIONS -> {
                int d = dir == 0 ? 1 : dir;
                switch (sel) {
                    case 0 -> sens = cycle(sens, d, 0.1, 3);
                    case 1 -> invert = !invert;
                    case 2 -> Audio.sfxVol = cycle(Audio.sfxVol, d, 0, 1);
                    case 3 -> Audio.musicVol = cycle(Audio.musicVol, d, 0, 1);
                    default -> { if (dir == 0) go(back); }
                }
            }
            default -> { }
        }
    }

    private static double cycle(double v, int d, double lo, double hi) {
        v = Math.round((v + d * 0.1) * 10) / 10.0;
        return v > hi + 1e-9 ? lo : v < lo - 1e-9 ? hi : v;
    }
}
