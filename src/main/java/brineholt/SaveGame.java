package brineholt;

import brineholt.Level.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/**
 * Checkpoint snapshots. One routine, {@link #sync}, walks the whole game state for both saving and
 * loading, so the two can never disagree about the format. Shots in flight and particles are left out.
 */
final class SaveGame {
    private static final int MAGIC = 0x4252494E, VERSION = 2;
    /** Nobody should be stuck reloading a checkpoint they reached half dead. */
    static final double MIN_HP = 50;
    static Path file = Path.of(System.getProperty("user.home"), ".brineholt", "checkpoint.sav");

    private final DataOutputStream out;
    private final DataInputStream in;

    private SaveGame(DataOutputStream out, DataInputStream in) { this.out = out; this.in = in; }

    // ------------------------------------------------------------ public face

    static byte[] save(World w) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try {
            DataOutputStream o = new DataOutputStream(b);
            o.writeInt(MAGIC);
            o.writeInt(VERSION);
            o.writeInt(w.level);
            o.writeInt(Campaign.text(w.level).hashCode());
            o.writeInt(w.skill);
            new SaveGame(o, null).sync(w);
        } catch (IOException e) { throw new UncheckedIOException(e); }
        return b.toByteArray();
    }

    /** Rebuild a world from a snapshot, or null if it is damaged or belongs to another version of the map. */
    static World load(byte[] data) {
        if (data == null) return null;
        try {
            DataInputStream i = new DataInputStream(new ByteArrayInputStream(data));
            if (i.readInt() != MAGIC) return null;
            int v = i.readInt(), l = v == 1 ? 0 : i.readInt();     // version 1 knew only the first shift
            if (v < 1 || v > VERSION || l < 0 || l >= Campaign.COUNT || i.readInt() != Campaign.text(l).hashCode()) return null;
            World w = Campaign.world(l, i.readInt(), null);
            new SaveGame(null, i).sync(w);
            w.p.hp = Math.max(w.p.hp, MIN_HP);
            w.checkpoint = data;
            return w;
        } catch (IOException | RuntimeException e) {
            System.err.println("Ignoring unreadable checkpoint: " + e);
            return null;
        }
    }

    static byte[] read() {
        try { return Files.exists(file) ? Files.readAllBytes(file) : null; } catch (IOException e) { return null; }
    }

    /** Written beside the old save and swapped in, so a crash cannot leave half a file. */
    static boolean write(byte[] data) {
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.write(tmp, data);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            System.err.println("Could not write checkpoint: " + e);
            return false;
        }
    }

    static void delete() {
        try { Files.deleteIfExists(file); } catch (IOException e) { System.err.println("Could not remove checkpoint: " + e); }
    }

    // ------------------------------------------------------------ each call writes its argument, or reads a replacement

    private double d(double v) throws IOException { if (in != null) return in.readDouble(); out.writeDouble(v); return v; }
    private int i(int v) throws IOException { if (in != null) return in.readInt(); out.writeInt(v); return v; }
    private boolean b(boolean v) throws IOException { if (in != null) return in.readBoolean(); out.writeBoolean(v); return v; }
    private String s(String v) throws IOException { if (in != null) return in.readUTF(); out.writeUTF(v); return v; }

    private int count(int n) throws IOException {
        n = i(n);
        if (n < 0 || n > 10000) throw new IOException("bad count " + n);
        return n;
    }

    private void set(Set<String> v) throws IOException {
        List<String> l = new ArrayList<>(v);
        int n = count(l.size());
        if (in != null) v.clear();
        for (int k = 0; k < n; k++) { String t = s(in == null ? l.get(k) : null); if (in != null) v.add(t); }
    }

    private void body(World w, World.Body o) throws IOException {
        o.x = d(o.x); o.y = d(o.y); o.z = d(o.z);
        o.vx = d(o.vx); o.vy = d(o.vy); o.vz = d(o.vz);
        o.ang = d(o.ang);
        o.onGround = b(o.onGround); o.fly = b(o.fly);
        o.sec = w.lv.sectors.get(i(o.sec == null ? -1 : o.sec.id));
    }

    private void sync(World w) throws IOException {
        w.time = d(w.time);
        w.kills = i(w.kills); w.totalKills = i(w.totalKills); w.secrets = i(w.secrets);
        w.bossDead = b(w.bossDead);
        // level
        for (Sector s : w.lv.sectors) {
            s.floor = d(s.floor); s.ceil = d(s.ceil);
            s.scrollX = d(s.scrollX); s.scrollY = d(s.scrollY);
            s.found = b(s.found);
            if (!b(s.onEnter != null)) s.onEnter = null;
            if (!b(s.checkpoint)) s.checkpoint = false;
            Mover m = s.mover;
            if (m != null) { m.target = d(m.target); m.wait = d(m.wait); m.speed = d(m.speed); m.crack = b(m.crack); }
            for (Wall a : s.walls) {
                if (!b(a.mask != null)) a.mask = null;
                a.blocks = b(a.blocks); a.seen = b(a.seen);
                a.lift = d(a.lift); a.liftTo = d(a.liftTo);
                for (Decal c : a.decals) if (c.action != null) c.on = b(c.on);
            }
        }
        Set<String> takes = new TreeSet<>(w.lv.onTake.keySet());
        set(takes);
        w.lv.onTake.keySet().retainAll(takes);
        // player
        World.Player p = w.p;
        body(w, p);
        p.pitch = d(p.pitch); p.hp = d(p.hp); p.armor = d(p.armor); p.eye = d(p.eye); p.crouch = b(p.crouch);
        for (int g = 0; g < 6; g++) { p.guns[g] = b(p.guns[g]); p.ammo[g] = i(p.ammo[g]); }
        int held = i(p.want);
        if (in != null) p.gun = p.want = held;      // saving must not disturb a shot in progress
        set(p.keys);
        // creatures, items, furniture
        int n = count(w.mobs.size());
        if (in != null) w.mobs.clear();
        for (int k = 0; k < n; k++) {
            String t = s(in == null ? w.mobs.get(k).type : null);
            World.Mob m = in == null ? w.mobs.get(k) : w.addMob(new Spawn(t, 0, 0, 0, 0, null, p.sec));
            body(w, m);
            m.hp = d(m.hp); m.speed = d(m.speed); m.t = d(m.t); m.gone = b(m.gone);
            int st = i((m.st == World.St.ATTACK || m.st == World.St.PAIN ? World.St.CHASE : m.st).ordinal());
            if (in != null) { m.st = World.St.values()[st]; m.cool = 1; }
        }
        n = count(w.items.size());
        if (in != null) w.items.clear();
        for (int k = 0; k < n; k++) {
            World.Item o = in == null ? w.items.get(k) : new World.Item();
            o.type = s(o.type);
            body(w, o);
            if (in != null) { Sprites.get(o.type); w.items.add(o); }
        }
        n = count(w.props.size());
        if (in != null) w.props.clear();
        for (int k = 0; k < n; k++) {
            World.Prop o = in == null ? w.props.get(k) : new World.Prop();
            o.type = s(o.type);
            body(w, o);
            o.r = d(o.r); o.h = d(o.h); o.hp = d(o.hp); o.uses = i(o.uses);
            if (in != null) { Sprites.get(o.type); w.props.add(o); }
        }
    }
}
