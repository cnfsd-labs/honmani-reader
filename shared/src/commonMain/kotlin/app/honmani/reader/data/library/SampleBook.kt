package app.honmani.reader.data.library

/**
 * Books that come with the app, in `assets/samples/`: public-domain Aozora Bunko texts with
 * Aozora's credits, as EPUBs with covers made for Honmani (built by `scripts/sample-books/`).
 * Easiest first, by their grade. [FIRST] is the one offered on the first-start screen; Settings
 * offers them all.
 *
 * Works of authors who died before 1950 only, so that they are public domain in Japan, the EU and
 * the US alike (Dazai's, for one, are still protected in the US).
 */
enum class SampleBook(val fileName: String, val title: String, val author: String) {
    // In order of their grade (version 7): 44, 51, 56, 64, 73, 80, 85, 92, 93.
    /** Two pages, too short for a grade: the easiest of all. */
    KYONEN("kyonen.epub", "去年の木", "新美南吉"),
    RYORI("ryori.epub", "注文の多い料理店", "宮沢賢治"),
    GON("gon.epub", "ごんぎつね", "新美南吉"),
    TEBUKURO("tebukuro.epub", "手袋を買いに", "新美南吉"),
    GINGA("ginga.epub", "銀河鉄道の夜", "宮沢賢治"),
    KUMO("kumo.epub", "蜘蛛の糸", "芥川龍之介"),
    RASHO("rasho.epub", "羅生門", "芥川龍之介"),
    NEKO("neko.epub", "吾輩は猫である（一）", "夏目漱石"),
    KOKORO("kokoro.epub", "こころ", "夏目漱石"),
    BOCCHAN("bocchan.epub", "坊っちゃん", "夏目漱石"),
    ;

    val asset: String get() = "samples/$fileName"

    companion object {
        /** A story of two pages in simple words: a first book a learner can finish at once. */
        val FIRST = KYONEN

        /** For who wants more than two pages to begin with. */
        val LONGER = TEBUKURO
    }
}
