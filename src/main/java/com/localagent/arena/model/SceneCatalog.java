package com.localagent.arena.model;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.localagent.arena.model.PieceCatalog;

/**
 * Las piezas con las que se arma un lugar (una ciudad, un pueblo, un puerto). Mismo patrón que los personajes: Gemma elige una pieza por
 * ranura y dos colores; Java compone. Lienzo de 160 x 120 con el horizonte en y = 92. {c} son las paredes y {d} los techos y detalles.
 */
public final class SceneCatalog {

    private static final String NONE = PieceCatalog.NONE;
    private static final String DOOR_DARK = "<path d=\"M72 94 L72 78 A8 8 0 0 1 88 78 L88 94 Z\" fill=\"#22202a\"/>";

    private static final Map<String, Map<String, String>> PIECES = new LinkedHashMap<>();

    static {
        Map<String, String> cielo = new LinkedHashMap<>();
        cielo.put("despejado", "<rect x=\"0\" y=\"0\" width=\"160\" height=\"120\" fill=\"#8fd3f4\"/><circle cx=\"128\" cy=\"24\" r=\"12\" fill=\"#ffd23f\"/>"
                + "<ellipse cx=\"40\" cy=\"26\" rx=\"16\" ry=\"5\" fill=\"#f4f1ea\"/><ellipse cx=\"50\" cy=\"22\" rx=\"10\" ry=\"5\" fill=\"#f4f1ea\"/>");
        cielo.put("atardecer", "<rect x=\"0\" y=\"0\" width=\"160\" height=\"120\" fill=\"#f28c52\"/><rect x=\"0\" y=\"0\" width=\"160\" height=\"36\" fill=\"#b5467a\"/>"
                + "<rect x=\"0\" y=\"36\" width=\"160\" height=\"24\" fill=\"#e8806a\"/><circle cx=\"80\" cy=\"92\" r=\"20\" fill=\"#ffd966\"/>");
        cielo.put("noche", "<rect x=\"0\" y=\"0\" width=\"160\" height=\"120\" fill=\"#1b1f4b\"/><circle cx=\"126\" cy=\"24\" r=\"10\" fill=\"#f4f1ea\"/>"
                + "<circle cx=\"131\" cy=\"21\" r=\"9\" fill=\"#1b1f4b\"/>"
                + "<circle cx=\"20\" cy=\"16\" r=\"1.2\" fill=\"#f4f1ea\"/><circle cx=\"50\" cy=\"30\" r=\"1.2\" fill=\"#f4f1ea\"/><circle cx=\"80\" cy=\"12\" r=\"1.2\" fill=\"#f4f1ea\"/>"
                + "<circle cx=\"100\" cy=\"34\" r=\"1.2\" fill=\"#f4f1ea\"/><circle cx=\"30\" cy=\"50\" r=\"1.2\" fill=\"#f4f1ea\"/><circle cx=\"70\" cy=\"46\" r=\"1.2\" fill=\"#f4f1ea\"/>"
                + "<circle cx=\"145\" cy=\"52\" r=\"1.2\" fill=\"#f4f1ea\"/>");
        cielo.put("nublado", "<rect x=\"0\" y=\"0\" width=\"160\" height=\"120\" fill=\"#aab4c0\"/><ellipse cx=\"40\" cy=\"24\" rx=\"22\" ry=\"8\" fill=\"#e3e7ec\"/>"
                + "<ellipse cx=\"60\" cy=\"20\" rx=\"14\" ry=\"7\" fill=\"#e3e7ec\"/><ellipse cx=\"120\" cy=\"32\" rx=\"24\" ry=\"8\" fill=\"#e3e7ec\"/>"
                + "<ellipse cx=\"104\" cy=\"28\" rx=\"12\" ry=\"6\" fill=\"#e3e7ec\"/>");
        PIECES.put("cielo", cielo);

        Map<String, String> montanas = new LinkedHashMap<>();
        montanas.put(NONE, "");
        montanas.put("andes", "<polygon points=\"0,95 28,40 56,95\" fill=\"#7c8aa3\"/><polygon points=\"40,95 80,28 124,95\" fill=\"#69789a\"/>"
                + "<polygon points=\"100,95 134,46 160,95\" fill=\"#7c8aa3\"/><polygon points=\"80,28 70,44 80,40 88,46\" fill=\"#f4f7fb\"/>"
                + "<polygon points=\"28,40 21,52 28,48 34,53\" fill=\"#f4f7fb\"/>");
        montanas.put("nevadas", "<polygon points=\"10,95 50,34 92,95\" fill=\"#c9d8ec\"/><polygon points=\"70,95 112,24 154,95\" fill=\"#b4c8e2\"/>"
                + "<polygon points=\"50,34 40,52 50,46 60,54\" fill=\"#ffffff\"/><polygon points=\"112,24 100,46 112,38 124,48\" fill=\"#ffffff\"/>");
        montanas.put("colinas", "<ellipse cx=\"30\" cy=\"100\" rx=\"50\" ry=\"26\" fill=\"#5f9a4a\"/><ellipse cx=\"110\" cy=\"102\" rx=\"60\" ry=\"30\" fill=\"#4f8a3c\"/>");
        montanas.put("volcan", "<polygon points=\"40,95 80,36 120,95\" fill=\"#6b5148\"/><polygon points=\"72,44 80,36 88,44 84,50 80,46 76,52\" fill=\"#ff6a00\"/>"
                + "<ellipse cx=\"82\" cy=\"26\" rx=\"10\" ry=\"6\" fill=\"#9a9a9a\"/><ellipse cx=\"90\" cy=\"18\" rx=\"8\" ry=\"5\" fill=\"#b5b5b5\"/>");
        PIECES.put("montanas", montanas);

        Map<String, String> suelo = new LinkedHashMap<>();
        suelo.put("tierra", "<rect x=\"0\" y=\"92\" width=\"160\" height=\"28\" fill=\"#8a6a3f\"/><rect x=\"0\" y=\"92\" width=\"160\" height=\"3\" fill=\"#6f5230\"/>");
        suelo.put("pasto", "<rect x=\"0\" y=\"92\" width=\"160\" height=\"28\" fill=\"#4f9a3c\"/><rect x=\"0\" y=\"92\" width=\"160\" height=\"3\" fill=\"#3f7e2f\"/>");
        suelo.put("nieve", "<rect x=\"0\" y=\"92\" width=\"160\" height=\"28\" fill=\"#f4f7fb\"/><rect x=\"0\" y=\"92\" width=\"160\" height=\"3\" fill=\"#d7e3ef\"/>");
        suelo.put("arena", "<rect x=\"0\" y=\"92\" width=\"160\" height=\"28\" fill=\"#e0c080\"/><rect x=\"0\" y=\"92\" width=\"160\" height=\"3\" fill=\"#c9a460\"/>");
        suelo.put("adoquin", "<rect x=\"0\" y=\"92\" width=\"160\" height=\"28\" fill=\"#8d8f96\"/>"
                + "<line x1=\"0\" y1=\"104\" x2=\"160\" y2=\"104\" stroke=\"#6f7178\" stroke-width=\"1\"/><line x1=\"0\" y1=\"113\" x2=\"160\" y2=\"113\" stroke=\"#6f7178\" stroke-width=\"1\"/>"
                + "<line x1=\"20\" y1=\"92\" x2=\"14\" y2=\"104\" stroke=\"#6f7178\" stroke-width=\"1\"/><line x1=\"60\" y1=\"92\" x2=\"54\" y2=\"104\" stroke=\"#6f7178\" stroke-width=\"1\"/>"
                + "<line x1=\"100\" y1=\"92\" x2=\"94\" y2=\"104\" stroke=\"#6f7178\" stroke-width=\"1\"/><line x1=\"140\" y1=\"92\" x2=\"134\" y2=\"104\" stroke=\"#6f7178\" stroke-width=\"1\"/>"
                + "<line x1=\"40\" y1=\"104\" x2=\"34\" y2=\"113\" stroke=\"#6f7178\" stroke-width=\"1\"/><line x1=\"80\" y1=\"104\" x2=\"74\" y2=\"113\" stroke=\"#6f7178\" stroke-width=\"1\"/>"
                + "<line x1=\"120\" y1=\"104\" x2=\"114\" y2=\"113\" stroke=\"#6f7178\" stroke-width=\"1\"/>");
        suelo.put("agua", "<rect x=\"0\" y=\"92\" width=\"160\" height=\"28\" fill=\"#3d7fc4\"/>"
                + "<path d=\"M10 100 Q20 96 30 100 Q40 104 50 100\" fill=\"none\" stroke=\"#9cc7ee\" stroke-width=\"2\"/>"
                + "<path d=\"M80 108 Q90 104 100 108 Q110 112 120 108\" fill=\"none\" stroke=\"#9cc7ee\" stroke-width=\"2\"/>"
                + "<path d=\"M30 114 Q40 110 50 114 Q60 118 70 114\" fill=\"none\" stroke=\"#9cc7ee\" stroke-width=\"2\"/>");
        PIECES.put("suelo", suelo);

        Map<String, String> edificios = new LinkedHashMap<>();
        edificios.put("iglesia_colonial", "<rect x=\"56\" y=\"50\" width=\"48\" height=\"44\" fill=\"{c}\"/><rect x=\"48\" y=\"40\" width=\"14\" height=\"54\" fill=\"{c}\"/>"
                + "<rect x=\"98\" y=\"40\" width=\"14\" height=\"54\" fill=\"{c}\"/><polygon points=\"46,40 55,26 64,40\" fill=\"{d}\"/>"
                + "<polygon points=\"96,40 105,26 114,40\" fill=\"{d}\"/><polygon points=\"56,50 80,36 104,50\" fill=\"{d}\"/>" + DOOR_DARK
                + "<circle cx=\"80\" cy=\"58\" r=\"5\" fill=\"#f2c230\"/><rect x=\"53\" y=\"52\" width=\"4\" height=\"8\" fill=\"#22202a\"/><rect x=\"103\" y=\"52\" width=\"4\" height=\"8\" fill=\"#22202a\"/>");
        edificios.put("casas_andinas", "<rect x=\"24\" y=\"64\" width=\"34\" height=\"30\" fill=\"{c}\"/><polygon points=\"20,64 41,48 62,64\" fill=\"{d}\"/>"
                + "<rect x=\"36\" y=\"78\" width=\"10\" height=\"16\" fill=\"#5a3d1a\"/>"
                + "<rect x=\"64\" y=\"70\" width=\"34\" height=\"24\" fill=\"{c}\"/><polygon points=\"60,70 81,56 102,70\" fill=\"{d}\"/>"
                + "<rect x=\"76\" y=\"80\" width=\"10\" height=\"14\" fill=\"#5a3d1a\"/>"
                + "<rect x=\"100\" y=\"62\" width=\"36\" height=\"32\" fill=\"{c}\"/><polygon points=\"96,62 118,46 140,62\" fill=\"{d}\"/>"
                + "<rect x=\"112\" y=\"76\" width=\"10\" height=\"18\" fill=\"#5a3d1a\"/><rect x=\"126\" y=\"70\" width=\"6\" height=\"6\" fill=\"#f2c230\"/>");
        edificios.put("plaza_arcos", "<rect x=\"18\" y=\"56\" width=\"124\" height=\"38\" fill=\"{c}\"/><rect x=\"14\" y=\"50\" width=\"132\" height=\"8\" fill=\"{d}\"/>"
                + "<path d=\"M24 94 L24 76 A8 8 0 0 1 40 76 L40 94 Z\" fill=\"#22202a\"/><path d=\"M48 94 L48 76 A8 8 0 0 1 64 76 L64 94 Z\" fill=\"#22202a\"/>"
                + "<path d=\"M72 94 L72 76 A8 8 0 0 1 88 76 L88 94 Z\" fill=\"#22202a\"/><path d=\"M96 94 L96 76 A8 8 0 0 1 112 76 L112 94 Z\" fill=\"#22202a\"/>"
                + "<path d=\"M120 94 L120 76 A8 8 0 0 1 136 76 L136 94 Z\" fill=\"#22202a\"/>");
        edificios.put("ciudad_moderna", "<rect x=\"22\" y=\"40\" width=\"22\" height=\"54\" fill=\"{c}\"/><rect x=\"48\" y=\"26\" width=\"26\" height=\"68\" fill=\"{d}\"/>"
                + "<rect x=\"78\" y=\"48\" width=\"20\" height=\"46\" fill=\"{c}\"/><rect x=\"102\" y=\"34\" width=\"24\" height=\"60\" fill=\"{d}\"/>"
                + "<rect x=\"128\" y=\"56\" width=\"16\" height=\"38\" fill=\"{c}\"/>"
                + "<rect x=\"28\" y=\"48\" width=\"4\" height=\"5\" fill=\"#ffd966\"/><rect x=\"36\" y=\"48\" width=\"4\" height=\"5\" fill=\"#ffd966\"/>"
                + "<rect x=\"28\" y=\"60\" width=\"4\" height=\"5\" fill=\"#ffd966\"/><rect x=\"36\" y=\"60\" width=\"4\" height=\"5\" fill=\"#ffd966\"/>"
                + "<rect x=\"54\" y=\"34\" width=\"4\" height=\"5\" fill=\"#ffd966\"/><rect x=\"64\" y=\"34\" width=\"4\" height=\"5\" fill=\"#ffd966\"/>"
                + "<rect x=\"54\" y=\"46\" width=\"4\" height=\"5\" fill=\"#ffd966\"/><rect x=\"64\" y=\"46\" width=\"4\" height=\"5\" fill=\"#ffd966\"/>"
                + "<rect x=\"54\" y=\"58\" width=\"4\" height=\"5\" fill=\"#ffd966\"/><rect x=\"64\" y=\"58\" width=\"4\" height=\"5\" fill=\"#ffd966\"/>"
                + "<rect x=\"108\" y=\"42\" width=\"4\" height=\"5\" fill=\"#ffd966\"/><rect x=\"116\" y=\"42\" width=\"4\" height=\"5\" fill=\"#ffd966\"/>"
                + "<rect x=\"108\" y=\"54\" width=\"4\" height=\"5\" fill=\"#ffd966\"/><rect x=\"116\" y=\"54\" width=\"4\" height=\"5\" fill=\"#ffd966\"/>");
        edificios.put("castillo", "<rect x=\"40\" y=\"54\" width=\"80\" height=\"40\" fill=\"{c}\"/><rect x=\"32\" y=\"40\" width=\"18\" height=\"54\" fill=\"{c}\"/>"
                + "<rect x=\"110\" y=\"40\" width=\"18\" height=\"54\" fill=\"{c}\"/>"
                + "<rect x=\"32\" y=\"34\" width=\"6\" height=\"6\" fill=\"{c}\"/><rect x=\"44\" y=\"34\" width=\"6\" height=\"6\" fill=\"{c}\"/>"
                + "<rect x=\"110\" y=\"34\" width=\"6\" height=\"6\" fill=\"{c}\"/><rect x=\"122\" y=\"34\" width=\"6\" height=\"6\" fill=\"{c}\"/>"
                + "<rect x=\"56\" y=\"48\" width=\"8\" height=\"6\" fill=\"{c}\"/><rect x=\"96\" y=\"48\" width=\"8\" height=\"6\" fill=\"{c}\"/>" + DOOR_DARK
                + "<line x1=\"80\" y1=\"54\" x2=\"80\" y2=\"38\" stroke=\"#22202a\" stroke-width=\"1.5\"/><polygon points=\"80,38 96,43 80,48\" fill=\"{d}\"/>");
        edificios.put("faro", "<polygon points=\"68,94 92,94 86,40 74,40\" fill=\"{c}\"/><polygon points=\"70,78 90,78 89,68 71,68\" fill=\"{d}\"/>"
                + "<polygon points=\"72,58 88,58 87,48 73,48\" fill=\"{d}\"/><rect x=\"72\" y=\"30\" width=\"16\" height=\"10\" fill=\"#ffd966\"/>"
                + "<polygon points=\"70,30 80,20 90,30\" fill=\"{d}\"/><polygon points=\"88,35 150,22 150,48\" fill=\"#ffd966\" opacity=\"0.45\"/>");
        edificios.put("choza", "<rect x=\"58\" y=\"66\" width=\"44\" height=\"28\" fill=\"{c}\"/><polygon points=\"50,66 80,40 110,66\" fill=\"{d}\"/>"
                + "<rect x=\"74\" y=\"76\" width=\"12\" height=\"18\" fill=\"#22202a\"/>"
                + "<rect x=\"112\" y=\"76\" width=\"26\" height=\"18\" fill=\"{c}\"/><polygon points=\"108,76 125,58 142,76\" fill=\"{d}\"/>");
        edificios.put("mercado", "<rect x=\"24\" y=\"70\" width=\"36\" height=\"24\" fill=\"{c}\"/><polygon points=\"20,70 60,70 56,58 24,58\" fill=\"{d}\"/>"
                + "<rect x=\"68\" y=\"70\" width=\"36\" height=\"24\" fill=\"{c}\"/><polygon points=\"64,70 104,70 100,58 68,58\" fill=\"{d}\"/>"
                + "<rect x=\"112\" y=\"70\" width=\"36\" height=\"24\" fill=\"{c}\"/><polygon points=\"108,70 148,70 144,58 112,58\" fill=\"{d}\"/>"
                + "<rect x=\"30\" y=\"82\" width=\"10\" height=\"8\" fill=\"#8a6a3f\"/><rect x=\"76\" y=\"82\" width=\"10\" height=\"8\" fill=\"#8a6a3f\"/><rect x=\"120\" y=\"82\" width=\"10\" height=\"8\" fill=\"#8a6a3f\"/>");
        PIECES.put("edificios", edificios);

        Map<String, String> cerca = new LinkedHashMap<>();
        cerca.put(NONE, "");
        cerca.put("arboles", "<rect x=\"14\" y=\"90\" width=\"5\" height=\"22\" fill=\"#6b4a1f\"/><circle cx=\"16\" cy=\"84\" r=\"14\" fill=\"#3f8a3a\"/>"
                + "<rect x=\"138\" y=\"92\" width=\"5\" height=\"20\" fill=\"#6b4a1f\"/><circle cx=\"141\" cy=\"86\" r=\"12\" fill=\"#4f9a3c\"/>");
        cerca.put("llamas", "<ellipse cx=\"34\" cy=\"98\" rx=\"12\" ry=\"8\" fill=\"#e9dcc3\"/><rect x=\"42\" y=\"80\" width=\"5\" height=\"20\" fill=\"#e9dcc3\"/>"
                + "<ellipse cx=\"47\" cy=\"78\" rx=\"6\" ry=\"4\" fill=\"#e9dcc3\"/><polygon points=\"44,75 45,69 48,75\" fill=\"#e9dcc3\"/>"
                + "<rect x=\"26\" y=\"104\" width=\"3\" height=\"10\" fill=\"#e9dcc3\"/><rect x=\"38\" y=\"104\" width=\"3\" height=\"10\" fill=\"#e9dcc3\"/>"
                + "<ellipse cx=\"32\" cy=\"96\" rx=\"5\" ry=\"3\" fill=\"#8a6a3f\"/>"
                + "<ellipse cx=\"124\" cy=\"100\" rx=\"12\" ry=\"8\" fill=\"#d9c4a0\"/><rect x=\"111\" y=\"82\" width=\"5\" height=\"20\" fill=\"#d9c4a0\"/>"
                + "<ellipse cx=\"113\" cy=\"80\" rx=\"6\" ry=\"4\" fill=\"#d9c4a0\"/><polygon points=\"112,77 115,71 116,77\" fill=\"#d9c4a0\"/>"
                + "<rect x=\"116\" y=\"106\" width=\"3\" height=\"10\" fill=\"#d9c4a0\"/><rect x=\"128\" y=\"106\" width=\"3\" height=\"10\" fill=\"#d9c4a0\"/>");
        cerca.put("fuente", "<ellipse cx=\"80\" cy=\"106\" rx=\"22\" ry=\"6\" fill=\"#c9ced6\"/><rect x=\"77\" y=\"92\" width=\"6\" height=\"14\" fill=\"#c9ced6\"/>"
                + "<ellipse cx=\"80\" cy=\"92\" rx=\"10\" ry=\"3\" fill=\"#c9ced6\"/>"
                + "<path d=\"M80 90 Q70 84 66 98\" fill=\"none\" stroke=\"#5bc0eb\" stroke-width=\"2\"/><path d=\"M80 90 Q90 84 94 98\" fill=\"none\" stroke=\"#5bc0eb\" stroke-width=\"2\"/>");
        cerca.put("fogata", "<line x1=\"68\" y1=\"112\" x2=\"92\" y2=\"106\" stroke=\"#6b4a1f\" stroke-width=\"4\"/><line x1=\"68\" y1=\"106\" x2=\"92\" y2=\"112\" stroke=\"#6b4a1f\" stroke-width=\"4\"/>"
                + "<polygon points=\"74,108 78,94 82,102 86,92 88,108\" fill=\"#ff7a1a\"/><polygon points=\"78,108 81,98 84,108\" fill=\"#ffc300\"/>");
        cerca.put("banderines", "<path d=\"M10 60 Q80 80 150 60\" fill=\"none\" stroke=\"#22202a\" stroke-width=\"1\"/>"
                + "<polygon points=\"30,66 36,66 33,74\" fill=\"#c0392b\"/><polygon points=\"56,70 62,70 59,78\" fill=\"#f2c230\"/><polygon points=\"82,72 88,72 85,80\" fill=\"#2e6fd0\"/>"
                + "<polygon points=\"108,70 114,70 111,78\" fill=\"#2f9e44\"/><polygon points=\"132,66 138,66 135,74\" fill=\"#c0392b\"/>");
        cerca.put("farolas", "<rect x=\"24\" y=\"76\" width=\"3\" height=\"36\" fill=\"#22202a\"/><circle cx=\"25.5\" cy=\"74\" r=\"5\" fill=\"#ffd966\"/>"
                + "<rect x=\"132\" y=\"76\" width=\"3\" height=\"36\" fill=\"#22202a\"/><circle cx=\"133.5\" cy=\"74\" r=\"5\" fill=\"#ffd966\"/>");
        PIECES.put("cerca", cerca);

        Map<String, String> clima = new LinkedHashMap<>();
        clima.put(NONE, "");
        clima.put("nubes", "<ellipse cx=\"30\" cy=\"20\" rx=\"18\" ry=\"6\" fill=\"#f4f1ea\"/><ellipse cx=\"44\" cy=\"15\" rx=\"12\" ry=\"6\" fill=\"#f4f1ea\"/>"
                + "<ellipse cx=\"110\" cy=\"26\" rx=\"20\" ry=\"6\" fill=\"#f4f1ea\"/><ellipse cx=\"124\" cy=\"21\" rx=\"12\" ry=\"6\" fill=\"#f4f1ea\"/>");
        clima.put("lluvia", "<line x1=\"12\" y1=\"10\" x2=\"8\" y2=\"22\" stroke=\"#9cc7ee\" stroke-width=\"1\"/><line x1=\"34\" y1=\"30\" x2=\"30\" y2=\"42\" stroke=\"#9cc7ee\" stroke-width=\"1\"/>"
                + "<line x1=\"56\" y1=\"6\" x2=\"52\" y2=\"18\" stroke=\"#9cc7ee\" stroke-width=\"1\"/><line x1=\"78\" y1=\"26\" x2=\"74\" y2=\"38\" stroke=\"#9cc7ee\" stroke-width=\"1\"/>"
                + "<line x1=\"100\" y1=\"12\" x2=\"96\" y2=\"24\" stroke=\"#9cc7ee\" stroke-width=\"1\"/><line x1=\"122\" y1=\"34\" x2=\"118\" y2=\"46\" stroke=\"#9cc7ee\" stroke-width=\"1\"/>"
                + "<line x1=\"144\" y1=\"8\" x2=\"140\" y2=\"20\" stroke=\"#9cc7ee\" stroke-width=\"1\"/><line x1=\"22\" y1=\"56\" x2=\"18\" y2=\"68\" stroke=\"#9cc7ee\" stroke-width=\"1\"/>"
                + "<line x1=\"66\" y1=\"50\" x2=\"62\" y2=\"62\" stroke=\"#9cc7ee\" stroke-width=\"1\"/><line x1=\"112\" y1=\"60\" x2=\"108\" y2=\"72\" stroke=\"#9cc7ee\" stroke-width=\"1\"/>"
                + "<line x1=\"134\" y1=\"52\" x2=\"130\" y2=\"64\" stroke=\"#9cc7ee\" stroke-width=\"1\"/><line x1=\"46\" y1=\"76\" x2=\"42\" y2=\"88\" stroke=\"#9cc7ee\" stroke-width=\"1\"/>");
        clima.put("aves", "<path d=\"M30 30 Q34 24 38 30 Q42 24 46 30\" fill=\"none\" stroke=\"#22202a\" stroke-width=\"1.5\"/>"
                + "<path d=\"M100 22 Q104 16 108 22 Q112 16 116 22\" fill=\"none\" stroke=\"#22202a\" stroke-width=\"1.5\"/>"
                + "<path d=\"M120 40 Q123 35 126 40 Q129 35 132 40\" fill=\"none\" stroke=\"#22202a\" stroke-width=\"1.5\"/>");
        clima.put("niebla", "<rect x=\"0\" y=\"70\" width=\"160\" height=\"14\" fill=\"#f4f1ea\" opacity=\"0.5\"/><rect x=\"0\" y=\"86\" width=\"160\" height=\"12\" fill=\"#f4f1ea\" opacity=\"0.4\"/>");
        PIECES.put("clima", clima);
    }

    /** El catálogo de lugares: lienzo de 160 x 120. */
    public static final PieceCatalog INSTANCE = new PieceCatalog("0 0 160 120",
            List.of("cielo", "montanas", "suelo", "edificios", "cerca", "clima"), List.of("cielo", "montanas", "suelo", "edificios", "cerca", "clima"),
            PIECES, PieceCatalog.standardPalette(), "blanco", "rojo",
            "Eres el diseñador de escenarios de un videojuego. NO dibujas: eliges piezas de un catálogo y el programa las dibuja.",
            "color de las paredes de los edificios|color de los techos y detalles",
            "Un pueblo de montaña al atardecer",
            "color: blanco\ndetalle: rojo\ncielo: atardecer\nmontanas: andes\nsuelo: pasto\nedificios: casas_andinas\ncerca: arboles\nclima: ninguno\n",
            "Escoge lo que mejor represente el lugar que pide el usuario. Si ninguna pieza de una ranura encaja, escribe ninguno (solo existe en montanas, cerca y clima; en cielo, suelo y edificios elige siempre una).");

    private SceneCatalog() {
    }
}
