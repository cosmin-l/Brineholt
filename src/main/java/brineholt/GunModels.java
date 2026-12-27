package brineholt;

/** First-person weapon models. Barrels run along -z; the grip sits near the origin. */
final class GunModels {
    /** Animation frames per weapon; frame 0 is idle. */
    static final int[] FRAMES = {4, 3, 6, 3, 4, 4};
    static final int VW = 330, VH = 150;
    private static final int GLOVE = 0xd06020, SLEEVE = 0x2c5a60, STEEL = 0x9aa2a6, DARK = 0x33383c, BRASS = 0xc89038, WOOD = 0x6a3c1c;

    /** Placement per frame: x, y, z, yaw, pitch, roll. */
    private static final double[][] WRENCH = {{7, -9, -20, 25, 10, -20}, {9, -4, -20, 5, 40, -30}, {-1, -5, -23, 30, -30, 30}, {-8, -11, -22, 40, -45, 60}};
    private static final double[][] CHARGE = {{6, -8, -17, 0, 5, 0}, {8, -4, -15, 0, 35, 0}, {3, -6, -21, 0, -20, 0}, {4, -16, -18, 0, -10, 0}};

    private static Tex place(Sdf s, double[] p) { return s.persp(VW, VH, 170, p[0], p[1], p[2], p[3], p[4], p[5]); }

    static Tex view(int gun, int f) {
        Sdf s = new Sdf();
        build(s, gun, f, true);
        return switch (gun) {
            case 0 -> place(s, WRENCH[f]);
            case 4 -> place(s, CHARGE[f]);
            default -> {
                double kick = switch (gun) { case 1 -> new double[]{0, 2.2, 1}[f]; case 2 -> new double[]{0, 4, 2, 0.5, 0.5, 0.5}[f];
                    case 3 -> f * 0.4; default -> new double[]{0, 4, 2.4, 1}[f]; };
                double tip = gun == 2 && f >= 3 ? (f == 4 ? 26 : 14) : kick * 2.2;
                yield s.persp(VW, VH, 170, gun == 1 ? 5 : 6, -7.4 - (gun == 2 && f >= 3 ? 1.6 : 0), -15 + kick, 7, 3 + tip, gun == 2 && f >= 3 ? -8 : 0);
            }
        };
    }

    private static void hand(Sdf s, double x, double y, double z, boolean left) {
        int d = left ? 1 : -1;
        s.ell(x, y, z, 2.3, 2.5, 2.8, GLOVE).k(1).gloss(0.6).grain(0.1);
        for (int i = 0; i < 4; i++) s.cap(x + d * 1.6, y + 1.7 - i * 1.15, z - 1.4, x - d * 1.2, y + 1.6 - i * 1.15, z - 2.7, 0.85, 0.75, GLOVE).k(0.35).gloss(0.6).grain(0.1);
        s.cap(x - d * 1.8, y + 1.2, z + 0.6, x - d * 1.7, y + 2.5, z - 2, 0.95, 0.8, GLOVE).k(0.5).gloss(0.6).grain(0.1);
        s.cap(x, y - 1, z + 2, x + (left ? -4 : 3), y - 7, z + 9, 2.6, 3.4, SLEEVE).k(0.6).grain(0.4);
        s.tor(x + (left ? -0.6 : 0.5), y - 1.9, z + 3.1, 2.7, 0.7, GLOVE).rot(50, 0, 0).k(0.4);
    }

    static void build(Sdf s, int gun, int f, boolean hands) {
        switch (gun) {
            case 0 -> {   // pipe wrench
                s.cap(0, 0, 3, 0, 0, -11, 1.1, 1.0, 0xa8281c).gloss(0.7);
                s.box(0, 0.3, -13, 1.2, 2.2, 3, 0.4, STEEL).gloss(1);
                s.box(0, 3.4, -15.4, 1.1, 1.1, 2.8, 0.3, STEEL).gloss(1);
                s.box(0, -1.6, -17, 1.1, 0.9, 2.2, 0.3, 0x7a8286).gloss(1);
                s.cyl(0, 2, -11, 1.7, 0.9, BRASS).rot(90, 0, 0);
                for (int i = 0; i < 4; i++) s.box(0, 2.1, -14 - i * 1.1, 1.15, 0.35, 0.25, 0, DARK);
                if (hands) hand(s, 0, -0.4, 1, false);
            }
            case 1 -> {   // rivet pistol
                s.box(0, 2.4, -3, 1.6, 1.9, 5, 0.6, 0x3f6c70).gloss(0.6);
                s.cyl(0, 2.8, -11, 1.05, 4, STEEL).rot(90, 0, 0).gloss(1);
                s.cyl(0, 2.8, -14.6, 1.5, 0.8, BRASS).rot(90, 0, 0).gloss(1);
                s.cyl(0, 2.8, -15.4, 0.6, 0.3, 0x080808).rot(90, 0, 0);
                s.cyl(0, 4.9, -3.4, 1.2, 3.6, BRASS).rot(90, 0, 0).gloss(1);
                s.box(0, -1.6, 0.6, 1.2, 3, 1.4, 0.5, WOOD).rot(12, 0, 0);
                s.tor(0, -0.2, -2.6, 1.5, 0.3, STEEL).rot(0, 0, 90);
                s.box(0, 0.2, -6, 0.9, 1.6, 1.6, 0.3, DARK);
                s.cyl(1.9, 3, -1, 0.9, 0.5, 0xe8e0c8).rot(0, 0, 90);
                if (hands) hand(s, 0, -1.5, 1.2, false);
                if (f == 1) { s.ell(0, 2.8, -18.5, 2.4, 2.4, 3.2, 0xffe890).glow(); s.ell(0, 2.8, -20, 4.4, 0.8, 1, 0xffb040).glow(); s.ell(0, 2.8, -20, 0.8, 4.4, 1, 0xffb040).glow(); }
            }
            case 2 -> {   // twin-pipe scattergun; frames 3-5 are the reload
                double brk = f >= 3 ? 1 : 0;
                for (int i = -1; i <= 1; i += 2) {
                    s.cap(i * 1.35, 2.8, -4, i * 1.35, 2.8 - brk * 4, -19, 1.35, 1.35, 0x6e7478).gloss(1);
                    s.cap(i * 1.35, 2.8 - brk * 3.9, -18.6, i * 1.35, 2.8 - brk * 4, -19.3, 1.6, 1.6, BRASS).gloss(1);
                    s.ball(i * 1.35, 2.8 - brk * 4, -20.4, 1, 0x060606);
                    if (f == 1) { s.ell(i * 2, 3, -23, 3.4, 3.4, 3.8, 0xfff0a0).glow(); s.ell(i * 4, 3, -24, 5, 1, 1, 0xff9030).glow(); s.ell(i * 1.6, 5, -24, 1, 5, 1, 0xff9030).glow(); }
                    if (f == 4) { s.cyl(i * 1.35, 4.4, 1, 1.05, 1.6, 0x2f8a5a).rot(70, 0, 0); s.cyl(i * 1.35, 4.9, 2.5, 1.15, 0.4, BRASS).rot(70, 0, 0); }
                }
                s.box(0, 2.2, -2, 2.7, 1.9, 2.8, 0.7, DARK).gloss(0.8);
                s.box(0, 0.8 - brk * 2, -11, 2.1, 1.3, 3.8, 0.8, WOOD).rot(brk * -14, 0, 0);
                s.cap(0, 1, 0, 0, -2.6, 5, 1.7, 2, WOOD).k(0.6);
                s.tor(0, -0.4, -1.4, 1.5, 0.3, STEEL).rot(0, 0, 90);
                if (hands) {
                    hand(s, 0.2, -0.6, 2.2, false);
                    if (f == 4) hand(s, -1.5, 6, 2.6, true); else hand(s, -1.2, 0.2 - brk * 2.4, -10.5, true);
                }
            }
            case 3 -> {   // arc welder on a stick
                s.box(0, 1.6, -2, 2.4, 2.8, 5, 0.7, 0x38434c).gloss(0.6);
                s.box(0, 4.6, -2, 1.7, 0.4, 3.4, 0.1, f > 0 ? 0xc8f8ff : 0x3a90b8).glow();
                for (int i = 0; i < 4; i++) s.tor(0, 1.8, -8 - i * 1.6, 1.9 - i * 0.15, 0.6, BRASS).rot(90, 0, 0).gloss(1);
                s.cyl(0, 1.8, -10.5, 0.9, 4.6, DARK).rot(90, 0, 0);
                for (int i = -1; i <= 1; i += 2) {
                    s.cap(i * 1.1, 1.8, -14, i * 2.5, 1.8, -17, 0.6, 0.5, STEEL).gloss(1);
                    s.cap(i * 2.5, 1.8, -17, i * 1.5, 1.8, -20, 0.5, 0.3, STEEL).gloss(1);
                }
                s.cap(2, -0.4, 0, 3.6, -5, 5, 0.7, 0.7, 0x181818); s.cap(-2, -0.4, 0, -3, -5, 5, 0.7, 0.7, 0xa02818);
                if (hands) { hand(s, 0.4, -1.6, 2, false); hand(s, -1.6, 0, -6.4, true); }
                if (f > 0) {
                    s.ball(0, 1.8, -20, f == 1 ? 2.2 : 3, 0xd8fcff).glow();
                    for (int i = 0; i < 5; i++) { double a = i * 1.257 + f; s.cap(0, 1.8, -20, Math.cos(a) * 5, 1.8 + Math.sin(a) * 4, -21, 0.4, 0.15, 0x70d0ff).glow(); }
                }
            }
            case 4 -> {   // blasting charge in hand
                if (f != 3) {
                    s.cyl(0, 3, -1.4, 2.2, 3.6, 0xa03828).gloss(0.7);
                    s.tor(0, 4.6, -1.4, 2.2, 0.4, BRASS); s.tor(0, 1.2, -1.4, 2.2, 0.4, BRASS);
                    s.cap(0, 6.6, -1.4, 0.8, 8.4, -1.4, 0.35, 0.3, 0xc8b890);
                    s.ball(0.9, 8.8, -1.4, f == 0 ? 0.4 : 0.9, 0xffd060).glow();
                }
                hand(s, 0, 1, 0, false);
            }
            default -> {  // harpoon launcher
                s.cyl(0, 2.6, -5, 2.6, 8.5, 0x4a6a5a).rot(90, 0, 0).gloss(0.6);
                s.tor(0, 2.6, -13.4, 2.7, 0.7, BRASS).rot(90, 0, 0).gloss(1);
                s.tor(0, 2.6, -4, 2.7, 0.5, BRASS).rot(90, 0, 0).gloss(1);
                s.cyl(3, 4, -3, 1.4, 4, 0xa8281c).rot(90, 0, 0).gloss(0.8);
                s.box(0, 6, -5, 0.5, 0.9, 2.4, 0.2, DARK);
                s.box(0, -1.4, 1, 1.2, 2.8, 1.4, 0.5, WOOD).rot(12, 0, 0);
                if (f == 0 || f == 3) { s.cap(0, 2.6, -10, 0, 2.6, -18, 0.7, 0.7, STEEL).gloss(1); s.cap(0, 2.6, -17, 0, 2.6, -21, 1.9, 0.2, 0xd05028).gloss(0.8); }
                if (f == 1) { s.ell(0, 2.6, -17, 4, 4, 4, 0xffe080).glow(); s.ell(0, 2.6, -18, 6.5, 1.4, 1.4, 0xff8020).glow(); }
                if (hands) { hand(s, 0.2, -1.4, 1.8, false); hand(s, -1.8, 0, -8, true); }
            }
        }
    }
}
