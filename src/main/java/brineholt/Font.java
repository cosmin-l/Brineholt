package brineholt;

/** Tiny 5x7 column-encoded font plus drawing into raw pixel buffers. */
final class Font {
    private static final long[] G = new long[96];
    static {
        String s = "0000000000 00005F0000 0007000700 147F147F14 242A7F2A12 2313086462 3649552250 0005030000 "
                + "001C224100 0041221C00 14083E0814 08083E0808 0050300000 0808080808 0060600000 2010080402 "
                + "3E5149453E 00427F4000 4261514946 2141454B31 1814127F10 2745454539 3C4A494930 0171090503 "
                + "3649494936 064949291E 0036360000 0056360000 0814224100 1414141414 0041221408 0201510906 "
                + "324979413E 7E1111117E 7F49494936 3E41414122 7F4141221C 7F49494941 7F09090901 3E4149497A "
                + "7F0808087F 00417F4100 2040413F01 7F08142241 7F40404040 7F020C027F 7F0408107F 3E4141413E "
                + "7F09090906 3E4151215E 7F09192946 4649494931 01017F0101 3F4040403F 1F2040201F 3F4038403F "
                + "6314081463 0708700807 6151494543 007F414100 0204081020 0041417F00 0402010204 4040404040";
        String[] g = s.split(" ");
        for (int i = 0; i < g.length; i++) G[i] = Long.parseLong(g[i], 16);
    }

    static boolean dot(char c, int x, int y) {
        int i = Character.toUpperCase(c) - 32;
        if (i < 0 || i >= 64 || x > 4) return false;
        return (G[i] >> ((4 - x) * 8) >> y & 1) != 0;
    }

    static int width(String s, int k) { return s.length() * 6 * k - k; }

    /** Text with a dark outline and a vertical gradient from {@code top} to {@code bot}. */
    static void draw(int[] px, int w, int h, int x, int y, int k, String s, int top, int bot, boolean outline) {
        for (int pass = outline ? 0 : 1; pass < 2; pass++)
            for (int i = 0; i < s.length(); i++)
                for (int gy = 0; gy < 7; gy++)
                    for (int gx = 0; gx < 5; gx++) {
                        if (!dot(s.charAt(i), gx, gy)) continue;
                        int bx = x + (i * 6 + gx) * k, by = y + gy * k, o = pass == 0 ? 1 : 0;
                        int c = pass == 0 ? 0xFF080608 : Tex.mix(top, bot, gy / 6.0) & 0xFFFFFF | top & 0xFF000000;
                        for (int yy = by - o; yy < by + k + o; yy++)
                            for (int xx = bx - o; xx < bx + k + o; xx++)
                                if (xx >= 0 && yy >= 0 && xx < w && yy < h) px[yy * w + xx] = c;
                    }
    }

    static void centre(int[] px, int w, int h, int cx, int y, int k, String s, int top, int bot) {
        draw(px, w, h, cx - width(s, k) / 2, y, k, s, top, bot, true);
    }
}
