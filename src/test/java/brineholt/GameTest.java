package brineholt;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.*;

class GameTest {
    @BeforeAll static void art() { Textures.init(); Sprites.init(); }

    private static World world() { return new World(new Level(Main.mapText(), Textures::get), 1); }

    @Test void mapIsSound() {
        Level l = world().lv;
        assertEquals(java.util.List.of(), l.warnings);
        for (Level.Sector s : l.sectors) for (Level.Wall w : s.walls) {
            long next = java.util.Arrays.stream(s.walls).filter(v -> Math.hypot(v.x1 - w.x2, v.y1 - w.y2) < 1e-6).count();
            assertTrue(next > 0, "open wall loop in " + s);
            if (w.next != null) assertSame(w, w.twin.twin);
        }
    }

    @Test void roomsReallyOverlap() {
        Level l = world().lv;
        assertEquals("road", l.find(1072, 200, "0").name);
        assertEquals("tunnel", l.find(1072, 200, "1").name);
    }

    /** The whole shift, start to boat, through the ordinary controls. */
    @Test void levelCanBeFinished() {
        Bot b = new Bot(1, true);
        b.run();
        assertTrue(b.w.finished);
        assertTrue(b.w.bossDead);
    }

    /** Every checkpoint on the route survives a round trip byte for byte, and the last can be played to the end. */
    @Test void checkpointsRestoreTheWholeGame() {
        Bot b = new Bot(1, true);
        b.run();
        assertEquals(7, b.saves.size());
        World w = null;
        for (byte[] s : b.saves) {
            w = SaveGame.load(s);
            assertNotNull(w);
            assertArrayEquals(s, SaveGame.save(w));
        }
        assertTrue(w.p.keys.containsAll(java.util.List.of("brass", "blue")));
        assertTrue(w.kills > 20);
        assertFalse(w.bossDead);
        Bot again = new Bot(w, true);
        again.finale();
        assertTrue(again.w.finished);
    }

    @Test void damagedSavesAreRefusedAndWeakPlayersGetHealth() {
        World w = world();
        w.p.hp = 3;
        byte[] s = SaveGame.save(w);
        assertEquals(SaveGame.MIN_HP, SaveGame.load(s).p.hp);
        assertNull(SaveGame.load(java.util.Arrays.copyOf(s, s.length / 2)));
        assertNull(SaveGame.load(new byte[]{1, 2, 3}));
        assertNull(SaveGame.load(null));
    }

    @Test void saveFileRoundTrip(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) {
        java.nio.file.Path old = SaveGame.file;
        try {
            SaveGame.file = dir.resolve("sub").resolve("test.sav");
            assertNull(SaveGame.read());
            byte[] s = SaveGame.save(world());
            assertTrue(SaveGame.write(s));
            assertTrue(SaveGame.write(s));
            assertArrayEquals(s, SaveGame.read());
            SaveGame.delete();
            assertNull(SaveGame.read());
        } finally { SaveGame.file = old; }
    }

    private static void walkIntoSecret(double x, double y, String layer, double deg, boolean blast) {
        World w = world();
        w.god = true;
        w.mobs.clear();
        w.p.x = x; w.p.y = y; w.p.sec = w.lv.find(x, y, layer); w.p.z = w.p.sec.floorAt(x, y); w.p.ang = Math.toRadians(deg);
        World.Ctl c = new World.Ctl();
        w.tick(1 / 60.0, c);
        if (blast) w.explode(x, y, w.p.z + 20, w.p.sec, 190, 100, null);
        c.use = !blast;
        w.tick(1 / 60.0, c);
        c.use = false;
        for (int i = 0; i < 30; i++) w.tick(1 / 60.0, c);
        c.fwd = 1;
        for (int i = 0; i < 90 && w.secrets == 0; i++) w.tick(1 / 60.0, c);
        assertEquals(1, w.secrets);
    }

    @Test void washroomSecret() { walkIntoSecret(-32, 690, "0", 90, false); }
    @Test void sewerSecret() { walkIntoSecret(985, -256, "1", 180, false); }
    @Test void iceSecret() { walkIntoSecret(2400, 880, "0", 0, true); }

    @Test void containerSecretIsAJumpFromTheOfficeWindow() {
        World w = world();
        w.god = true;
        w.mobs.clear();
        w.p.x = 1960; w.p.y = 208; w.p.sec = w.lv.need("office"); w.p.z = 160; w.p.ang = Math.PI;
        World.Ctl c = new World.Ctl();
        c.fire = true;                                   // break the glass first
        for (int i = 0; i < 40; i++) w.tick(1 / 60.0, c);
        c.fire = false;
        c.fwd = 1;
        for (int i = 0; i < 120 && w.secrets == 0; i++) w.tick(1 / 60.0, c);
        assertEquals(1, w.secrets);
    }

    @Test void everySoundExists() {
        Audio.init();
        for (String s : "rivet scatter reload arc harpoon swing clank ping gate thwack boom fuse bounce door lift crush switch locked item ammo weapon key secret glass step splash steam fizz splat orb menu select flush hurt jump die music_shift music_boss".split(" "))
            assertTrue(Audio.has(s), s);
        for (String m : Sprites.MOBS.keySet()) for (String e : new String[]{"see", "pain", "die"}) assertTrue(Audio.has(m + "_" + e), m + e);
        for (float v : Audio.data("music_boss")) assertTrue(Float.isFinite(v) && Math.abs(v) <= 1);
    }

    @Test void rendererIsFastEnough() {
        World w = world();
        Renderer r = new Renderer(new int[640 * 400], 640);
        r.sky = Textures.sky;
        for (int i = 0; i < 60; i++) { w.view(r); r.render(); }
        long t = System.nanoTime();
        for (int i = 0; i < 100; i++) { w.p.ang += 0.06; w.view(r); r.render(); }
        double ms = (System.nanoTime() - t) / 1e8;
        System.out.printf("frame %.2f ms%n", ms);
        assertTrue(ms < 16, ms + " ms per frame");
    }
}
