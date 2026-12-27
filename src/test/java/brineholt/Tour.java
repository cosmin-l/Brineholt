package brineholt;

import java.awt.*;
import java.awt.image.*;
import java.io.File;
import javax.imageio.ImageIO;

/** Dev tool: one still from each of several rooms per shift. Args: first last */
final class Tour {
    public static void main(String[] a) throws Exception {
        Textures.init(); Sprites.init();
        int lo = Integer.parseInt(a[0]), hi = Integer.parseInt(a[1]);
        BufferedImage o = new BufferedImage(4 * 480, (hi - lo + 1) * 260, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = o.createGraphics();
        for (int l = lo; l <= hi; l++) {
            World w = Campaign.world(l - 1, 1, null);
            java.util.List<Level.Sector> big = w.lv.sectors.stream().filter(s -> s.parent == null && s.mover == null && s.x1 - s.x0 > 420).toList();
            for (int i = 0; i < 4; i++) {
                Level.Sector s = big.get(i * (big.size() - 1) / 3);
                BufferedImage fb = new BufferedImage(640, 346, BufferedImage.TYPE_INT_RGB);
                Renderer r = new Renderer(((DataBufferInt) fb.getRaster().getDataBuffer()).getData(), 640);
                if (s.onEnter != null && s.onEnter.contains("boss")) w.run("spawn:boss");
                w.p.x = s.x0 + 50; w.p.y = s.cy(); w.p.sec = s; w.p.z = s.floor; w.p.ang = 0.12; w.p.eye = 60;
                w.view(r); r.render();
                g.drawImage(fb, i * 480, (l - lo) * 260, 480, 260, null);
            }
        }
        ImageIO.write(o, "png", new File("build/shots/tour" + lo + ".png"));
    }
}
