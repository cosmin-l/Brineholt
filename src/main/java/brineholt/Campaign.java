package brineholt;

import java.io.*;
import java.nio.charset.StandardCharsets;

/** The running order: names, music, closing words and starting kit for each of the twenty-four shifts. */
final class Campaign {
    private static final String[][] SHIFTS = {
        {"THE NIGHT CATCH", "shift", "THE BOAT COUGHS TWICE AND PULLS AWAY.", "BEHIND YOU THE CANNERY WHISTLE BLOWS", "FOR A MORNING SHIFT THAT WON'T COME."},
        {"LOW TIDE ROW", "shift", "THE ENGINE DIES ONE HARBOUR OVER.", "THE WHOLE COAST HAS THE SAME LIGHT", "BURNING IN ITS WINDOWS."},
        {"BONDED STORES", "shift", "EVERY CRATE IS STAMPED BRINEHOLT.", "NONE OF THEM HOLD FISH.", ""},
        {"THE ROPEWALK", "works", "SOMEBODY HAS BEEN BRAIDING CABLE", "AS THICK AS A TRAM. IT RUNS DOWN", "INTO THE WATER AND IT IS TAUT."},
        {"CUSTOMS HOUSE", "shift", "THE LEDGER LISTS ONE PASSENGER.", "NO NAME. WEIGHT: 'CONSIDERABLE'.", "ARRIVING FROM BELOW."},
        {"STORM DRAIN", "deep", "THE DRAINS RUN UPHILL TONIGHT.", "YOU FOLLOW THE WATER.", ""},
        {"PUMP STATION NINE", "works", "THE PUMPS WERE NEVER KEEPING", "THE SEA OUT. THEY WERE FEEDING", "SOMETHING."},
        {"HIGH WATER MARK", "deep", "THE HARBOURMASTER GOES OUT", "WITH HIS OWN TIDE.", "HIS KEYS OPEN THE ICE HOUSE."},
        {"THE ICE HOUSE", "works", "THEY FROZE WHAT THEY CAUGHT.", "IT DID NOT STAY FROZEN.", ""},
        {"COLD CHAIN", "works", "ONE LAST SHIPMENT WENT OUT AT DUSK", "ABOARD THE FREIGHTER MARIGOLD.", "SHE IS STILL AT ANCHOR."},
        {"MARIGOLD: FORWARD HOLD", "shift", "THE HOLD IS EMPTY NOW.", "THE ENGINES ARE NOT.", ""},
        {"MARIGOLD: ENGINE DECK", "works", "THE BOILERS BURN WITHOUT COAL.", "SOMETHING IN THE WHEELHOUSE", "IS SINGING ALONG."},
        {"MARIGOLD: WHEELHOUSE", "shift", "THE SHIP RUNS AGROUND UNDER", "AN UNLIT LIGHTHOUSE.", "SOMEONE UP THERE WAVES."},
        {"KEEPER'S COTTAGE", "shift", "THE TABLE IS LAID FOR ONE GUEST.", "THE CARD SAYS M. VOSS.", ""},
        {"THE LONG STAIR", "deep", "TWO HUNDRED STEPS UP.", "THREE HUNDRED BACK DOWN.", "YOU COUNTED TWICE."},
        {"THE LAMP ROOM", "shift", "YOU LIGHT THE LAMP. FAR OUT,", "A DRILLING PLATFORM ANSWERS.", ""},
        {"PLATFORM DOLLY", "works", "THE CREW DRILLED UNTIL", "THE DRILL WAS PULLED BACK.", ""},
        {"THE DRILL FLOOR", "works", "WITH THE BIG LANTERN DARK", "YOU CAN HEAR THE SHAFT BREATHE.", ""},
        {"FLARE STACK", "works", "THE LAST DIVING BELL STILL HAS AIR.", "IT ONLY HAS TO LAST ONE WAY.", ""},
        {"THE DROWNED STEPS", "deep", "THERE IS A TOWN DOWN HERE.", "IT LOOKS A LOT LIKE BRINEHOLT.", ""},
        {"CHOIR OF PILLARS", "deep", "THE CABLE FROM THE ROPEWALK", "ENDS HERE, TIED IN A NEAT BOW.", ""},
        {"BELOW THE BELOW", "deep", "THE WALLS HAVE A PULSE.", "YOU STOP CALLING THEM WALLS.", ""},
        {"THE THROAT", "deep", "SHE KNOWS YOU ARE COMING.", "SHE HAS BEEN SO HUNGRY", "FOR A MECHANIC."},
        {"MOTHER FATHOM", "deep", "THE TIDE GOES OUT, AND KEEPS GOING.", "", ""},
    };
    static final int COUNT = SHIFTS.length;

    static String name(int l) { return SHIFTS[l][0]; }
    static String music(int l) { return SHIFTS[l][1]; }
    static String bossMusic(int l) { return l == COUNT - 1 ? "final" : "boss"; }
    static String[] ending(int l) { return new String[]{SHIFTS[l][2], SHIFTS[l][3], SHIFTS[l][4]}; }

    static String text(int l) {
        try (InputStream in = Campaign.class.getResourceAsStream("/maps/shift" + (l + 1) + ".map")) {
            if (in == null) throw new IllegalStateException("missing map for shift " + (l + 1));
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    /** A new world for a shift; {@code from} carries health, armour, guns and ammo over, null issues a kit. */
    static World world(int l, int skill, World.Player from) {
        World w = new World(new Level(text(l), Textures::get), skill);
        w.level = l;
        World.Player p = w.p;
        if (from != null) {
            p.hp = Math.max(75, from.hp);
            p.armor = from.armor;
            for (int g = 0; g < 6; g++) { p.guns[g] = from.guns[g]; p.ammo[g] = from.ammo[g]; }
            p.ammo[1] = Math.max(p.ammo[1], 48);
            p.gun = p.want = from.want;
        } else if (l > 0) {
            int[] kit = {0, 120, 24, l > 2 ? 150 : 0, l > 1 ? 4 : 0, l > 5 ? 8 : 0};
            for (int g = 1; g < 6; g++) if (kit[g] > 0) { p.guns[g] = true; p.ammo[g] = kit[g]; }
            p.gun = p.want = 2;
            p.armor = 50;
        }
        return w;
    }
}
