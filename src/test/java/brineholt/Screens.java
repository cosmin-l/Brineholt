package brineholt;

import java.awt.image.*;
import java.io.File;
import java.nio.file.*;
import javax.imageio.ImageIO;

/** Dev tool: gameplay stills for the README, taken while the headless player fights through several shifts. */
final class Screens {
    public static void main(String[] a) throws Exception {
        Textures.init(); Sprites.init();
        Path dir = Path.of("build/shots/readme");
        Files.createDirectories(dir);
        for (int l : new int[]{1, 3, 5, 8, 11, 14, 17, 19, 21, 23}) {
            try (var old = Files.newDirectoryStream(Path.of("build/shots"), "bot_fight*.png")) { for (Path p : old) Files.delete(p); }
            Runner r = new Runner(Campaign.world(l, 1, null), true);
            r.shots = true;
            try { r.run(); } catch (IllegalStateException e) { System.out.println(l + 1 + ": " + e.getMessage()); }
            try (var now = Files.newDirectoryStream(Path.of("build/shots"), "bot_fight*.png")) {
                for (Path p : now) Files.copy(p, dir.resolve("s" + (l + 1) + p.getFileName().toString().substring(3)), StandardCopyOption.REPLACE_EXISTING);
            }
        }
        // title screen, composed as Main does it
        BufferedImage img = new BufferedImage(640, 400, BufferedImage.TYPE_INT_RGB);
        int[] fb = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
        World w = Campaign.world(0, 0, null);
        w.p.x = 200; w.p.y = 230; w.p.z = 20; w.p.ang = 0.1;
        Renderer ren = new Renderer(fb, 640);
        w.view(ren); ren.render();
        Hud h = new Hud(fb);
        java.util.Arrays.fill(fb, 640 * Renderer.H, fb.length, 0x080c10);
        h.dim(0.25); h.title(); h.menu(new String[]{"NEW SHIFT", "OPTIONS", "CONTROLS", "QUIT"}, 0, 0);
        ImageIO.write(img, "png", dir.resolve("title.png").toFile());
        // contact sheet for choosing
        File[] fs = dir.toFile().listFiles((d, n) -> n.endsWith(".png"));
        java.util.Arrays.sort(fs);
        int cols = 8;
        BufferedImage o = new BufferedImage(cols * 240, (fs.length + cols - 1) / cols * 162, BufferedImage.TYPE_INT_RGB);
        var g = o.createGraphics();
        for (int i = 0; i < fs.length; i++) {
            g.drawImage(ImageIO.read(fs[i]), i % cols * 240, i / cols * 162, 240, 150, null);
            g.drawString(fs[i].getName(), i % cols * 240 + 4, i / cols * 162 + 161);
        }
        ImageIO.write(o, "png", new File("build/shots/choose.png"));
        System.out.println(fs.length + " stills");
    }
}
