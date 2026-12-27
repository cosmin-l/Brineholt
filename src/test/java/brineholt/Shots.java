package brineholt;

import java.awt.*;
import java.awt.image.*;
import java.io.File;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;

/** Dev tool: contact sheets of the generated art and stills of the map, written to build/shots. */
final class Shots {
    static BufferedImage img(Tex t) {
        BufferedImage b = new BufferedImage(t.w, t.h, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < t.px.length; i++) b.setRGB(i % t.w, i / t.w, t.px[i] >>> 24 == 0 ? 0 : t.px[i] | 0xFF000000);
        return b;
    }

    static void sheet(String name, List<Tex> ts, int k) throws Exception {
        BufferedImage o = new BufferedImage(1500, 1000, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = o.createGraphics();
        g.setColor(new Color(70, 70, 90)); g.fillRect(0, 0, 1500, 1000);
        int x = 0, y = 0, rh = 0;
        for (Tex t : ts) {
            if (x + t.w * k > 1500) { x = 0; y += rh + 2; rh = 0; }
            g.drawImage(img(t), x, y, t.w * k, t.h * k, null);
            x += t.w * k + 2; rh = Math.max(rh, t.h * k);
        }
        ImageIO.write(o, "png", new File("build/shots/" + name + ".png"));
    }

    static void init() { Textures.init(); Sprites.init(); }

    static String map() throws Exception { return Files.readString(Path.of("src/main/resources/maps/shift1.map")); }

    public static void main(String[] a) throws Exception {
        long t0 = System.currentTimeMillis();
        init();
        System.out.println("assets ms " + (System.currentTimeMillis() - t0));
        List<Tex> l = new ArrayList<>();
        for (String m : new String[]{"drudge", "snapper", "lampray", "bellows", "foreman"}) {
            Sprites.Set8 s = Sprites.MOBS.get(m);
            l.add(s.walk[0][0]); l.add(s.walk[1][1]); l.add(s.walk[1][2]); l.add(s.walk[0][4]); l.add(s.attack[1][0]); l.add(s.die[1]); l.add(s.die[4]);
        }
        sheet("mobs", l, 2);
        l.clear();
        for (Tex[] g : Sprites.GUNS) l.addAll(Arrays.asList(g));
        sheet("guns", l, 1);
        l.clear();
        l.addAll(Arrays.asList(Sprites.FACE)); l.addAll(new TreeMap<>(Sprites.ONE).values()); l.addAll(Arrays.asList(Sprites.BOOM));
        sheet("items", l, 2);
        Level lv = new Level(map(), Textures::get);
        System.out.println(lv.sectors.size() + " sectors, warnings " + lv.warnings);
        double[][] cams = {{72, 208, 0, 0}, {600, 200, 45, 0}, {1000, 330, 190, 0}, {180, 500, 40, 0}, {1072, 200, 270, 1}, {1000, -350, 45, 1}, {1220, 40, 30, 0}, {1900, 20, 150, 0},
                {2150, 240, 215, 2}, {1330, 500, 45, 0}, {1340, 1060, 320, 0}, {2100, 640, 60, 0}, {2380, 430, 315, 0}, {60, 540, 150, 0}, {1090, 960, 45, 0}, {840, 400, 270, 0}};
        int n = 0;
        BufferedImage o = null;
        Graphics2D g = null;
        for (double[] c : cams) {
            if (n % 4 == 0) { o = new BufferedImage(1280, 692, BufferedImage.TYPE_INT_RGB); g = o.createGraphics(); }
            BufferedImage fb = new BufferedImage(640, 346, BufferedImage.TYPE_INT_RGB);
            Renderer r = new Renderer(((DataBufferInt) fb.getRaster().getDataBuffer()).getData(), 640);
            r.sky = Textures.sky;
            r.x = c[0]; r.y = c[1]; r.ang = Math.toRadians(c[2]);
            r.cam = lv.find(c[0], c[1], "" + (int) c[3]);
            r.z = r.cam.floorAt(c[0], c[1]) + 44;
            r.render();
            g.drawImage(fb, n % 2 * 640, n / 2 % 2 * 346, null);
            if (++n % 4 == 0) ImageIO.write(o, "png", new File("build/shots/map" + n / 4 + ".png"));
        }
    }
}
