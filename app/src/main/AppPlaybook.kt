package com.zyro.app

import java.util.Locale

/**
 * Layer 1: Universal 80+ App Knowledge Base for Zyro / Jarvis.
 * Covers 80+ apps across video editing, social media, commerce, travel,
 * entertainment, productivity, and system utilities with A-to-Z workflows.
 */
object AppPlaybook {

    private data class AppEntry(
        val name: String,
        val pkg: String,
        val aliases: List<String>,
        val category: String,
        val flow: String
    )

    private val CATALOG: List<AppEntry> = listOf(
        // Video & Photo Editors (10)
        AppEntry("CapCut", "com.lemon.lvoverseas", listOf("capcut", "कैपकट"), "Video Editor",
            "New Project -> Select clips/photos -> Add -> Trim/Split/Speed/Text/Effects -> Ratio 9:16 for Reels/Shorts -> Export -> Save to device"),
        AppEntry("VN Video Editor", "com.frontrow.vlog", listOf("vn", "vn editor", "वीएन"), "Video Editor",
            "Plus (+) -> New Project -> Pick clips -> Next -> Trim/Cut/Filter/Text/Music -> Export -> Choose resolution -> Save"),
        AppEntry("InShot", "com.camerasideas.instashot", listOf("inshot", "इनशॉट"), "Video Editor",
            "Video -> New -> Select clips -> Canvas 9:16 -> Trim/Cut/Music/Text -> Save/Export -> Resolution -> Save"),
        AppEntry("KineMaster", "com.nexstreaming.app.kinemasterfree", listOf("kinemaster", "काइनमास्टर"), "Video Editor",
            "Create New -> Aspect ratio (9:16 or 16:9) -> Select media -> Trim/Layer/Audio -> Export -> Save video"),
        AppEntry("Alight Motion", "com.alightcreative.motion", listOf("alight motion", "अलाइट मोशन"), "Video Editor",
            "Plus (+) -> Ratio/FPS -> Create Project -> Add media/keyframes/effects -> Export -> Video -> Export"),
        AppEntry("YouCut", "com.camcorder.allicinema", listOf("youcut", "यूकट"), "Video Editor",
            "Plus (+) -> Select clips -> Trim/Merge/Filter/Text -> Save -> Quality -> Save"),
        AppEntry("Vita", "com.snowcorp.vita", listOf("vita", "वीटा"), "Video Editor",
            "New Project -> Select clips -> Edit/Template/Text/Music -> Export -> Done"),
        AppEntry("Mojo", "video.mojo.app", listOf("mojo", "मोजो"), "Video Editor",
            "Pick template or blank -> Add media -> Edit text/style -> Share/Export"),
        AppEntry("Snapseed", "com.niksoftware.snapseed", listOf("snapseed", "स्नैपसीड"), "Photo Editor",
            "Open photo -> Tools -> Tune Image / Healing / Details -> Export -> Save"),
        AppEntry("Picsart", "com.picsart.studio", listOf("picsart", "पिक्सआर्ट"), "Photo & Video Editor",
            "Plus (+) -> Pick media -> Tools/Effects/Text/Cutout -> Next -> Save/Export"),

        // Social, Short Video & Messaging (14)
        AppEntry("Instagram", "com.instagram.android", listOf("instagram", "insta", "reels", "इंस्टाग्राम", "रील्स"), "Social & Reels",
            "Search/Explore for trends -> Create (+)/Reel -> Select/Edit clip -> Add trending audio/caption/hashtags -> Share (confirm before final post)"),
        AppEntry("YouTube", "com.google.android.youtube", listOf("youtube", "yt", "shorts", "यूट्यूब", "शॉर्ट्स"), "Video & Shorts",
            "Search query or channel -> Open video/short -> Play/Pause/Like/Save/Download -> Or Create (+) -> Upload video/Short"),
        AppEntry("YouTube Studio", "com.google.android.apps.youtube.creator", listOf("yt studio", "youtube studio", "यूट्यूब स्टूडियो"), "Creator Studio",
            "Content -> Select video -> Edit title/tags/visibility/thumbnail -> Save"),
        AppEntry("WhatsApp", "com.whatsapp", listOf("whatsapp", "wa", "व्हाट्सएप"), "Messaging",
            "Search contact/chat -> Open chat -> Type message or attach media -> Confirm recipient/content before Send"),
        AppEntry("WhatsApp Business", "com.whatsapp.w4b", listOf("whatsapp business", "wa business"), "Business Messaging",
            "Search chat -> Open conversation -> Type reply/catalog/media -> Confirm before Send"),
        AppEntry("Telegram", "org.telegram.messenger", listOf("telegram", "टेलीग्राम"), "Messaging & Channels",
            "Search channel/user/bot -> Open chat -> Type/attach -> Confirm before Send"),
        AppEntry("X (Twitter)", "com.twitter.android", listOf("twitter", "x app", "ट्विटर"), "Social & News",
            "Search trends/topics -> Read posts -> Compose (+) -> Confirm before Post"),
        AppEntry("Snapchat", "com.snapchat.android", listOf("snapchat", "स्नैपचैट"), "Camera & Social",
            "Capture/Select snap -> Add lens/text/caption -> Send To -> Confirm before Send"),
        AppEntry("Reddit", "com.reddit.frontpage", listOf("reddit", "रेडिट"), "Community & Discussions",
            "Search topic/subreddit -> Open thread -> Read top comments/posts"),
        AppEntry("Pinterest", "com.pinterest", listOf("pinterest", "पिंटरेस्ट"), "Visual Discovery",
            "Search idea/reference/moodboard -> Open pin -> Save/Download image"),
        AppEntry("LinkedIn", "com.linkedin.android", listOf("linkedin", "लिंक्डइन"), "Professional Network",
            "Search people/jobs/posts -> Open feed/profile/messages -> Confirm before Post/Send"),
        AppEntry("Threads", "com.instagram.barcelona", listOf("threads", "थ्रेड्स"), "Social Feed",
            "Search topic -> Browse/Post thread -> Confirm before Post"),
        AppEntry("Discord", "com.discord", listOf("discord", "डिस्कॉर्ड"), "Community Chat",
            "Select server/channel -> Read messages -> Type message -> Confirm before Send"),
        AppEntry("Moj", "in.mohalla.video", listOf("moj", "मोज"), "Short Video",
            "Browse feed or search -> Open creator/video -> Create/Upload"),

        // Food, Grocery & Quick Commerce (10)
        AppEntry("Zomato", "com.application.zomato", listOf("zomato", "ज़ोमैटो", "जोमैटो"), "Food Delivery",
            "Search restaurant/dish -> Select item/add-ons -> Add to Cart -> View Cart -> Verify total & address -> Confirm before Place Order/Pay"),
        AppEntry("Swiggy", "in.swiggy.android", listOf("swiggy", "स्विगी"), "Food Delivery",
            "Search food/restaurant -> Add item -> View Cart -> Check price/eta -> Confirm before Proceed to Pay/Order"),
        AppEntry("Blinkit", "com.grofers.customerapp", listOf("blinkit", "ब्लिंकिट"), "Quick Grocery",
            "Search grocery item -> Add (+) -> Open Cart -> Check item count & total -> Confirm before Pay"),
        AppEntry("Zepto", "com.zeptoconeuro.app", listOf("zepto", "ज़ेप्टो"), "Quick Grocery",
            "Search item -> Add to cart -> Go to Cart -> Verify total -> Confirm before Pay"),
        AppEntry("Swiggy Instamart", "in.swiggy.android", listOf("instamart", "इंस्टामार्ट"), "Quick Grocery",
            "Open Instamart -> Search item -> Add -> View Cart -> Confirm before Checkout/Pay"),
        AppEntry("BigBasket", "com.bigbasket.mobileapp", listOf("bigbasket", "बिगबास्केट"), "Grocery",
            "Search item -> Add to basket -> View Basket -> Confirm before Checkout"),
        AppEntry("JioMart", "com.jpl.jiomart", listOf("jiomart", "जियोमार्ट"), "Grocery & Shopping",
            "Search product -> Add to Cart -> Cart -> Confirm before Checkout/Pay"),
        AppEntry("EatSure", "com.cure.mobileapp", listOf("eatsure", "ईटश्योर"), "Food Delivery",
            "Search meal -> Add to bag -> View bag -> Confirm before Order"),
        AppEntry("Dominos", "com.Dominos", listOf("dominos", "domino's", "डोमिनोज़"), "Pizza Delivery",
            "Select pizza/meal -> Add to cart -> Cart -> Confirm before Checkout/Pay"),
        AppEntry("KFC India", "com.kfc.india", listOf("kfc", "केएफसी"), "Food Delivery",
            "Select item -> Add to cart -> Cart -> Confirm before Checkout/Pay"),

        // Shopping & E-Commerce (10)
        AppEntry("Amazon", "in.amazon.mShop.android.shopping", listOf("amazon", "अमेज़न", "अमेजन"), "Shopping",
            "Search product -> Filter/Sort/Check price & rating -> Open product -> Add to Cart/Buy Now -> Confirm before final Buy/Pay"),
        AppEntry("Flipkart", "com.flipkart.android", listOf("flipkart", "फ्लिपकार्ट"), "Shopping",
            "Search product -> Compare price/specs -> Open item -> Add to Cart -> Confirm before Buy/Pay"),
        AppEntry("Myntra", "com.myntra.android", listOf("myntra", "मिंत्रा"), "Fashion Shopping",
            "Search apparel -> Select size -> Add to Bag -> Bag -> Confirm before Place Order/Pay"),
        AppEntry("Meesho", "com.meesho.supply", listOf("meesho", "मीशो"), "Budget Shopping",
            "Search item -> Select size/variant -> Add to Cart -> Confirm before Order"),
        AppEntry("Ajio", "com.ril.ajio", listOf("ajio", "अजियो"), "Fashion Shopping",
            "Search style -> Select size -> Add to Bag -> Confirm before Checkout"),
        AppEntry("Nykaa", "com.fsn.nykaa", listOf("nykaa", "नायका"), "Beauty & Personal Care",
            "Search product -> Select shade/size -> Add to Bag -> Confirm before Checkout"),
        AppEntry("1mg", "com.aranoah.healthkart.plus", listOf("1mg", "tata 1mg", "वनएमजी"), "Pharmacy & Health",
            "Search medicine/lab test -> Add to cart -> Confirm before Order"),
        AppEntry("PharmEasy", "com.phonepe.business.de", listOf("pharmeasy", "फार्मेसी"), "Pharmacy",
            "Search medicine/health product -> Add to cart -> Confirm before Checkout"),
        AppEntry("Croma", "com.croma.app", listOf("croma", "क्रोमा"), "Electronics",
            "Search gadget/appliance -> Check price & specs -> Add to Cart -> Confirm before Buy"),
        AppEntry("Reliance Digital", "com.ril.reliancedigital", listOf("reliance digital", "रिलायंस डिजिटल"), "Electronics",
            "Search product -> Check details/price -> Add to Cart -> Confirm before Buy"),

        // Travel, Cabs & Navigation (10)
        AppEntry("Google Maps", "com.google.android.apps.maps", listOf("maps", "google maps", "मैप", "मैप्स", "navigation"), "Maps & Navigation",
            "Tap search -> Enter destination/place -> Select result -> Tap Directions -> Choose mode (Driving/Walk/Transit) -> Start"),
        AppEntry("Uber", "com.ubercab", listOf("uber", "उबर"), "Cab & Ride",
            "Enter pickup & drop location -> Compare ride options & fare -> Confirm before Request/Book Ride"),
        AppEntry("Ola", "com.olacabs.customer", listOf("ola", "ओला"), "Cab & Auto",
            "Enter drop location -> Pick cab/auto/bike & check fare -> Confirm before Book"),
        AppEntry("Rapido", "com.rapido.passenger", listOf("rapido", "रैपिडो"), "Bike & Auto Ride",
            "Set pickup & drop -> Check fare -> Confirm before Book Ride"),
        AppEntry("IRCTC Rail Connect", "cris.org.in.prs.ima", listOf("irctc", "train", "ट्रेन"), "Train Booking",
            "Plan My Journey -> Enter stations & date -> Search trains -> Check availability -> Confirm before Booking/Payment"),
        AppEntry("MakeMyTrip", "com.makemytrip", listOf("makemytrip", "mmt", "मेकमायट्रिप"), "Flights, Hotels & Trains",
            "Select tab (Flights/Hotels/Trains/Bus) -> Enter route/dates -> Search -> Compare fares -> Confirm before Book/Pay"),
        AppEntry("redBus", "in.redbus.android", listOf("redbus", "रेडबस"), "Bus Booking",
            "Enter From/To/Date -> Search buses -> Select bus & seat -> Confirm before Proceed/Pay"),
        AppEntry("Ixigo", "com.ixigo.train.activities", listOf("ixigo", "इक्सिगो"), "Travel & Train/Flight",
            "Search trains/flights/PNR -> Check status or options -> Confirm before Booking"),
        AppEntry("BookMyShow", "com.bt.paiss", listOf("bookmyshow", "bms", "बुकमायशो"), "Movies & Events",
            "Search movie/event -> Select showtime & seats -> Confirm before Pay"),
        AppEntry("IndiGo", "net.inn.indigo", listOf("indigo", "इंडिगो"), "Flights",
            "Enter origin/destination/date -> Search flights -> Confirm before Booking"),

        // Music, Video OTT & Media (10)
        AppEntry("Spotify", "com.spotify.music", listOf("spotify", "स्पोटिफाई"), "Music & Podcasts",
            "Tap Search -> Type song/artist/playlist -> Tap result -> Play"),
        AppEntry("YouTube Music", "com.google.android.apps.youtube.music", listOf("yt music", "youtube music", "यूट्यूब म्यूजिक"), "Music",
            "Search track/artist -> Open result -> Play"),
        AppEntry("JioSaavn", "com.jio.media.jiobeats", listOf("jiosaavn", "saavn", "जियोसावन"), "Music",
            "Search song/playlist -> Play track"),
        AppEntry("Netflix", "com.netflix.mediaclient", listOf("netflix", "नेटफ्लिक्स"), "Streaming OTT",
            "Search title or browse -> Select show/movie -> Play"),
        AppEntry("JioHotstar", "in.startv.hotstar", listOf("hotstar", "jiohotstar", "jio hotstar", "हॉटस्टार", "match", "क्रिकेट"), "Live Sports & OTT",
            "Search match/show/movie or tap Sports/Live -> Open stream -> Play"),
        AppEntry("Prime Video", "com.amazon.avod.thirdpartyclient", listOf("prime video", "amazon prime", "प्राइम वीडियो"), "Streaming OTT",
            "Search movie/series -> Select title -> Watch"),
        AppEntry("SonyLIV", "com.sonyliv", listOf("sonyliv", "सोनीलिव"), "Sports & OTT",
            "Search live match/show -> Open stream -> Play"),
        AppEntry("ZEE5", "com.graymatrix.did", listOf("zee5", "ज़ी5"), "Streaming OTT",
            "Search show/movie -> Select -> Play"),
        AppEntry("MX Player", "com.mxtech.videoplayer.ad", listOf("mx player", "एमएक्स प्लेयर"), "Video Player",
            "Browse local videos or search -> Play video"),
        AppEntry("Photos / Gallery", "com.google.android.apps.photos", listOf("gallery", "photos", "गैलरी", "फोटो"), "Media Library",
            "Open Photos/Gallery -> Browse recent photos/videos/clips -> Select media"),

        // Browsers, AI, Productivity & System Utilities (16+)
        AppEntry("Google Chrome", "com.android.chrome", listOf("chrome", "browser", "क्रोम", "ब्राउज़र"), "Web Browser",
            "Tap address/search bar -> Type query or URL -> Enter -> Read/scroll results or download media"),
        AppEntry("Google App", "com.google.android.googlequicksearchbox", listOf("google", "गूगल", "news", "खबर", "खबरें"), "Search & News/Discover",
            "Search query, live scores, or latest news -> Read top results/headlines"),
        AppEntry("Gmail", "com.google.android.gm", listOf("gmail", "email", "mail", "जीमेल", "ईमेल"), "Email",
            "Search inbox or Compose -> Fill To/Subject/Body -> Confirm recipient & text before Send"),
        AppEntry("Google Calendar", "com.google.android.calendar", listOf("calendar", "कैलेंडर"), "Schedule & Events",
            "View schedule or tap (+) -> Set event title/time/date -> Save"),
        AppEntry("Clock / Alarms", "com.google.android.deskclock", listOf("clock", "alarm", "timer", "अलार्म", "टाइमर"), "Alarm & Timer",
            "Switch to Alarm or Timer -> Set time -> Start/Enable"),
        AppEntry("Camera", "com.android.camera", listOf("camera", "कैमरा"), "Camera",
            "Select Photo/Video/Portrait -> Frame shot -> Capture/Record"),
        AppEntry("Files / Downloads", "com.google.android.apps.nbu.files", listOf("files", "downloads", "file manager", "फाइल्स", "डाउनलोड"), "File Manager",
            "Open Downloads/Videos/Images -> Locate exported/downloaded files -> Open/Share"),
        AppEntry("Google Play Store", "com.android.vending", listOf("play store", "playstore", "install", "प्ले स्टोर", "इंस्टॉल"), "App Store",
            "Tap search -> Type app name -> Enter -> Select app -> Tap Install -> Wait for download -> Open"),
        AppEntry("Google Keep", "com.google.android.keep", listOf("keep", "notes", "नोट्स"), "Notes & Lists",
            "Tap (+) -> Type note/list -> Save"),
        AppEntry("Google Docs", "com.google.android.apps.docs.editors.docs", listOf("docs", "google docs", "डॉक्स"), "Documents",
            "Open document or (+) -> Edit text -> Save"),
        AppEntry("Google Sheets", "com.google.android.apps.docs.editors.sheets", listOf("sheets", "google sheets", "शीट्स"), "Spreadsheets",
            "Open spreadsheet -> View/edit cells"),
        AppEntry("Google Drive", "com.google.android.apps.docs", listOf("drive", "google drive", "ड्राइव"), "Cloud Storage",
            "Search/browse files -> Open or upload"),
        AppEntry("Phone / Dialer", "com.google.android.dialer", listOf("phone", "call", "dialer", "कॉल", "फोन"), "Calls",
            "Search contact or enter number -> Confirm before placing Call"),
        AppEntry("Messages", "com.google.android.apps.messaging", listOf("messages", "sms", "मैसेज"), "SMS",
            "Open thread or start chat -> Type text -> Confirm before Send"),
        AppEntry("Settings", "com.android.settings", listOf("settings", "सेटिंग", "सेटिंग्स"), "System Settings",
            "Search setting -> Toggle/adjust preference carefully"),
        AppEntry("Gemini", "com.google.android.apps.bard", listOf("gemini", "जेमिनी"), "AI Assistant",
            "Type/ask prompt -> Read response")
    )

    fun totalAppsCount(): Int = CATALOG.size

    fun buildContextForCommand(command: String): String {
        val q = command.lowercase(Locale.ROOT)
        val matched = CATALOG.filter { entry ->
            entry.aliases.any { alias -> q.contains(alias.lowercase(Locale.ROOT)) }
        }.take(4)

        val sb = StringBuilder()
        sb.append("Playbook Catalog Size: ").append(CATALOG.size).append("+ apps.\n")

        if (matched.isNotEmpty()) {
            for (m in matched) {
                sb.append("- ").append(m.name).append(" (").append(m.category).append(", pkg=").append(m.pkg).append("): ")
                    .append(m.flow).append('\n')
            }
        }

        // Cross-app composite workflows (e.g. match clips -> edit video -> viral reel/shorts)
        val wantsClip = listOf("clip", "clips", "highlight", "highlights", "match", "मैच", "video", "वीडियो", "footage").any { q.contains(it) }
        val wantsEdit = listOf("edit", "editing", "trim", "cut", "caption", "captions", "reel", "reels", "shorts", "एडिट", "एडिटिंग", "रील", "रील्स").any { q.contains(it) }
        val wantsViral = listOf("viral", "algorithm", "trending", "hook", "वायरल", "ट्रेंडिंग").any { q.contains(it) }

        if (wantsClip && wantsEdit) {
            sb.append("- Composite Clip-to-Edit Workflow: (1) Find/gather clips from YouTube/Browser/Gallery or check available media. ")
                .append("(2) If a video editor (CapCut/VN/InShot/YouCut) is not installed, open Play Store, search and install one. ")
                .append("(3) Open the editor, set 9:16 vertical aspect ratio, trim punchy hooks, add captions/cuts, export video, and verify in Gallery/Files before posting.\n")
        }
        if (wantsViral) {
            sb.append("- Viral Short-Form Guidance: Keep first 1-3 seconds strong (hook), tight pacing with no dead air, vertical 9:16 framing, readable captions, and relevant trending context.\n")
        }

        return sb.toString().trim()
    }
}