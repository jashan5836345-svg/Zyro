package com.zyro.app

import java.util.Locale

/**
 * Fast Jarvis app directory for Zyro: maps common Hindi/Hinglish/English app names
 * to Android package names and quick action hints without bloating every prompt.
 */
object AppAtlas {

    data class Entry(
        val name: String,
        val pkg: String,
        val aliases: List<String>,
        val hint: String
    )

    private val entries: List<Entry> = listOf(
        Entry(
            name = "YouTube",
            pkg = "com.google.android.youtube",
            aliases = listOf("youtube", "yt", "यूट्यूब", "यूटूब", "यू ट्यूब"),
            hint = "Search bar or deep link search_query; bottom tabs: Home, Shorts, Subscriptions, You."
        ),
        Entry(
            name = "WhatsApp",
            pkg = "com.whatsapp",
            aliases = listOf("whatsapp", "wa", "व्हाट्सएप", "व्हाट्सऐप", "वॉट्सएप"),
            hint = "Top search box for contact/chat; inside chat use 'Message' box and green Send button."
        ),
        Entry(
            name = "Instagram",
            pkg = "com.instagram.android",
            aliases = listOf("instagram", "insta", "ig", "इंस्टाग्राम", "इंस्टा"),
            hint = "Bottom bar: Home, Reels, Create, Search, Profile; top-right paper plane for DMs."
        ),
        Entry(
            name = "Telegram",
            pkg = "org.telegram.messenger",
            aliases = listOf("telegram", "tg", "टेलीग्राम"),
            hint = "Top search icon finds chats/channels fast; bottom input box sends messages."
        ),
        Entry(
            name = "Spotify",
            pkg = "com.spotify.music",
            aliases = listOf("spotify", "स्पोटिफाई", "गाना"),
            hint = "Search tab finds songs/playlists quickly; tap track to start playback."
        ),
        Entry(
            name = "Google Maps",
            pkg = "com.google.android.apps.maps",
            aliases = listOf("maps", "google maps", "मैप", "मैप्स", "रास्ता", "navigation"),
            hint = "Search box 'Search here' -> select place -> Directions -> Start."
        ),
        Entry(
            name = "Chrome",
            pkg = "com.android.chrome",
            aliases = listOf("chrome", "browser", "क्रोम", "ब्राउज़र"),
            hint = "Top address bar opens URLs or web search queries directly."
        ),
        Entry(
            name = "Zomato",
            pkg = "com.application.zomato",
            aliases = listOf("zomato", "ज़ोमैटो", "जोमैटो"),
            hint = "Search food/dish/restaurant; stop before final payment/checkout unless confirmed."
        ),
        Entry(
            name = "Swiggy",
            pkg = "in.swiggy.android",
            aliases = listOf("swiggy", "स्विगी"),
            hint = "Top search bar finds food or Instamart items; confirm before checkout."
        ),
        Entry(
            name = "Blinkit",
            pkg = "com.grofers.customerapp",
            aliases = listOf("blinkit", "ब्लिंकिट"),
            hint = "Search grocery item and add to cart; confirm before payment."
        ),
        Entry(
            name = "Zepto",
            pkg = "com.zeptoconeuro.app",
            aliases = listOf("zepto", "ज़ेप्टो"),
            hint = "Search item and add to cart; confirm before checkout."
        ),
        Entry(
            name = "Amazon",
            pkg = "in.amazon.mShop.android.shopping",
            aliases = listOf("amazon", "अमेज़न", "अमेजन"),
            hint = "Top search bar finds products; never tap Buy now/Pay without confirmation."
        ),
        Entry(
            name = "Flipkart",
            pkg = "com.flipkart.android",
            aliases = listOf("flipkart", "फ्लिपकार्ट"),
            hint = "Top search bar finds products; stop before payment unless confirmed."
        ),
        Entry(
            name = "Uber",
            pkg = "com.ubercab",
            aliases = listOf("uber", "उबर", "cab"),
            hint = "Enter destination in 'Where to?'; confirm ride only when asked."
        ),
        Entry(
            name = "Ola",
            pkg = "com.olacabs.customer",
            aliases = listOf("ola", "ओला"),
            hint = "Enter drop location; confirm booking only when asked."
        ),
        Entry(
            name = "Rapido",
            pkg = "com.rapido.passenger",
            aliases = listOf("rapido", "रैपिडो", "bike taxi"),
            hint = "Enter drop location; confirm ride only when asked."
        ),
        Entry(
            name = "VN Video Editor",
            pkg = "com.frontrow.vlog",
            aliases = listOf("vn", "vn editor", "वीएन"),
            hint = "New Project -> select clips -> trim/cut/captions/9:16 -> Export."
        ),
        Entry(
            name = "CapCut",
            pkg = "com.lemon.lvoverseas",
            aliases = listOf("capcut", "कैपकट"),
            hint = "New project -> add clips -> edit/trim/captions -> Export."
        ),
        Entry(
            name = "InShot",
            pkg = "com.camerasideas.instashot",
            aliases = listOf("inshot", "इनशॉट"),
            hint = "Video -> New -> select clips -> canvas 9:16 -> trim/save."
        ),
        Entry(
            name = "YouCut",
            pkg = "com.ryzenrise.youcut",
            aliases = listOf("youcut", "यूकट"),
            hint = "New Project -> pick clips -> trim/split/text/ratio 9:16 -> Save."
        ),
        Entry(
            name = "KineMaster",
            pkg = "com.nexstreaming.app.kinemasterfree",
            aliases = listOf("kinemaster", "काइनमास्टर"),
            hint = "Create New -> aspect ratio 9:16 -> select media -> edit/export."
        ),
        Entry(
            name = "Video Editor",
            pkg = "com.frontrow.vlog",
            aliases = listOf("video maker", "वीडियो मेकर", "video editor", "वीडियो एडिटर"),
            hint = "Open installed editor -> New Project -> load clips -> trim/hook/captions/9:16 -> Export."
        ),
        Entry(
            name = "Settings",
            pkg = "com.android.settings",
            aliases = listOf("settings", "setting", "सेटिंग", "सेटिंग्स"),
            hint = "Use top search bar in Settings to jump straight to Wi-Fi, Bluetooth, Display, or Apps."
        )
    )

    fun findEntry(query: String): Entry? {
        val norm = Local.strip(query.lowercase(Locale.ROOT)).trim()
        if (norm.isEmpty()) return null
        return entries.firstOrNull { e ->
            e.aliases.any { alias ->
                val a = Local.strip(alias.lowercase(Locale.ROOT))
                norm == a || norm.contains(" $a ") || norm.startsWith("$a ") || norm.endsWith(" $a")
            }
        }
    }

    fun resolvePackage(query: String): String? = findEntry(query)?.pkg

    fun hintFor(query: String): String = findEntry(query)?.hint.orEmpty()
}