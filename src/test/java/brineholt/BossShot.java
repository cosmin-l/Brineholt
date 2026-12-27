package brineholt;

import java.awt.*;
import java.awt.image.*;
import java.io.File;
import javax.imageio.ImageIO;

/** Dev tool: portraits of the bosses mid-fight, with the HUD, plus the ending screen. */
final class BossShot {
    public static void main(String[] a) throws Exception {
        Textures.init(); Sprites.init();
        BufferedImage o = new BufferedImage(1280, 1200, BufferedImage.TYPE_INT_RGB);
        int n = 0;
        for (int l : new int[]{7, 12, 23, 23, 23, 23}) {
            World w = Campaign.world(l, 1, null);
            w.god = true;
            Level.Sector home = w.lv.sectors.stream().filter(s -> s.onEnter != null && s.onEnter.contains("boss")).findFirst().orElseThrow();
            String e = home.onEnter; home.onEnter = null; w.run(e);
            World.Mob m = w.mobs.stream().filter(q -> q.boss).findFirst().orElseThrow();
            w.p.sec = m.sec; w.p.x = m.x - (l == 23 ? 420 : 260); w.p.y = m.y - 60; w.p.z = m.sec.floor;
            BufferedImage fb = new BufferedImage(640, 400, BufferedImage.TYPE_INT_RGB);
            int[] px = ((DataBufferInt) fb.getRaster().getDataBuffer()).getData();
            Renderer r = new Renderer(px, 640);
            World.Ctl c = new World.Ctl();
            for (int i = 0; i < 100 + n * 37; i++) { w.p.ang = Math.atan2(m.y - w.p.y, m.x - w.p.x); w.tick(1 / 60.0, c); }
            w.p.pitch = 40;
            w.view(r); r.render();
            Hud h = new Hud(px);
            h.play(w, false);
            if (n == 5) h.finale(20);
            o.createGraphics().drawImage(fb, n % 2 * 640, n / 2 * 400, null);
            n++;
        }
        ImageIO.write(o, "png", new File("build/shots/bosses.png"));
    }
}
