package brineholt;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Dev tool: Montage out name name ... tiles build/shots/bot_name.png two across. */
final class Montage {
    public static void main(String[] a) throws Exception {
        int n = a.length - 1;
        BufferedImage o = new BufferedImage(1280, (n + 1) / 2 * 400, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = o.createGraphics();
        for (int i = 0; i < n; i++) g.drawImage(ImageIO.read(new File("build/shots/bot_" + a[i + 1] + ".png")), i % 2 * 640, i / 2 * 400, null);
        ImageIO.write(o, "png", new File("build/shots/" + a[0] + ".png"));
    }
}
