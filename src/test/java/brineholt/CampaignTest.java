package brineholt;

import static org.junit.jupiter.api.Assertions.*;

import java.io.*;
import java.util.*;
import java.util.stream.IntStream;
import org.junit.jupiter.api.*;

class CampaignTest {
    @BeforeAll static void art() { Textures.init(); Sprites.init(); }

    /** Shifts 2-24 are each finished, start to exit, through the ordinary controls. */
    @Test void everyShiftCanBeFinished() {
        List<String> bad = IntStream.range(1, Campaign.COUNT).parallel().mapToObj(l -> Runner.play(l, 1, true)).filter(s -> !s.contains(" ok ")).toList();
        assertEquals(List.of(), bad);
    }

    @Test void mapsAreSound() {
        assertEquals(24, Campaign.COUNT);
        for (int l = 1; l < Campaign.COUNT; l++) {
            Level v = Campaign.world(l, 1, null).lv;
            assertEquals(List.of(), v.warnings, "shift " + (l + 1));
            assertEquals(1, v.sectors.stream().filter(s -> s.exit).count());
            for (Level.Sector s : v.sectors) for (Level.Wall w : s.walls)
                assertTrue(Arrays.stream(s.walls).anyMatch(q -> Math.hypot(q.x1 - w.x2, q.y1 - w.y2) < 1e-6), "open loop in " + s + ", shift " + (l + 1));
            // no two sectors may claim the same spot
            Random r = new Random(l);
            for (int i = 0; i < 3000; i++) {
                Level.Sector a = v.sectors.get(r.nextInt(v.sectors.size()));
                double x = a.x0 + r.nextDouble() * (a.x1 - a.x0), y = a.y0 + r.nextDouble() * (a.y1 - a.y0);
                assertTrue(v.sectors.stream().filter(s -> s.contains(x, y)).count() <= 1, "overlap in shift " + (l + 1) + " at " + x + "," + y);
            }
        }
    }

    @Test void secretsCanBeReached() {
        for (int l = 1; l < Campaign.COUNT; l++) {
            World w = Campaign.world(l, 1, null);
            w.p.keys.addAll(List.of("brass", "blue"));
            for (Level.Sector s : w.lv.sectors) for (Level.Wall q : s.walls) if (q.gate != null) q.lift = q.liftTo = 1;
            w.mobs.clear();
            Runner r = new Runner(w, true);
            for (Level.Sector s : w.lv.sectors) if (s.secret) assertTrue(r.walk(s.cx(), s.cy(), 20, true, 120), "secret in shift " + (l + 1));
            assertEquals(w.totalSecrets, w.secrets);
        }
    }

    @Test void bossesAreWhereTheyShouldBe() {
        for (int l = 0; l < Campaign.COUNT; l++) assertEquals(!List.of(0, 7, 12, 17, 23).contains(l), Campaign.world(l, 1, null).exitOpen(), "shift " + (l + 1));
        assertTrue(Campaign.world(23, 1, null).lv.spawns.stream().anyMatch(s -> s.type().equals("fathom")));
    }

    @Test void gearCarriesOverButKeysDoNot() {
        World a = Campaign.world(1, 1, null);
        a.p.guns[5] = true; a.p.ammo[5] = 13; a.p.armor = 42; a.p.hp = 9; a.p.keys.add("brass");
        World b = Campaign.world(2, 1, a.p);
        assertTrue(b.p.guns[5]);
        assertEquals(13, b.p.ammo[5]);
        assertEquals(42, b.p.armor);
        assertEquals(75, b.p.hp);
        assertTrue(b.p.keys.isEmpty());
    }

    @Test void savesRememberTheirShift() {
        for (int l : new int[]{0, 9, 23}) {
            byte[] s = SaveGame.save(Campaign.world(l, 2, null));
            World w = SaveGame.load(s);
            assertEquals(l, w.level);
            assertEquals(2, w.skill);
            assertArrayEquals(s, SaveGame.save(w));
        }
    }

    /** Files written before the campaign existed have no shift number and must still open. */
    @Test void oldSavesStillLoad() throws IOException {
        byte[] s = SaveGame.save(Campaign.world(0, 1, null));
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        new DataOutputStream(o).writeInt(0x4252494E);
        new DataOutputStream(o).writeInt(1);
        o.write(s, 12, s.length - 12);
        World w = SaveGame.load(o.toByteArray());
        assertNotNull(w);
        assertEquals(0, w.level);
    }

    @Test void savingDoesNotTouchTheWeaponInHand() {
        World w = Campaign.world(5, 1, null);
        w.p.gun = 2; w.p.want = 1; w.p.seq = 4;
        SaveGame.save(w);
        assertEquals(2, w.p.gun);
    }
}
