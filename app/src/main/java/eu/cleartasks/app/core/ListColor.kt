package eu.cleartasks.app.core

/**
 * The colors a list can have, the same in light and dark. Stored and exported by name, so a name must stay.
 * The dialog shows them in this order, by hue.
 */
enum class ListColor(private val rgb: Int) {
    RASPBERRY(0xC05476), PINK(0xD85675), RED(0xDA5234), SALMON(0xD6837A),
    TANGERINE(0xE3683E), ORANGE(0xDD7835), MANGO(0xE0963C), YELLOW(0xE7BA51),
    CITRON(0xD8BE5E), LIME(0xBCC256), PISTACHIO(0x85AD59), MINT(0x55B080),
    GREEN(0x489160), TEAL(0x429A8E), BLUE(0x4B99D2), COBALT(0x668BE1),
    INDIGO(0x6E72C3), LAVENDER(0x828BC2), LILAC(0xAE9CCE), AMETHYST(0xA479B1),
    PURPLE(0xA75ABA), BROWN(0x957367), TAUPE(0xA5998C), GRAY(0x7C7C7C);

    /** With full opacity, as Android wants it. */
    val argb: Int get() = rgb or (0xFF shl 24)
}
