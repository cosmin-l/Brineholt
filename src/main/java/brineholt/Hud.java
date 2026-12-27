package brineholt;

import brineholt.Level.*;

/** Status bar, weapon in hand, messages, automap and menus, all drawn into the frame buffer. */
final class Hud {
    static final int W = 640, H = 400, BAR = 54;
    private static final int GOLD = 0xFFf0d080, AMBER = 0xFFc07828, PALE = 0xFFe8e8d8, GREY = 0xFF909890, RED = 0xFFff6040, DRED = 0xFFa02018;
    final int[] fb;
    private final int[] bar = new int[W * BAR];

    Hud(int[] fb) {
        this.fb = fb;
        for (int y = 0; y < BAR; y++) for (int x = 0; x < W; x++) {
            int c = Textures.get("hallwall").get(x, 70 + y % 50);
            double k = y < 2 ? 1.5 : y > BAR - 3 ? 0.5 : 0.75;
            for (int[] p : new int[][]{{8, 118}, {126, 236}, {292, 348}, {404, 514}, {522, 632}})
                if (x >= p[0] && x < p[1] && y > 5 && y < BAR - 5) k = x == p[0] || y == 6 ? 0.2 : x == p[1] - 1 || y == BAR - 6 ? 1.2 : 0.3;
            bar[y * W + x] = Tex.mul(c, k);
        }
    }

    private void text(int x, int y, int k, String s, int a, int b) { Font.draw(fb, W, H, x, y, k, s, a, b, true); }

    private void centre(int y, int k, String s, int a, int b) { Font.centre(fb, W, H, W / 2, y, k, s, a, b); }

    private void blit(Tex t, int x0, int y0, int k, int maxY, double light) {
        int l = (int) (Math.min(1.25, light) * 256);
        for (int y = 0; y < t.h * k; y++) {
            int yy = y0 + y;
            if (yy < 0 || yy >= maxY) continue;
            for (int x = 0; x < t.w * k; x++) {
                int xx = x0 + x, c = t.px[y / k * t.w + x / k];
                if (xx < 0 || xx >= W || c >>> 24 == 0) continue;
                fb[yy * W + xx] = c >>> 24 == Tex.BRIGHT ? c : Math.min(255, (c >> 16 & 255) * l >> 8) << 16 | Math.min(255, (c >> 8 & 255) * l >> 8) << 8 | Math.min(255, (c & 255) * l >> 8);
            }
        }
    }

    void play(World w, boolean map) {
        World.Player p = w.p;
        if (map) automap(w);
        else if (!p.dead) {
            double run = Math.min(1, Math.hypot(p.vx, p.vy) / 250) * (p.onGround ? 1 : 0.2);
            int bx = (int) (Math.sin(p.bob) * 11 * run), by = (int) (Math.abs(Math.cos(p.bob)) * 8 * run + (1 - p.raise) * 190 - Math.min(0, p.vz) * -0.01);
            Tex t = w.gunFrame();
            blit(t, W / 2 - t.w + bx, H - BAR - t.h * 2 + 6 + by, 2, H - BAR, 0.5 + p.sec.light * 0.75 + w.flash * 0.4);
            int cx = W / 2, cy = Renderer.H / 2;
            for (int i = 3; i < 7; i++) for (int s = -1; s <= 1; s += 2) { dot(cx + i * s, cy); dot(cx, cy + i * s); }
        }
        if (p.hurtT > 0) tint(200, 20, 10, p.hurtT * 0.8);
        if (p.pickT > 0) tint(230, 200, 90, p.pickT * 0.6);
        if (p.sec.damage > 0 && p.z < p.ground + 4) tint(160, 220, 40, 0.25);
        System.arraycopy(bar, 0, fb, (H - BAR) * W, bar.length);
        int y = H - BAR + 12;
        text(16, y, 1, "HEALTH", GREY, GREY);
        text(16, y + 11, 3, "" + (int) Math.ceil(p.hp), p.hp < 30 ? RED : GOLD, p.hp < 30 ? DRED : AMBER);
        text(134, y, 1, "ARMOR", GREY, GREY);
        text(134, y + 11, 3, "" + (int) Math.ceil(p.armor), GOLD, AMBER);
        int f = p.dead ? 4 : p.hurtT > 0 ? 1 : p.grinT > 0 ? 3 : p.hp < 35 ? 2 : 0;
        blit(Sprites.FACE[f], 300, H - BAR + 6, 1, H - 6, 1);
        for (int g = 0; g < 6; g++) {
            boolean on = p.guns[g];
            int c = !on ? 0xFF3a403c : g == p.want ? GOLD : g > 0 && p.ammo[g] == 0 ? DRED : PALE;
            text(248 + g % 3 * 14, y + 2 + g / 3 * 15, 1, "" + (g + 1), c, c);
        }
        if (p.keys.contains("brass")) blit(Sprites.get("brass"), 358, H - BAR + 6, 1, H, 1);
        if (p.keys.contains("blue")) blit(Sprites.get("blue"), 362, H - BAR + 23, 1, H, 1);
        text(412, y, 1, p.gun == 0 ? "AMMO" : new String[]{"", "RIVETS", "SHELLS", "CHARGE", "CHARGES", "HARPOONS"}[p.gun], GREY, GREY);
        text(412, y + 11, 3, p.gun == 0 ? "--" : "" + p.ammo[p.gun], GOLD, AMBER);
        text(530, y, 1, "CLOCKED OUT", GREY, GREY);
        text(530, y + 13, 2, w.kills + "/" + w.totalKills, GOLD, AMBER);
        if (w.msgT > 0) {
            String m = w.msg;
            int cut = m.length() > 50 ? m.lastIndexOf(' ', 50) : -1;
            text(10, 10, 2, cut > 0 ? m.substring(0, cut) : m, PALE, GOLD);
            if (cut > 0) text(10, 28, 2, m.substring(cut + 1), PALE, GOLD);
        }
        if (w.bigT > 0) centre(90, w.big.length() > 34 ? 2 : 3, w.big, GOLD, AMBER);
        for (World.Mob m : w.mobs) if (m.boss && m.st != World.St.DEAD && !p.dead) {
            int len = (int) (300 * Math.max(0, m.hp) / m.maxHp);
            for (int yy = 0; yy < 8; yy++) for (int xx = 0; xx < 304; xx++)
                fb[(56 + yy) * W + 168 + xx] = yy == 0 || yy == 7 || xx < 2 || xx > 301 ? 0x201010 : xx - 2 < len ? 0xc03020 - yy * 0x080000 : 0x401410;
            centre(44, 1, World.name(m), GOLD, AMBER);
        }
        if (p.dead && p.deadT > 0.8) {
            centre(120, 4, "LOST AT SEA", RED, DRED);
            centre(166, 2, "KILLED BY " + p.killer, PALE, GREY);
            if (p.deadT > 1.5) centre(200, 2, w.checkpoint != null ? "PRESS FIRE TO RETURN TO THE CHECKPOINT" : "PRESS FIRE TO TRY THE SHIFT AGAIN", GOLD, AMBER);
        }
    }

    private void dot(int x, int y) { int i = y * W + x; fb[i] = (fb[i] >> 1 & 0x7f7f7f) + 0x707050; }

    void tint(int r, int g, int b, double a) {
        int k = (int) (Math.max(0, Math.min(0.9, a)) * 256), n = 256 - k;
        for (int i = 0; i < W * (H - BAR); i++) {
            int c = fb[i];
            fb[i] = ((c >> 16 & 255) * n + r * k >> 8) << 16 | ((c >> 8 & 255) * n + g * k >> 8) << 8 | (c & 255) * n + b * k >> 8;
        }
    }

    void dim(double f) { tint(4, 8, 12, f); }

    private void automap(World w) {
        dim(0.75);
        double k = 0.22, s = Math.sin(w.p.ang), c = Math.cos(w.p.ang);
        for (Sector sec : w.lv.sectors) for (Wall q : sec.walls) {
            if (!q.seen) continue;
            int col = 0xd08040;
            if (q.next != null) {
                if (q.next.mover != null) col = q.next.mover.key == null ? 0x60c0a0 : q.next.mover.key.equals("brass") ? 0xffd040 : 0x4090ff;
                else if (sec.mover != null) col = 0x60c0a0;
                else if (Math.abs(q.next.floor - sec.floor) > 1) col = 0x685848; else continue;
            }
            double a = q.x1 - w.p.x, b = q.y1 - w.p.y, d = q.x2 - w.p.x, e = q.y2 - w.p.y;
            line(320 + (a * s - b * c) * k, 173 - (a * c + b * s) * k, 320 + (d * s - e * c) * k, 173 - (d * c + e * s) * k, col);
        }
        line(320, 165, 316, 178, 0xffffff); line(320, 165, 324, 178, 0xffffff); line(316, 178, 324, 178, 0xffffff);
    }

    private void line(double x0, double y0, double x1, double y1, int c) {
        int n = (int) Math.max(1, Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)));
        for (int i = 0; i <= n; i++) {
            int x = (int) (x0 + (x1 - x0) * i / n), y = (int) (y0 + (y1 - y0) * i / n);
            if (x >= 0 && y >= 0 && x < W && y < H - BAR) fb[y * W + x] = c;
        }
    }

    void title() {
        centre(42, 9, "BRINEHOLT", GOLD, DRED);
        centre(116, 2, "SOMETHING CAME UP WITH THE NIGHT CATCH", PALE, GREY);
    }

    void menu(String[] rows, int sel, double t) {
        int y = 168;
        for (int i = 0; i < rows.length; i++, y += 27) {
            centre(y, 3, rows[i], i == sel ? 0xFFffffff : GOLD, i == sel ? GOLD : AMBER);
            if (i == sel) {
                Tex o = Sprites.get("orb");
                int d = Font.width(rows[i], 3) / 2 + 30, b = (int) (Math.sin(t * 6) * 3);
                blit(o, W / 2 - d - 12 + b, y - 2, 1, H, 1); blit(o, W / 2 + d - 12 - b, y - 2, 1, H, 1);
            }
        }
    }

    void help() {
        dim(0.6);
        centre(24, 4, "HOW TO WORK", GOLD, AMBER);
        String[] s = {"W A S D  MOVE", "MOUSE  LOOK    ARROWS ALSO LOOK", "LEFT BUTTON / CTRL  FIRE", "E  OPEN, PUSH, RIDE LIFTS, MEDDLE", "SPACE  JUMP       C  CROUCH",
                "SHIFT  WALK       TAB  MAP", "1-6 / WHEEL  WEAPONS", "F11  FULL SCREEN  ESC  MENU", "", "BRASS KEY OPENS THE CANNERY.", "BLUE VALVE KEY OPENS COLD STORE.", "RED BARRELS ARE NOT FURNITURE."};
        for (int i = 0; i < s.length; i++) centre(74 + i * 22, 2, s[i], i > 8 ? GOLD : PALE, i > 8 ? AMBER : GREY);
        centre(362, 1, "ESC TO GO BACK", GREY, GREY);
    }

    void done(World w, double t) {
        dim(0.65);
        centre(24, 5, "SHIFT " + (w.level + 1) + " OVER", GOLD, DRED);
        centre(68, 2, Campaign.name(w.level), PALE, GREY);
        int s = (int) w.time;
        String[] a = {"TIME", "CLOCKED OUT", "SECRETS"}, b = {s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60, w.kills + " / " + w.totalKills, w.secrets + " / " + w.totalSecrets};
        for (int i = 0; i < 3 && t > i * 0.5 + 0.4; i++) { text(150, 100 + i * 34, 3, a[i], PALE, GREY); text(410, 100 + i * 34, 3, b[i], GOLD, AMBER); }
        if (t > 2) {
            String[] e = Campaign.ending(w.level);
            for (int i = 0; i < 3; i++) centre(224 + i * 22, 2, e[i], PALE, GREY);
            if (w.level + 1 < Campaign.COUNT) centre(304, 2, "NEXT: " + Campaign.name(w.level + 1), GOLD, AMBER);
            centre(330, 2, "PRESS FIRE", GOLD, AMBER);
        }
    }

    void finale(double t) {
        dim(0.8);
        centre(28, 5, "HOME BY MORNING", GOLD, DRED);
        String[] s = {"MOTHER FATHOM SINKS, AND FOR ONCE THE SEA", "HAS NOTHING TO ADD.", "", "UP AND DOWN THE COAST THE GREEN LIGHTS", "GO OUT, ONE WINDOW AT A TIME.", "", "MAGDA VOSS ROWS IN WITH THE SUN BEHIND HER,", "WALKS TO THE CANNERY OFFICE,", "AND PUTS IN FOR TWENTY-FOUR SHIFTS", "OF OVERTIME."};
        for (int i = 0; i < s.length && t > 0.6 + i * 0.7; i++) centre(92 + i * 23, 2, s[i], PALE, GREY);
        if (t > 8) centre(324, 2, "THE END - PRESS FIRE", GOLD, AMBER);
    }

    void loading(double f, String s) {
        for (int i = 0; i < fb.length; i++) fb[i] = 0x0a1216;
        centre(120, 8, "BRINEHOLT", GOLD, DRED);
        for (int y = 0; y < 12; y++) for (int x = 0; x < 300; x++) fb[(230 + y) * W + 170 + x] = x < 300 * f ? 0xc07828 : 0x243034;
        centre(256, 1, s, GREY, GREY);
    }
}
