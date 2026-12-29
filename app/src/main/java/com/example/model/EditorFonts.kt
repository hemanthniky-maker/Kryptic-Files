package com.example.model

import android.content.Context
import android.graphics.Typeface
import androidx.annotation.FontRes
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.core.content.res.ResourcesCompat
import com.example.R
import java.util.concurrent.ConcurrentHashMap

enum class EditorFontCategory(val label: String) {
    ALL("All"),
    SANS("Sans"),
    SERIF("Serif"),
    DISPLAY("Display"),
    SCRIPT("Script"),
    MONO("Mono")
}

data class EditorFontOption(
    val key: String,
    val label: String,
    val category: EditorFontCategory,
    @FontRes val resId: Int
)

object EditorFonts {

    val ALL: List<EditorFontOption> = listOf(
        // Default & Popular Sans
        EditorFontOption("nunito_sans", "Nunito Sans", EditorFontCategory.SANS, R.font.nunito_sans),
        EditorFontOption("montserrat", "Montserrat", EditorFontCategory.SANS, R.font.montserrat),
        EditorFontOption("poppins", "Poppins", EditorFontCategory.SANS, R.font.poppins),
        EditorFontOption("inter", "Inter", EditorFontCategory.SANS, R.font.inter),
        EditorFontOption("roboto", "Roboto", EditorFontCategory.SANS, R.font.roboto),
        EditorFontOption("open_sans", "Open Sans", EditorFontCategory.SANS, R.font.open_sans),
        EditorFontOption("lato", "Lato", EditorFontCategory.SANS, R.font.lato),
        EditorFontOption("raleway", "Raleway", EditorFontCategory.SANS, R.font.raleway),
        EditorFontOption("dm_sans", "DM Sans", EditorFontCategory.SANS, R.font.dm_sans),
        EditorFontOption("plus_jakarta_sans", "Plus Jakarta Sans", EditorFontCategory.SANS, R.font.plus_jakarta_sans),
        EditorFontOption("space_grotesk", "Space Grotesk", EditorFontCategory.SANS, R.font.space_grotesk),
        EditorFontOption("work_sans", "Work Sans", EditorFontCategory.SANS, R.font.work_sans),
        EditorFontOption("rubik", "Rubik", EditorFontCategory.SANS, R.font.rubik),
        EditorFontOption("manrope", "Manrope", EditorFontCategory.SANS, R.font.manrope),
        EditorFontOption("mulish", "Mulish", EditorFontCategory.SANS, R.font.mulish),
        EditorFontOption("quicksand", "Quicksand", EditorFontCategory.SANS, R.font.quicksand),
        EditorFontOption("karla", "Karla", EditorFontCategory.SANS, R.font.karla),
        EditorFontOption("hind", "Hind", EditorFontCategory.SANS, R.font.hind),
        EditorFontOption("josefin_sans", "Josefin Sans", EditorFontCategory.SANS, R.font.josefin_sans),
        EditorFontOption("oxygen", "Oxygen", EditorFontCategory.SANS, R.font.oxygen),
        EditorFontOption("cabin", "Cabin", EditorFontCategory.SANS, R.font.cabin),
        EditorFontOption("exo_2", "Exo 2", EditorFontCategory.SANS, R.font.exo_2),
        EditorFontOption("titillium_web", "Titillium Web", EditorFontCategory.SANS, R.font.titillium_web),
        EditorFontOption("prompt", "Prompt", EditorFontCategory.SANS, R.font.prompt),
        EditorFontOption("heebo", "Heebo", EditorFontCategory.SANS, R.font.heebo),
        EditorFontOption("assistant", "Assistant", EditorFontCategory.SANS, R.font.assistant),
        EditorFontOption("overpass", "Overpass", EditorFontCategory.SANS, R.font.overpass),
        EditorFontOption("figtree", "Figtree", EditorFontCategory.SANS, R.font.figtree),
        EditorFontOption("sora", "Sora", EditorFontCategory.SANS, R.font.sora),
        EditorFontOption("outfit", "Outfit", EditorFontCategory.SANS, R.font.outfit),
        EditorFontOption("urbanist", "Urbanist", EditorFontCategory.SANS, R.font.urbanist),
        EditorFontOption("red_hat_display", "Red Hat Display", EditorFontCategory.SANS, R.font.red_hat_display),
        EditorFontOption("lexend", "Lexend", EditorFontCategory.SANS, R.font.lexend),
        EditorFontOption("epilogue", "Epilogue", EditorFontCategory.SANS, R.font.epilogue),
        EditorFontOption("syne", "Syne", EditorFontCategory.SANS, R.font.syne),
        EditorFontOption("albert_sans", "Albert Sans", EditorFontCategory.SANS, R.font.albert_sans),
        EditorFontOption("be_vietnam_pro", "Be Vietnam Pro", EditorFontCategory.SANS, R.font.be_vietnam_pro),
        EditorFontOption("chakra_petch", "Chakra Petch", EditorFontCategory.SANS, R.font.chakra_petch),
        EditorFontOption("dosis", "Dosis", EditorFontCategory.SANS, R.font.dosis),
        EditorFontOption("signika", "Signika", EditorFontCategory.SANS, R.font.signika),
        EditorFontOption("mukta", "Mukta", EditorFontCategory.SANS, R.font.mukta),
        EditorFontOption("kanit", "Kanit", EditorFontCategory.SANS, R.font.kanit),
        EditorFontOption("varela_round", "Varela Round", EditorFontCategory.SANS, R.font.varela_round),
        EditorFontOption("fredoka", "Fredoka", EditorFontCategory.SANS, R.font.fredoka),
        EditorFontOption("questrial", "Questrial", EditorFontCategory.SANS, R.font.questrial),
        EditorFontOption("abeezee", "ABeeZee", EditorFontCategory.SANS, R.font.abeezee),
        EditorFontOption("catamaran", "Catamaran", EditorFontCategory.SANS, R.font.catamaran),
        EditorFontOption("asap", "Asap", EditorFontCategory.SANS, R.font.asap),
        EditorFontOption("maven_pro", "Maven Pro", EditorFontCategory.SANS, R.font.maven_pro),
        EditorFontOption("archivo", "Archivo", EditorFontCategory.SANS, R.font.archivo),
        EditorFontOption("public_sans", "Public Sans", EditorFontCategory.SANS, R.font.public_sans),
        EditorFontOption("ibm_plex_sans", "IBM Plex Sans", EditorFontCategory.SANS, R.font.ibm_plex_sans),
        EditorFontOption("jost", "Jost", EditorFontCategory.SANS, R.font.jost),
        EditorFontOption("commissioner", "Commissioner", EditorFontCategory.SANS, R.font.commissioner),
        EditorFontOption("atkinson_hyperlegible", "Atkinson Hyperlegible", EditorFontCategory.SANS, R.font.atkinson_hyperlegible),
        EditorFontOption("readex_pro", "Readex Pro", EditorFontCategory.SANS, R.font.readex_pro),
        EditorFontOption("comfortaa", "Comfortaa", EditorFontCategory.SANS, R.font.comfortaa),
        EditorFontOption("barlow", "Barlow", EditorFontCategory.SANS, R.font.barlow),
        EditorFontOption("rajdhani", "Rajdhani", EditorFontCategory.SANS, R.font.rajdhani),
        EditorFontOption("electrolize", "Electrolize", EditorFontCategory.SANS, R.font.electrolize),

        // Display, Condensed & Impact
        EditorFontOption("bebas_neue", "Bebas Neue", EditorFontCategory.DISPLAY, R.font.bebas_neue),
        EditorFontOption("oswald", "Oswald", EditorFontCategory.DISPLAY, R.font.oswald),
        EditorFontOption("anton", "Anton", EditorFontCategory.DISPLAY, R.font.anton),
        EditorFontOption("archivo_black", "Archivo Black", EditorFontCategory.DISPLAY, R.font.archivo_black),
        EditorFontOption("barlow_condensed", "Barlow Condensed", EditorFontCategory.DISPLAY, R.font.barlow_condensed),
        EditorFontOption("righteous", "Righteous", EditorFontCategory.DISPLAY, R.font.righteous),
        EditorFontOption("abril_fatface", "Abril Fatface", EditorFontCategory.DISPLAY, R.font.abril_fatface),
        EditorFontOption("bangers", "Bangers", EditorFontCategory.DISPLAY, R.font.bangers),
        EditorFontOption("fjalla_one", "Fjalla One", EditorFontCategory.DISPLAY, R.font.fjalla_one),
        EditorFontOption("teko", "Teko", EditorFontCategory.DISPLAY, R.font.teko),
        EditorFontOption("staatliches", "Staatliches", EditorFontCategory.DISPLAY, R.font.staatliches),
        EditorFontOption("ultra", "Ultra", EditorFontCategory.DISPLAY, R.font.ultra),
        EditorFontOption("bungee", "Bungee", EditorFontCategory.DISPLAY, R.font.bungee),
        EditorFontOption("bungee_shade", "Bungee Shade", EditorFontCategory.DISPLAY, R.font.bungee_shade),
        EditorFontOption("black_ops_one", "Black Ops One", EditorFontCategory.DISPLAY, R.font.black_ops_one),
        EditorFontOption("russo_one", "Russo One", EditorFontCategory.DISPLAY, R.font.russo_one),
        EditorFontOption("fugaz_one", "Fugaz One", EditorFontCategory.DISPLAY, R.font.fugaz_one),
        EditorFontOption("luckiest_guy", "Luckiest Guy", EditorFontCategory.DISPLAY, R.font.luckiest_guy),
        EditorFontOption("passion_one", "Passion One", EditorFontCategory.DISPLAY, R.font.passion_one),
        EditorFontOption("titan_one", "Titan One", EditorFontCategory.DISPLAY, R.font.titan_one),
        EditorFontOption("alfa_slab_one", "Alfa Slab One", EditorFontCategory.DISPLAY, R.font.alfa_slab_one),
        EditorFontOption("shrikhand", "Shrikhand", EditorFontCategory.DISPLAY, R.font.shrikhand),
        EditorFontOption("monoton", "Monoton", EditorFontCategory.DISPLAY, R.font.monoton),
        EditorFontOption("press_start_2p", "Press Start 2P", EditorFontCategory.DISPLAY, R.font.press_start_2p),
        EditorFontOption("silkscreen", "Silkscreen", EditorFontCategory.DISPLAY, R.font.silkscreen),
        EditorFontOption("vt323", "VT323", EditorFontCategory.DISPLAY, R.font.vt323),
        EditorFontOption("special_elite", "Special Elite", EditorFontCategory.DISPLAY, R.font.special_elite),
        EditorFontOption("rye", "Rye", EditorFontCategory.DISPLAY, R.font.rye),
        EditorFontOption("eater", "Eater", EditorFontCategory.DISPLAY, R.font.eater),
        EditorFontOption("creepster", "Creepster", EditorFontCategory.DISPLAY, R.font.creepster),
        EditorFontOption("cinzel_decorative", "Cinzel Decorative", EditorFontCategory.DISPLAY, R.font.cinzel_decorative),
        EditorFontOption("uncial_antiqua", "Uncial Antiqua", EditorFontCategory.DISPLAY, R.font.uncial_antiqua),
        EditorFontOption("graduate", "Graduate", EditorFontCategory.DISPLAY, R.font.graduate),
        EditorFontOption("orbitron", "Orbitron", EditorFontCategory.DISPLAY, R.font.orbitron),
        EditorFontOption("audiowide", "Audiowide", EditorFontCategory.DISPLAY, R.font.audiowide),
        EditorFontOption("michroma", "Michroma", EditorFontCategory.DISPLAY, R.font.michroma),
        EditorFontOption("antonio", "Antonio", EditorFontCategory.DISPLAY, R.font.antonio),
        EditorFontOption("syncopate", "Syncopate", EditorFontCategory.DISPLAY, R.font.syncopate),
        EditorFontOption("rubik_mono_one", "Rubik Mono One", EditorFontCategory.DISPLAY, R.font.rubik_mono_one),
        EditorFontOption("secular_one", "Secular One", EditorFontCategory.DISPLAY, R.font.secular_one),
        EditorFontOption("francois_one", "Francois One", EditorFontCategory.DISPLAY, R.font.francois_one),
        EditorFontOption("squada_one", "Squada One", EditorFontCategory.DISPLAY, R.font.squada_one),
        EditorFontOption("yanone_kaffeesatz", "Yanone Kaffeesatz", EditorFontCategory.DISPLAY, R.font.yanone_kaffeesatz),
        EditorFontOption("saira_condensed", "Saira Condensed", EditorFontCategory.DISPLAY, R.font.saira_condensed),
        EditorFontOption("pathway_gothic_one", "Pathway Gothic One", EditorFontCategory.DISPLAY, R.font.pathway_gothic_one),

        // Serif, Editorial & Slab
        EditorFontOption("playfair_display", "Playfair Display", EditorFontCategory.SERIF, R.font.playfair_display),
        EditorFontOption("merriweather", "Merriweather", EditorFontCategory.SERIF, R.font.merriweather),
        EditorFontOption("lora", "Lora", EditorFontCategory.SERIF, R.font.lora),
        EditorFontOption("cinzel", "Cinzel", EditorFontCategory.SERIF, R.font.cinzel),
        EditorFontOption("pt_serif", "PT Serif", EditorFontCategory.SERIF, R.font.pt_serif),
        EditorFontOption("libre_baskerville", "Libre Baskerville", EditorFontCategory.SERIF, R.font.libre_baskerville),
        EditorFontOption("crimson_text", "Crimson Text", EditorFontCategory.SERIF, R.font.crimson_text),
        EditorFontOption("eb_garamond", "EB Garamond", EditorFontCategory.SERIF, R.font.eb_garamond),
        EditorFontOption("cormorant_garamond", "Cormorant Garamond", EditorFontCategory.SERIF, R.font.cormorant_garamond),
        EditorFontOption("bitter", "Bitter", EditorFontCategory.SERIF, R.font.bitter),
        EditorFontOption("arvo", "Arvo", EditorFontCategory.SERIF, R.font.arvo),
        EditorFontOption("roboto_slab", "Roboto Slab", EditorFontCategory.SERIF, R.font.roboto_slab),
        EditorFontOption("domine", "Domine", EditorFontCategory.SERIF, R.font.domine),
        EditorFontOption("spectral", "Spectral", EditorFontCategory.SERIF, R.font.spectral),
        EditorFontOption("cardo", "Cardo", EditorFontCategory.SERIF, R.font.cardo),
        EditorFontOption("frank_ruhl_libre", "Frank Ruhl Libre", EditorFontCategory.SERIF, R.font.frank_ruhl_libre),
        EditorFontOption("fraunces", "Fraunces", EditorFontCategory.SERIF, R.font.fraunces),
        EditorFontOption("bodoni_moda", "Bodoni Moda", EditorFontCategory.SERIF, R.font.bodoni_moda),
        EditorFontOption("dm_serif_display", "DM Serif Display", EditorFontCategory.SERIF, R.font.dm_serif_display),
        EditorFontOption("dm_serif_text", "DM Serif Text", EditorFontCategory.SERIF, R.font.dm_serif_text),
        EditorFontOption("noto_serif", "Noto Serif", EditorFontCategory.SERIF, R.font.noto_serif),
        EditorFontOption("alegreya", "Alegreya", EditorFontCategory.SERIF, R.font.alegreya),
        EditorFontOption("volkhov", "Volkhov", EditorFontCategory.SERIF, R.font.volkhov),
        EditorFontOption("prata", "Prata", EditorFontCategory.SERIF, R.font.prata),
        EditorFontOption("old_standard_tt", "Old Standard TT", EditorFontCategory.SERIF, R.font.old_standard_tt),
        EditorFontOption("slabo_27px", "Slabo 27px", EditorFontCategory.SERIF, R.font.slabo_27px),
        EditorFontOption("rokkitt", "Rokkitt", EditorFontCategory.SERIF, R.font.rokkitt),
        EditorFontOption("zilla_slab", "Zilla Slab", EditorFontCategory.SERIF, R.font.zilla_slab),
        EditorFontOption("crete_round", "Crete Round", EditorFontCategory.SERIF, R.font.crete_round),
        EditorFontOption("sanchez", "Sanchez", EditorFontCategory.SERIF, R.font.sanchez),
        EditorFontOption("neuton", "Neuton", EditorFontCategory.SERIF, R.font.neuton),
        EditorFontOption("cormorant", "Cormorant", EditorFontCategory.SERIF, R.font.cormorant),
        EditorFontOption("baskervville", "Baskervville", EditorFontCategory.SERIF, R.font.baskervville),
        EditorFontOption("gentium_book_plus", "Gentium Book Plus", EditorFontCategory.SERIF, R.font.gentium_book_plus),
        EditorFontOption("vollkorn", "Vollkorn", EditorFontCategory.SERIF, R.font.vollkorn),
        EditorFontOption("tinos", "Tinos", EditorFontCategory.SERIF, R.font.tinos),
        EditorFontOption("lustria", "Lustria", EditorFontCategory.SERIF, R.font.lustria),
        EditorFontOption("marcellus", "Marcellus", EditorFontCategory.SERIF, R.font.marcellus),
        EditorFontOption("philosopher", "Philosopher", EditorFontCategory.SERIF, R.font.philosopher),
        EditorFontOption("quattrocento", "Quattrocento", EditorFontCategory.SERIF, R.font.quattrocento),
        EditorFontOption("faustina", "Faustina", EditorFontCategory.SERIF, R.font.faustina),
        EditorFontOption("gelasio", "Gelasio", EditorFontCategory.SERIF, R.font.gelasio),
        EditorFontOption("newsreader", "Newsreader", EditorFontCategory.SERIF, R.font.newsreader),
        EditorFontOption("source_serif_4", "Source Serif 4", EditorFontCategory.SERIF, R.font.source_serif_4),

        // Script, Brush & Handwriting
        EditorFontOption("pacifico", "Pacifico", EditorFontCategory.SCRIPT, R.font.pacifico),
        EditorFontOption("dancing_script", "Dancing Script", EditorFontCategory.SCRIPT, R.font.dancing_script),
        EditorFontOption("caveat", "Caveat", EditorFontCategory.SCRIPT, R.font.caveat),
        EditorFontOption("permanent_marker", "Permanent Marker", EditorFontCategory.SCRIPT, R.font.permanent_marker),
        EditorFontOption("lobster", "Lobster", EditorFontCategory.SCRIPT, R.font.lobster),
        EditorFontOption("great_vibes", "Great Vibes", EditorFontCategory.SCRIPT, R.font.great_vibes),
        EditorFontOption("satisfy", "Satisfy", EditorFontCategory.SCRIPT, R.font.satisfy),
        EditorFontOption("sacramento", "Sacramento", EditorFontCategory.SCRIPT, R.font.sacramento),
        EditorFontOption("allura", "Allura", EditorFontCategory.SCRIPT, R.font.allura),
        EditorFontOption("alex_brush", "Alex Brush", EditorFontCategory.SCRIPT, R.font.alex_brush),
        EditorFontOption("yellowtail", "Yellowtail", EditorFontCategory.SCRIPT, R.font.yellowtail),
        EditorFontOption("kaushan_script", "Kaushan Script", EditorFontCategory.SCRIPT, R.font.kaushan_script),
        EditorFontOption("courgette", "Courgette", EditorFontCategory.SCRIPT, R.font.courgette),
        EditorFontOption("cookie", "Cookie", EditorFontCategory.SCRIPT, R.font.cookie),
        EditorFontOption("grand_hotel", "Grand Hotel", EditorFontCategory.SCRIPT, R.font.grand_hotel),
        EditorFontOption("parisienne", "Parisienne", EditorFontCategory.SCRIPT, R.font.parisienne),
        EditorFontOption("tangerine", "Tangerine", EditorFontCategory.SCRIPT, R.font.tangerine),
        EditorFontOption("pinyon_script", "Pinyon Script", EditorFontCategory.SCRIPT, R.font.pinyon_script),
        EditorFontOption("mr_dafoe", "Mr Dafoe", EditorFontCategory.SCRIPT, R.font.mr_dafoe),
        EditorFontOption("damion", "Damion", EditorFontCategory.SCRIPT, R.font.damion),
        EditorFontOption("marck_script", "Marck Script", EditorFontCategory.SCRIPT, R.font.marck_script),
        EditorFontOption("homemade_apple", "Homemade Apple", EditorFontCategory.SCRIPT, R.font.homemade_apple),
        EditorFontOption("rock_salt", "Rock Salt", EditorFontCategory.SCRIPT, R.font.rock_salt),
        EditorFontOption("shadows_into_light", "Shadows Into Light", EditorFontCategory.SCRIPT, R.font.shadows_into_light),
        EditorFontOption("indie_flower", "Indie Flower", EditorFontCategory.SCRIPT, R.font.indie_flower),
        EditorFontOption("patrick_hand", "Patrick Hand", EditorFontCategory.SCRIPT, R.font.patrick_hand),
        EditorFontOption("amatic_sc", "Amatic SC", EditorFontCategory.SCRIPT, R.font.amatic_sc),
        EditorFontOption("architects_daughter", "Architects Daughter", EditorFontCategory.SCRIPT, R.font.architects_daughter),
        EditorFontOption("kalam", "Kalam", EditorFontCategory.SCRIPT, R.font.kalam),
        EditorFontOption("gloria_hallelujah", "Gloria Hallelujah", EditorFontCategory.SCRIPT, R.font.gloria_hallelujah),
        EditorFontOption("covered_by_your_grace", "Covered By Your Grace", EditorFontCategory.SCRIPT, R.font.covered_by_your_grace),
        EditorFontOption("nothing_you_could_do", "Nothing You Could Do", EditorFontCategory.SCRIPT, R.font.nothing_you_could_do),
        EditorFontOption("reenie_beanie", "Reenie Beanie", EditorFontCategory.SCRIPT, R.font.reenie_beanie),
        EditorFontOption("handlee", "Handlee", EditorFontCategory.SCRIPT, R.font.handlee),
        EditorFontOption("neucha", "Neucha", EditorFontCategory.SCRIPT, R.font.neucha),
        EditorFontOption("short_stack", "Short Stack", EditorFontCategory.SCRIPT, R.font.short_stack),
        EditorFontOption("gochi_hand", "Gochi Hand", EditorFontCategory.SCRIPT, R.font.gochi_hand),
        EditorFontOption("bad_script", "Bad Script", EditorFontCategory.SCRIPT, R.font.bad_script),
        EditorFontOption("sriracha", "Sriracha", EditorFontCategory.SCRIPT, R.font.sriracha),
        EditorFontOption("shantell_sans", "Shantell Sans", EditorFontCategory.SCRIPT, R.font.shantell_sans),

        // Monospace & Code
        EditorFontOption("jetbrains_mono", "JetBrains Mono", EditorFontCategory.MONO, R.font.jetbrains_mono),
        EditorFontOption("fira_code", "Fira Code", EditorFontCategory.MONO, R.font.fira_code),
        EditorFontOption("source_code_pro", "Source Code Pro", EditorFontCategory.MONO, R.font.source_code_pro),
        EditorFontOption("roboto_mono", "Roboto Mono", EditorFontCategory.MONO, R.font.roboto_mono),
        EditorFontOption("space_mono", "Space Mono", EditorFontCategory.MONO, R.font.space_mono),
        EditorFontOption("inconsolata", "Inconsolata", EditorFontCategory.MONO, R.font.inconsolata),
        EditorFontOption("ubuntu_mono", "Ubuntu Mono", EditorFontCategory.MONO, R.font.ubuntu_mono),
        EditorFontOption("cousine", "Cousine", EditorFontCategory.MONO, R.font.cousine),
        EditorFontOption("share_tech_mono", "Share Tech Mono", EditorFontCategory.MONO, R.font.share_tech_mono),
        EditorFontOption("ibm_plex_mono", "IBM Plex Mono", EditorFontCategory.MONO, R.font.ibm_plex_mono),
        EditorFontOption("anonymous_pro", "Anonymous Pro", EditorFontCategory.MONO, R.font.anonymous_pro),
        EditorFontOption("pt_mono", "PT Mono", EditorFontCategory.MONO, R.font.pt_mono),
        EditorFontOption("nova_mono", "Nova Mono", EditorFontCategory.MONO, R.font.nova_mono),
        EditorFontOption("major_mono_display", "Major Mono Display", EditorFontCategory.MONO, R.font.major_mono_display),
        EditorFontOption("b612_mono", "B612 Mono", EditorFontCategory.MONO, R.font.b612_mono),
        EditorFontOption("martian_mono", "Martian Mono", EditorFontCategory.MONO, R.font.martian_mono),
        EditorFontOption("overpass_mono", "Overpass Mono", EditorFontCategory.MONO, R.font.overpass_mono)
    )

    private val byKey: Map<String, EditorFontOption> = ALL.associateBy { it.key }
    private val composeCache = ConcurrentHashMap<String, FontFamily>()
    private val typefaceCache = ConcurrentHashMap<String, Typeface>()

    fun find(key: String): EditorFontOption = byKey[key] ?: ALL.first()

    fun composeFontFamily(key: String): FontFamily =
        composeCache.getOrPut(key) {
            val opt = find(key)
            FontFamily(Font(opt.resId))
        }

    fun androidTypeface(context: Context, key: String): Typeface =
        typefaceCache.getOrPut(key) {
            val opt = find(key)
            runCatching { ResourcesCompat.getFont(context, opt.resId) }.getOrNull()
                ?: Typeface.DEFAULT_BOLD
        }
}
