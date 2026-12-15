package com.zyro.app

import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * AppPlaybook.kt
 * 200+ popular Android apps ke workflows, aliases, deep links,
 * UI landmarks, aur safety rules ka fast lookup table.
 */
object AppPlaybook {

    data class AppGuide(
        val name: String,
        val aliases: List<String>,
        val packageName: String,
        val category: String,
        val deepLinks: Map<String, String> = emptyMap(),
        val workflows: Map<String, List<String>>,
        val uiLandmarks: List<String>,
        val warnings: String = ""
    )

    private fun norm(s: String): String =
        Normalizer.normalize(s.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace("\u093C", "")
            .replace(Regex("[\\s\\-_.,:;!?()]+"), " ")
            .trim()

    private fun compact(s: String): String =
        norm(s).replace(" ", "")

    private fun guide(
        name: String,
        aliases: List<String>,
        pkg: String,
        tasks: Map<String, List<String>>,
        category: String = "General",
        landmarks: List<String> = emptyList(),
        deepLinks: Map<String, String> = emptyMap(),
        warnings: String = ""
    ): AppGuide = AppGuide(
        name = name,
        aliases = aliases,
        packageName = pkg,
        category = category,
        deepLinks = deepLinks,
        workflows = tasks,
        uiLandmarks = landmarks,
        warnings = warnings
    )

    private fun chatGuide(name: String, aliases: List<String>, pkg: String, extra: List<String> = emptyList()) =
        guide(
            name = name,
            aliases = aliases,
            pkg = pkg,
            category = "Messaging",
            tasks = mapOf(
                "send_message" to listOf("Open $name", "Tap Search or compose", "Select contact/chat", "Type message", "Tap Send"),
                "voice_call" to listOf("Open chat", "Tap Call/Voice call icon")
            ),
            landmarks = listOf("Search", "Chats", "Message", "Send") + extra,
            warnings = "Confirm recipient and message text before sending if ambiguous."
        )

    private fun upiGuide(name: String, aliases: List<String>, pkg: String, extra: List<String> = emptyList()) =
        guide(
            name = name,
            aliases = aliases,
            pkg = pkg,
            category = "Payments",
            tasks = mapOf(
                "scan_qr" to listOf("Open $name", "Tap Scan QR", "Enter amount if prompted", "Stop at UPI PIN"),
                "pay_contact" to listOf("Open $name", "Choose contact/number/UPI", "Enter amount", "Stop before UPI PIN"),
                "check_balance" to listOf("Open $name", "Tap Check Balance", "Stop at UPI PIN screen")
            ),
            landmarks = listOf("Scan", "Pay", "Balance", "History") + extra,
            warnings = "CRITICAL: Never enter or read UPI PIN/MPIN. Ask user to handle PIN manually."
        )

    private fun bankGuide(name: String, aliases: List<String>, pkg: String, extra: List<String> = emptyList()) =
        guide(
            name = name,
            aliases = aliases,
            pkg = pkg,
            category = "Banking",
            tasks = mapOf(
                "open_banking" to listOf("Open $name", "Wait for user biometric/MPIN login", "Navigate to Accounts or Passbook")
            ),
            landmarks = listOf("Accounts", "Transfer", "Cards", "Statement") + extra,
            warnings = "CRITICAL: Never enter MPIN, password, OTP, or authorize transfers automatically."
        )

    private fun investGuide(name: String, aliases: List<String>, pkg: String, extra: List<String> = emptyList()) =
        guide(
            name = name,
            aliases = aliases,
            pkg = pkg,
            category = "Investing",
            tasks = mapOf(
                "check_portfolio" to listOf("Open $name", "Open Portfolio/Holdings", "Read current status"),
                "search_asset" to listOf("Open $name", "Tap Search", "Type stock/fund/index name", "Open detail screen")
            ),
            landmarks = listOf("Search", "Watchlist", "Portfolio", "Holdings", "Orders") + extra,
            warnings = "Never place or modify a Buy/Sell order without explicit user confirmation."
        )

    private fun foodGuide(name: String, aliases: List<String>, pkg: String, extra: List<String> = emptyList()) =
        guide(
            name = name,
            aliases = aliases,
            pkg = pkg,
            category = "Food",
            tasks = mapOf(
                "order_food" to listOf("Open $name", "Tap Search", "Type item or restaurant", "Tap Add", "Open Cart"),
                "track_order" to listOf("Open $name", "Open active order or Orders tab", "Check status/ETA")
            ),
            landmarks = listOf("Search", "Add", "Cart", "Checkout") + extra,
            warnings = "Confirm items, address, and payment before placing final order."
        )

    private fun shopGuide(name: String, aliases: List<String>, pkg: String, extra: List<String> = emptyList()) =
        guide(
            name = name,
            aliases = aliases,
            pkg = pkg,
            category = "Shopping",
            tasks = mapOf(
                "search_product" to listOf("Open $name", "Tap Search", "Type product name", "Open matching result"),
                "add_to_cart" to listOf("Open product page", "Select variant/size if needed", "Tap Add to Cart / Bag"),
                "track_order" to listOf("Open Orders section", "Check latest shipment status")
            ),
            landmarks = listOf("Search", "Add to Cart", "Bag", "Orders") + extra,
            warnings = "Confirm before buying or paying."
        )

    private fun ottGuide(name: String, aliases: List<String>, pkg: String, extra: List<String> = emptyList()) =
        guide(
            name = name,
            aliases = aliases,
            pkg = pkg,
            category = "OTT",
            tasks = mapOf(
                "play_title" to listOf("Open $name", "Tap Search", "Type show/movie/match", "Select result and Play")
            ),
            landmarks = listOf("Home", "Search", "Play", "Watch") + extra
        )

    private fun musicGuide(name: String, aliases: List<String>, pkg: String, dl: Map<String, String> = emptyMap(), extra: List<String> = emptyList()) =
        guide(
            name = name,
            aliases = aliases,
            pkg = pkg,
            category = "Music",
            deepLinks = dl,
            tasks = mapOf(
                "play_song" to listOf("Open $name", "Tap Search", "Type song/artist/playlist", "Tap top result to play")
            ),
            landmarks = listOf("Search", "Library", "Play", "Pause") + extra
        )

    val apps: List<AppGuide> = listOf(
        // --- Messaging & Calling (15) ---
        guide(
            name = "WhatsApp",
            aliases = listOf("wa", "whatsapp", "watsapp", "व्हाट्सएप", "व्हाट्सऐप", "वाट्सएप", "वॉट्सएप", "वाटसअप"),
            pkg = "com.whatsapp",
            category = "Messaging",
            deepLinks = mapOf(
                "chat_number" to "https://wa.me/{phone}",
                "send_text" to "https://wa.me/{phone}?text={encoded_text}"
            ),
            tasks = mapOf(
                "send_message" to listOf("Open WhatsApp or wa.me link", "Tap Search", "Type contact name -> tap chat", "Type in 'Type a message'", "Tap Send"),
                "voice_call" to listOf("Open chat -> tap Voice call icon"),
                "video_call" to listOf("Open chat -> tap Video call icon"),
                "status_post" to listOf("Open Updates -> tap My status/Camera -> pick media -> Send")
            ),
            landmarks = listOf("Chats", "Updates", "Communities", "Calls", "Search", "Type a message", "Send"),
            warnings = "Confirm if multiple contacts match or before sending sensitive messages."
        ),
        chatGuide("WhatsApp Business", listOf("wa business", "whatsapp business", "w4b", "व्हाट्सएप बिजनेस"), "com.whatsapp.w4b", listOf("Tools")),
        guide(
            name = "Telegram",
            aliases = listOf("tg", "telegram", "टेलीग्राम"),
            pkg = "org.telegram.messenger",
            category = "Messaging",
            deepLinks = mapOf("user" to "https://t.me/{username}"),
            tasks = mapOf(
                "send_message" to listOf("Open Telegram", "Tap Search", "Type username/contact -> tap chat", "Type in Message -> tap Send")
            ),
            landmarks = listOf("Search", "Message", "Send", "Saved Messages")
        ),
        chatGuide("Telegram X", listOf("telegram x", "tg x"), "org.thunderdog.challegram"),
        chatGuide("Signal", listOf("signal", "सिग्नल"), "org.thoughtcrime.securesms"),
        chatGuide("Discord", listOf("discord", "डिस्कॉर्ड"), "com.discord", listOf("Servers", "Messages", "Notifications")),
        chatGuide("Snapchat", listOf("snap", "snapchat", "स्नैपचैट"), "com.snapchat.android", listOf("Map", "Chat", "Camera", "Stories", "Spotlight")),
        chatGuide("Google Messages", listOf("sms", "messages", "text message", "मैसेज", "मैसेजेस", "एसएमएस"), "com.google.android.apps.messaging", listOf("Start chat", "Text message", "Send SMS")),
        guide(
            name = "Phone Dialer",
            aliases = listOf("phone", "dialer", "call", "फोन", "डायलर", "कॉल"),
            pkg = "com.google.android.dialer",
            category = "Calling",
            deepLinks = mapOf("dial" to "tel:{number}"),
            tasks = mapOf(
                "call_number" to listOf("Open Dialer or tel:{number}", "Enter/select number", "Tap Call")
            ),
            landmarks = listOf("Favorites", "Recents", "Contacts", "Keypad", "End call")
        ),
        guide(
            name = "Truecaller",
            aliases = listOf("truecaller", "caller id", "ट्रूकॉलर"),
            pkg = "com.truecaller",
            category = "Calling",
            tasks = mapOf(
                "search_number" to listOf("Open Truecaller", "Tap search bar", "Enter number or name", "View caller info")
            ),
            landmarks = listOf("Calls", "Messages", "Contacts", "Blocking")
        ),
        chatGuide("Google Meet", listOf("meet", "google meet", "मीट", "गूगलमीट"), "com.google.android.apps.tachyon", listOf("New meeting", "Join", "Camera", "Mic")),
        chatGuide("Zoom", listOf("zoom", "ज़ूम", "जूम"), "us.zoom.videomeetings", listOf("Join", "New Meeting", "Meetings")),
        chatGuide("Messenger", listOf("messenger", "fb messenger", "मैसेंजर"), "com.facebook.orca"),
        chatGuide("Slack", listOf("slack", "स्लैक"), "com.Slack", listOf("Home", "DMs", "Mentions", "Search")),
        chatGuide("Microsoft Teams", listOf("teams", "ms teams", "टीम्स"), "com.microsoft.teams"),

        // --- Payments, UPI & Wallets (14) ---
        upiGuide("Google Pay", listOf("gpay", "google pay", "tez", "गूगलपे", "जीपे"), "com.google.android.apps.nbu.paisa.user", listOf("Scan any QR code", "Pay contacts", "Check bank balance")),
        upiGuide("PhonePe", listOf("phonepe", "phone pay", "फोनपे", "फोनपै"), "com.phonepe.app", listOf("To Mobile Number", "To Bank/UPI ID", "Check Balance")),
        upiGuide("Paytm", listOf("paytm", "पेटीएम"), "net.one97.paytm", listOf("Scan & Pay", "To Mobile", "To Bank A/c", "Balance & History")),
        upiGuide("CRED", listOf("cred", "क्रेड"), "com.dreamplug.androidapp", listOf("Cards", "Pay now", "Scan & Pay", "Bills")),
        upiGuide("BHIM", listOf("bhim", "bhim upi", "भीम"), "in.org.npci.upiapp", listOf("Send", "Scan", "Transactions")),
        upiGuide("Amazon Pay", listOf("amazon pay", "अमेज़न पे"), "in.amazon.mShop.android.shopping", listOf("Amazon Pay", "Scan any QR", "Mobile Recharge")),
        upiGuide("Navi", listOf("navi", "नावी"), "com.naviapp", listOf("UPI", "Home Loans", "Mutual Funds")),
        upiGuide("MobiKwik", listOf("mobikwik", "मोबिक्विक"), "com.mobikwik_new", listOf("Wallet", "UPI", "Pay")),
        upiGuide("Freecharge", listOf("freecharge", "फ्रीचार्ज"), "com.freecharge.android"),
        upiGuide("Super.money", listOf("super money", "supermoney", "सुपर मनी"), "money.super.app"),
        upiGuide("FamPay", listOf("fampay", "fam", "फैमपे"), "com.fampay.in"),
        upiGuide("Jupiter", listOf("jupiter", "जुपिटर"), "money.jupiter.android"),
        upiGuide("Fi Money", listOf("fi", "fi money", "फाई मनी"), "com.epifi.paisa"),
        upiGuide("Slice", listOf("slice", "स्लाइस"), "indwin.c3.shareapp"),

        // --- Banking (14) ---
        bankGuide("YONO SBI", listOf("yono", "sbi", "yono sbi", "योनो", "एसबीआई"), "com.sbi.lotusintouch"),
        bankGuide("HDFC Bank", listOf("hdfc", "hdfc bank", "एचडीएफसी"), "com.snapwork.hdfc"),
        bankGuide("iMobile Pay (ICICI)", listOf("icici", "imobile", "आईसीआईसीआई", "आईमोबाइल"), "com.csam.icici.bank.imobile"),
        bankGuide("Axis Mobile", listOf("axis", "axis bank", "एक्सिस"), "com.axis.mobile"),
        bankGuide("Kotak 811", listOf("kotak", "kotak 811", "कोटक"), "com.msf.kbank.mobile"),
        bankGuide("Punjab National Bank (PNB ONE)", listOf("pnb", "pnb one", "पीएनबी"), "com.uli.pnb"),
        bankGuide("Bank of Baroda (bob world)", listOf("bob", "bank of baroda", "bob world"), "com.bankofbaroda.mconnect"),
        bankGuide("Canara ai1", listOf("canara", "canara bank", "केनरा"), "com.canarabank.mobility"),
        bankGuide("Union Bank (Vyom)", listOf("union bank", "vyom", "यूनियन बैंक"), "com.unionbank.ecommerce.mobile.android"),
        bankGuide("IndusMobile", listOf("indusind", "indusmobile", "इंडसइंड"), "com.indus.indusmobile"),
        bankGuide("IDFC FIRST Bank", listOf("idfc", "idfc first", "आईडीएफसी"), "com.idfcfirstbank.mobile"),
        bankGuide("Yes Bank (iris)", listOf("yes bank", "iris by yes bank", "यस बैंक"), "com.yesbank.mobile.android"),
        bankGuide("Indian Bank (IndOASIS)", listOf("indian bank", "indoasis"), "com.IndianBank.IndOASIS"),
        bankGuide("AU 0101", listOf("au bank", "au 0101", "एयू बैंक"), "com.au.bank"),

        // --- Investing & Trading (12) ---
        investGuide("Groww", listOf("groww", "ग्रो"), "com.nextbillion.groww", listOf("Stocks", "Mutual Funds", "Holdings")),
        investGuide("Zerodha Kite", listOf("kite", "zerodha", "काइट", "ज़ेरोधा"), "com.zerodha.kite3", listOf("Watchlist", "Orders", "Portfolio", "Bids")),
        investGuide("Angel One", listOf("angel one", "angel broking", "एंजल वन"), "com.msf.angelmobile", listOf("Home", "Watchlist", "Portfolio", "Orders")),
        investGuide("Upstox", listOf("upstox", "अपस्टॉक्स"), "in.upstox.app"),
        investGuide("Dhan", listOf("dhan", "धन"), "com.dhan.mobile"),
        investGuide("5paisa", listOf("5paisa", "five paisa"), "com.fivepaisa.android"),
        investGuide("IIFL Markets", listOf("iifl", "iifl markets"), "com.indiainfoline"),
        investGuide("Motilal Oswal (MO Investor)", listOf("motilal oswal", "mo investor"), "com.mosl.mobile"),
        investGuide("ICICI Direct Markets", listOf("icici direct", "markets app"), "com.icicidirect.markets"),
        investGuide("HDFC Securities (Sky)", listOf("hdfc securities", "hdfc sky"), "com.hdfcsec"),
        investGuide("Coin by Zerodha", listOf("coin", "zerodha coin"), "in.gov.amfi.coin"),
        investGuide("Moneycontrol", listOf("moneycontrol", "मनीकंट्रोल"), "com.divami.MoneyControl"),

        // --- Social & Short Video (16) ---
        guide(
            name = "Instagram",
            aliases = listOf("insta", "instagram", "ig", "इंस्टाग्राम", "इंस्टा"),
            pkg = "com.instagram.android",
            category = "Social",
            deepLinks = mapOf("profile" to "https://instagram.com/{username}"),
            tasks = mapOf(
                "send_dm" to listOf("Open Instagram", "Tap DM/Messages icon", "Search username", "Type message -> tap Send"),
                "comment_post" to listOf("Tap Comment icon on post", "Type comment", "Tap Post/Send"),
                "watch_reels" to listOf("Tap Reels tab", "Swipe up for next reel"),
                "search_user" to listOf("Tap Search", "Type username/query", "Open profile")
            ),
            landmarks = listOf("Home", "Search and explore", "Create", "Reels", "Profile", "Comment", "Add a comment", "Post", "Send")
        ),
        guide(
            name = "YouTube",
            aliases = listOf("yt", "youtube", "यूट्यूब", "यूटयूब", "यूटूब", "यट्यूब"),
            pkg = "com.google.android.youtube",
            category = "Video",
            deepLinks = mapOf("search" to "https://www.youtube.com/results?search_query={query}"),
            tasks = mapOf(
                "play_video" to listOf("Open YouTube", "Tap Search", "Type query", "Tap video"),
                "skip_ad" to listOf("Tap Skip when visible"),
                "shorts" to listOf("Tap Shorts tab", "Swipe up for next short")
            ),
            landmarks = listOf("Home", "Shorts", "Subscriptions", "You", "Search", "Skip")
        ),
        guide(
            name = "X (Twitter)",
            aliases = listOf("twitter", "x", "ट्विटर", "एक्स"),
            pkg = "com.twitter.android",
            category = "Social",
            tasks = mapOf("post_tweet" to listOf("Open X", "Tap compose/Post", "Type text", "Tap Post")),
            landmarks = listOf("Home", "Search", "Communities", "Notifications", "Messages", "Post")
        ),
        guide(
            name = "Facebook",
            aliases = listOf("fb", "facebook", "फेसबुक", "फ़ेसबुक"),
            pkg = "com.facebook.katana",
            category = "Social",
            tasks = mapOf("search_person" to listOf("Open Facebook", "Tap Search", "Type name or topic")),
            landmarks = listOf("Home", "Friends", "Video", "Marketplace", "Notifications", "Menu")
        ),
        guide(
            name = "LinkedIn",
            aliases = listOf("linkedin", "लिंक्डइन"),
            pkg = "com.linkedin.android",
            category = "Professional",
            tasks = mapOf("search_jobs" to listOf("Open LinkedIn", "Tap Jobs or Search", "Type role/company")),
            landmarks = listOf("Home", "My Network", "Post", "Notifications", "Jobs", "Search")
        ),
        guide(
            name = "Reddit",
            aliases = listOf("reddit", "रेडिट"),
            pkg = "com.reddit.frontpage",
            category = "Social",
            tasks = mapOf("search_topic" to listOf("Open Reddit", "Tap Search", "Type query", "Open post")),
            landmarks = listOf("Home", "Communities", "Create", "Chat", "Inbox")
        ),
        guide(
            name = "Pinterest",
            aliases = listOf("pinterest", "पिनटेरेस्ट"),
            pkg = "com.pinterest",
            category = "Social",
            tasks = mapOf("search_ideas" to listOf("Open Pinterest", "Tap Search", "Type idea", "Save pin")),
            landmarks = listOf("Home", "Search", "Create", "Notifications", "Saved")
        ),
        guide(
            name = "Threads",
            aliases = listOf("threads", "थ्रेड्स"),
            pkg = "com.instagram.barcelona",
            category = "Social",
            tasks = mapOf("post_thread" to listOf("Open Threads", "Tap compose", "Type text", "Tap Post")),
            landmarks = listOf("Home", "Search", "Post", "Activity", "Profile")
        ),
        guide(
            name = "ShareChat",
            aliases = listOf("sharechat", "शेयरचैट"),
            pkg = "in.mohalla.sharechat",
            category = "Social",
            tasks = mapOf("browse_feed" to listOf("Open ShareChat", "Browse feed or tap Search", "Type topic")),
            landmarks = listOf("Home", "Chat", "Search", "Profile")
        ),
        guide(
            name = "Moj",
            aliases = listOf("moj", "मोज"),
            pkg = "in.mohalla.video",
            category = "Short Video",
            tasks = mapOf("watch_videos" to listOf("Open Moj", "Swipe up to watch short videos", "Tap Search for topic")),
            landmarks = listOf("For You", "Following", "Search", "Profile")
        ),
        guide(
            name = "Josh",
            aliases = listOf("josh", "जोश"),
            pkg = "com.eterno.shortvideos",
            category = "Short Video",
            tasks = mapOf("watch_videos" to listOf("Open Josh", "Swipe up for videos or tap Search")),
            landmarks = listOf("For You", "Search", "Profile")
        ),
        guide(
            name = "Koo",
            aliases = listOf("koo", "कू"),
            pkg = "com.koo.app",
            category = "Social",
            tasks = mapOf("browse_feed" to listOf("Open Koo", "Tap Search or read feed")),
            landmarks = listOf("Feed", "Search", "Post", "Profile")
        ),
        guide(
            name = "Tumblr",
            aliases = listOf("tumblr"),
            pkg = "com.tumblr",
            category = "Social",
            tasks = mapOf("search_posts" to listOf("Open Tumblr", "Tap Search", "Type tag or blog")),
            landmarks = listOf("Home", "Explore", "Activity", "Account")
        ),
        guide(
            name = "Quora",
            aliases = listOf("quora", "कोरा"),
            pkg = "com.quora.android",
            category = "Q&A",
            tasks = mapOf("search_question" to listOf("Open Quora", "Tap Search", "Type question/topic")),
            landmarks = listOf("Home", "Following", "Answer", "Spaces", "Search")
        ),
        guide(
            name = "Medium",
            aliases = listOf("medium", "मीडियम"),
            pkg = "com.medium.reader",
            category = "Reading",
            tasks = mapOf("read_article" to listOf("Open Medium", "Tap Search", "Type topic", "Open article")),
            landmarks = listOf("Home", "Search", "Lists", "Profile")
        ),
        guide(
            name = "Substack",
            aliases = listOf("substack"),
            pkg = "com.substack.app",
            category = "Reading",
            tasks = mapOf("read_newsletter" to listOf("Open Substack", "Tap Search or Home", "Select publication")),
            landmarks = listOf("Home", "Subscriptions", "Chat", "Activity", "Search")
        ),

        // --- Music & Audio (12) ---
        musicGuide("YouTube Music", listOf("yt music", "youtube music", "यूट्यूब म्यूजिक"), "com.google.android.apps.youtube.music", emptyMap(), listOf("Home", "Samples", "Explore", "Library")),
        musicGuide("Spotify", listOf("spotify", "स्पॉटिफाई"), "com.spotify.music", mapOf("search" to "spotify:search:{query}"), listOf("Home", "Search", "Your Library")),
        musicGuide("JioSaavn", listOf("jiosaavn", "saavn", "जियोसावन", "सावन"), "com.jio.media.jiobeats", emptyMap(), listOf("Music", "Podcasts", "Search", "My Library")),
        musicGuide("Amazon Prime Music", listOf("amazon music", "prime music"), "com.amazon.mp3"),
        musicGuide("Gaana", listOf("gaana", "गाना"), "com.gaana"),
        musicGuide("Wynk Music", listOf("wynk", "wynk music", "विंक"), "com.bsbportal.music"),
        musicGuide("Apple Music", listOf("apple music", "एप्पल म्यूजिक"), "com.apple.android.music"),
        musicGuide("SoundCloud", listOf("soundcloud", "साउंडक्लाउड"), "com.soundcloud.android"),
        musicGuide("Audible", listOf("audible", "ऑडिबल"), "com.audible.application", emptyMap(), listOf("Home", "Library", "Discover")),
        musicGuide("Pocket FM", listOf("pocket fm", "पॉकेट एफएम"), "com.pocketfm.android"),
        musicGuide("Kuku FM", listOf("kuku fm", "कुकू एफएम"), "com.vlv.aravali"),
        musicGuide("Shazam", listOf("shazam", "शैज़ैम"), "com.shazam.android"),

        // --- OTT, TV & Movies (15) ---
        ottGuide("JioHotstar", listOf("hotstar", "jiohotstar", "disney hotstar", "हॉटस्टार", "जियोहॉटस्टार"), "in.startv.hotstar", listOf("Home", "Search", "New & Hot", "Downloads")),
        ottGuide("Netflix", listOf("netflix", "नेटफ्लिक्स"), "com.netflix.mediaclient", listOf("Home", "New & Hot", "My Netflix", "Search")),
        ottGuide("Amazon Prime Video", listOf("prime video", "prime", "प्राइम", "प्राइमवीडियो"), "com.amazon.avod.thirdpartyclient", listOf("Home", "Prime", "Downloads", "Search")),
        ottGuide("SonyLIV", listOf("sonyliv", "sony liv", "सोनीलिव"), "com.sonyliv"),
        ottGuide("ZEE5", listOf("zee5", "zee 5", "जी5", "ज़ी5"), "com.graymatrix.did"),
        ottGuide("JioCinema", listOf("jiocinema", "jio cinema", "जियोसिनेमा"), "com.jio.media.ondemand"),
        ottGuide("MX Player", listOf("mx player", "mx", "एमएक्सप्लेयर"), "com.mxtech.videoplayer.ad"),
        ottGuide("VLC for Android", listOf("vlc", "vlc player", "वीएलसी"), "org.videolan.vlc"),
        ottGuide("Crunchyroll", listOf("crunchyroll", "क्रंचीरोल"), "com.crunchyroll.crunchyroid"),
        ottGuide("Aha", listOf("aha", "aha ott"), "aha.video"),
        ottGuide("Hoichoi", listOf("hoichoi", "होइचोई"), "com.hoichoi.android"),
        ottGuide("Sun NXT", listOf("sun nxt", "sunnxt"), "net.sunnxt.app"),
        ottGuide("Eros Now", listOf("eros now", "eros"), "com.erosnow"),
        ottGuide("BookMyShow", listOf("bms", "bookmyshow", "बुकमायशो"), "com.bt.bms", listOf("Home", "Movies", "Events", "Profile", "Book tickets")),
        ottGuide("District by Zomato", listOf("district", "district app", "डिस्ट्रिक्ट"), "com.district.india"),

        // --- Food, Grocery & Quick Commerce (18) ---
        foodGuide("Zomato", listOf("zomato", "ज़ोमैटो", "जोमैटो", "ज़ोमेटो"), "com.application.zomato", listOf("Delivery", "Dining", "View Cart", "Place Order")),
        foodGuide("Swiggy", listOf("swiggy", "स्विगी"), "in.swiggy.android", listOf("Swiggy", "Food", "Instamart", "View Cart", "Proceed to Pay")),
        foodGuide("Blinkit", listOf("blinkit", "grofers", "ब्लिंकिट"), "com.grofers.customerapp", listOf("Search", "ADD", "View Cart", "Proceed to Pay")),
        foodGuide("Zepto", listOf("zepto", "ज़ेप्टो"), "com.zeptoconsumerapp", listOf("Zepto", "Add", "View Cart", "Click to Pay")),
        foodGuide("BigBasket", listOf("bigbasket", "bb", "bbnow", "बिगबास्केट"), "com.bigbasket.mobileapp", listOf("Home", "Categories", "Basket", "Checkout")),
        foodGuide("JioMart", listOf("jiomart", "जियोमार्ट"), "com.jpl.jiomart", listOf("Home", "Categories", "Cart")),
        foodGuide("Domino's Pizza", listOf("dominos", "domino's", "डोमिनोज़"), "com.Dominos", listOf("Delivery", "Takeaway", "Menu", "Add to Cart")),
        foodGuide("McDonald's India", listOf("mcd", "mcdonalds", "मैकडॉनल्ड्स"), "com.mcdonalds.mobile", listOf("McDelivery", "Deals", "Menu")),
        foodGuide("KFC India", listOf("kfc", "केएफसी"), "com.kfc.in"),
        foodGuide("Pizza Hut", listOf("pizza hut", "पिज्जा हट"), "in.pizzahut.android"),
        foodGuide("Burger King India", listOf("burger king", "bk", "बर्गर किंग"), "in.burgerking.android"),
        foodGuide("Starbucks India", listOf("starbucks", "स्टारबक्स"), "com.starbucks.in"),
        foodGuide("Subway India", listOf("subway", "सबवे"), "com.subway.india"),
        foodGuide("EatSure", listOf("eatsure", "eat sure", "ईटश्योर"), "com.done.faasos"),
        foodGuide("box8", listOf("box8", "box 8", "बॉक्स8"), "com.box8.app"),
        foodGuide("Country Delight", listOf("country delight", "कंट्री डिलाइट"), "com.countrydelight.customer"),
        foodGuide("Milkbasket", listOf("milkbasket", "मिल्कबास्केट"), "in.milkbasket.customer"),
        foodGuide("Licious", listOf("licious", "लिशियस"), "com.licious"),

        // --- Rides, Travel, Maps & Transit (18) ---
        guide(
            name = "Google Maps",
            aliases = listOf("maps", "google maps", "navigation", "मैप्स", "मैप", "गूगलमैप", "गूगलमैप्स"),
            pkg = "com.google.android.apps.maps",
            category = "Navigation",
            deepLinks = mapOf("navigate" to "google.navigation:q={destination}"),
            tasks = mapOf(
                "start_navigation" to listOf("Open Maps or navigate intent", "Search place", "Tap Directions", "Tap Start")
            ),
            landmarks = listOf("Search here", "Directions", "Start", "Explore", "Go")
        ),
        guide(
            name = "Uber",
            aliases = listOf("uber", "उबर"),
            pkg = "com.ubercab",
            category = "Cab",
            tasks = mapOf("book_ride" to listOf("Open Uber", "Tap Where to?", "Enter drop location", "Select ride option")),
            landmarks = listOf("Where to?", "Rides", "Package", "Uber Go", "Uber Auto", "Moto"),
            warnings = "Confirm pickup, drop, fare, and booking before confirming ride."
        ),
        guide(
            name = "Ola Cabs",
            aliases = listOf("ola", "ओला"),
            pkg = "com.olacabs.customer",
            category = "Cab",
            tasks = mapOf("book_ride" to listOf("Open Ola", "Tap Search Destination", "Enter drop location", "Select ride")),
            landmarks = listOf("Search Destination", "Auto", "Mini", "Prime Sedan", "Book"),
            warnings = "Confirm pickup, drop, fare, and booking before confirming ride."
        ),
        guide(
            name = "Rapido",
            aliases = listOf("rapido", "रैपिडो"),
            pkg = "com.rapido.passenger",
            category = "Bike/Auto",
            tasks = mapOf("book_ride" to listOf("Open Rapido", "Tap Where are you going?", "Enter destination", "Select Bike/Auto/Cab")),
            landmarks = listOf("Where are you going?", "Bike", "Auto", "Cab"),
            warnings = "Confirm ride details before booking."
        ),
        guide(
            name = "Namma Yatri",
            aliases = listOf("namma yatri", "नम्मा यात्री"),
            pkg = "in.juspay.nammayatri",
            category = "Auto/Cab",
            tasks = mapOf("book_auto" to listOf("Open Namma Yatri", "Enter destination", "Select Auto/Cab", "Confirm booking")),
            landmarks = listOf("Where to?", "Auto", "Cab", "Book Auto")
        ),
        guide(
            name = "Porter",
            aliases = listOf("porter", "पोर्टर"),
            pkg = "com.theporter.android.customerapp",
            category = "Logistics",
            tasks = mapOf("book_delivery" to listOf("Open Porter", "Select vehicle", "Enter pickup/drop", "Review fare")),
            landmarks = listOf("Two Wheelers", "Trucks", "Packers & Movers", "Proceed")
        ),
        guide(
            name = "IRCTC Rail Connect",
            aliases = listOf("irctc", "train ticket", "आईआरसीटीसी"),
            pkg = "cris.org.in.prs.ima",
            category = "Travel",
            tasks = mapOf(
                "search_trains" to listOf("Open IRCTC", "Tap Train -> Book Ticket", "Enter source, destination, date", "Search Trains"),
                "check_pnr" to listOf("Tap Train -> PNR Enquiry", "Enter PNR", "Search")
            ),
            landmarks = listOf("Train", "Book Ticket", "My Bookings", "PNR Enquiry")
        ),
        guide(
            name = "Where is my Train",
            aliases = listOf("where is my train", "live train", "ट्रेन कहां है"),
            pkg = "com.whereismytrain.android",
            category = "Travel",
            tasks = mapOf("check_live_status" to listOf("Open app", "Enter train number/name", "Select train", "Read live status")),
            landmarks = listOf("SPOT", "PNR", "TICKETS", "Find Trains")
        ),
        guide(
            name = "MakeMyTrip",
            aliases = listOf("mmt", "makemytrip", "मेकमायट्रिप"),
            pkg = "com.makemytrip",
            category = "Travel",
            tasks = mapOf("search_travel" to listOf("Open MakeMyTrip", "Select Flights/Hotels/Trains/Buses", "Enter details", "Search")),
            landmarks = listOf("Flights", "Hotels", "Trains", "Buses", "Search")
        ),
        guide(
            name = "redBus",
            aliases = listOf("redbus", "रेडबस"),
            pkg = "in.redbus.android",
            category = "Travel",
            tasks = mapOf("search_bus" to listOf("Open redBus", "Enter From, To, Date", "Tap Search Buses")),
            landmarks = listOf("Bus Tickets", "Search Buses", "My Bookings")
        ),
        guide(name = "ixigo", aliases = listOf("ixigo", "इक्सिगो"), pkg = "com.ixigo.train.agent", tasks = mapOf("search_travel" to listOf("Open ixigo", "Select Trains/Flights/Buses", "Search"))),
        guide(name = "Goibibo", aliases = listOf("goibibo", "गोइबिबो"), pkg = "com.goibibo", tasks = mapOf("search_travel" to listOf("Open Goibibo", "Select Flights/Hotels/Buses", "Search"))),
        guide(name = "Yatra", aliases = listOf("yatra", "यात्रा"), pkg = "com.yatra.base", tasks = mapOf("search_travel" to listOf("Open Yatra", "Choose trip type", "Search"))),
        guide(name = "Cleartrip", aliases = listOf("cleartrip", "क्लियरट्रिप"), pkg = "com.cleartrip.android", tasks = mapOf("search_travel" to listOf("Open Cleartrip", "Select Flights/Hotels", "Search"))),
        guide(name = "DMRC Momentum 2.0", aliases = listOf("metro", "dmrc", "delhi metro", "मेट्रो"), pkg = "com.dmrc.momentum2", tasks = mapOf("metro_info" to listOf("Open app", "Check route/fare/QR ticket"))),
        guide(name = "Chalo", aliases = listOf("chalo", "chalo bus", "चलो"), pkg = "app.zophop", tasks = mapOf("bus_info" to listOf("Open Chalo", "Search bus route or live bus"))),
        guide(name = "Airbnb", aliases = listOf("airbnb", "एयरबीएनबी"), pkg = "com.airbnb.android", tasks = mapOf("search_stay" to listOf("Open Airbnb", "Search destination & dates", "Browse stays"))),
        guide(name = "OYO", aliases = listOf("oyo", "ओयो"), pkg = "com.oyo.consumer", tasks = mapOf("search_hotel" to listOf("Open OYO", "Search city & dates", "View hotels"))),

        // --- Shopping, Fashion, Beauty & Health (22) ---
        shopGuide("Amazon", listOf("amazon", "amazon india", "अमेज़न", "अमेजन"), "in.amazon.mShop.android.shopping", listOf("Search Amazon.in", "Buy Now", "Your Orders")),
        shopGuide("Flipkart", listOf("flipkart", "फ्लिपकार्ट"), "com.flipkart.android", listOf("Home", "Categories", "Account")),
        shopGuide("Myntra", listOf("myntra", "मिंत्रा"), "com.myntra.android", listOf("Search", "ADD TO BAG", "GO TO BAG")),
        shopGuide("Meesho", listOf("meesho", "मीशो"), "com.meesho.supply", listOf("Home", "Categories", "My Orders")),
        shopGuide("Ajio", listOf("ajio", "अजियो"), "com.ril.ajio", listOf("Search", "Add to Bag", "Bag")),
        shopGuide("Nykaa", listOf("nykaa", "नायका"), "com.fsn.nykaa", listOf("Search", "Add to Bag", "Bag")),
        shopGuide("Nykaa Fashion", listOf("nykaa fashion"), "com.nykaa.fashion"),
        shopGuide("Tata CLiQ", listOf("tata cliq", "cliq", "टाटा क्लिक"), "com.tatacliq.client"),
        shopGuide("Tata CLiQ Luxury", listOf("cliq luxury", "tata cliq luxury"), "com.tatacliq.luxury"),
        shopGuide("FirstCry", listOf("firstcry", "फर्स्टक्राई"), "com.firstcry.mobile"),
        shopGuide("Croma", listOf("croma", "क्रोमा"), "com.infiniti.retail.apps.croma"),
        shopGuide("Reliance Digital", listOf("reliance digital", "रिलायंस डिजिटल"), "com.ril.reliance.digital"),
        shopGuide("Snapdeal", listOf("snapdeal", "स्नैपडील"), "com.snapdeal.main"),
        shopGuide("ShopClues", listOf("shopclues", "शॉपक्लूज़"), "com.shopclues"),
        shopGuide("OLX", listOf("olx", "ओएलएक्स"), "com.olx.olx", listOf("Search", "Chat", "Sell")),
        shopGuide("IKEA India", listOf("ikea", "आइकिया"), "com.ingka.ikea.app"),
        shopGuide("Decathlon", listOf("decathlon", "डेकाथलॉन"), "com.decathlon.app"),
        shopGuide("Lenskart", listOf("lenskart", "लेंसकार्ट"), "com.lenskart.app"),
        shopGuide("Purplle", listOf("purplle", "पर्पल"), "com.purplle.app"),
        shopGuide("Tata 1mg", listOf("1mg", "tata 1mg", "वनएमजी"), "com.aranoah.healthkart.plus", listOf("Home", "Lab Tests", "ADD", "Cart")),
        shopGuide("PharmEasy", listOf("pharmeasy", "फार्मेसी"), "com.phonepe.app.business.pharmacy"),
        shopGuide("Apollo 24|7", listOf("apollo", "apollo 247", "अपोलो"), "com.apollo247.android"),

        // --- Productivity, Google Suite & Cloud (20) ---
        guide(
            name = "Gmail",
            aliases = listOf("gmail", "email", "mail", "जीमेल", "मेल"),
            pkg = "com.google.android.gm",
            category = "Productivity",
            tasks = mapOf("send_email" to listOf("Open Gmail", "Tap Compose", "Fill To, Subject, Body", "Tap Send")),
            landmarks = listOf("Compose", "To", "Subject", "Compose email", "Send"),
            warnings = "Confirm recipient and message before sending email."
        ),
        guide(
            name = "Google Chrome",
            aliases = listOf("chrome", "browser", "क्रोम", "ब्राउज़र", "ब्राउजर"),
            pkg = "com.android.chrome",
            category = "Browser",
            tasks = mapOf("search_web" to listOf("Open Chrome", "Tap address bar", "Type query/URL", "Press Enter")),
            landmarks = listOf("Search or type URL", "New tab", "Downloads")
        ),
        guide(
            name = "Google Drive",
            aliases = listOf("drive", "google drive", "ड्राइव"),
            pkg = "com.google.android.apps.docs",
            category = "Cloud",
            tasks = mapOf("find_file" to listOf("Open Drive", "Tap Search in Drive", "Type file name")),
            landmarks = listOf("Home", "Starred", "Shared", "Files")
        ),
        guide(
            name = "Google Photos",
            aliases = listOf("photos", "gallery", "google photos", "फोटो", "फोटोज", "गैलरी"),
            pkg = "com.google.android.apps.photos",
            category = "Media",
            tasks = mapOf("find_photo" to listOf("Open Photos", "Tap Search", "Type query/person/place")),
            landmarks = listOf("Photos", "Memories", "Library", "Search")
        ),
        guide(
            name = "Google Calendar",
            aliases = listOf("calendar", "कैलेंडर"),
            pkg = "com.google.android.calendar",
            category = "Productivity",
            tasks = mapOf("create_event" to listOf("Open Calendar", "Tap +", "Fill event details", "Tap Save")),
            landmarks = listOf("Schedule", "Day", "Month", "Event", "Save")
        ),
        guide(
            name = "Google Keep",
            aliases = listOf("keep", "notes", "नोट्स", "कीप"),
            pkg = "com.google.android.keep",
            category = "Notes",
            tasks = mapOf("take_note" to listOf("Open Keep", "Tap +", "Type title & note", "Go back to save")),
            landmarks = listOf("Search your notes", "Title", "Note")
        ),
        guide(name = "Google Docs", aliases = listOf("docs", "google docs", "डॉक्स"), pkg = "com.google.android.apps.docs.editors.docs", tasks = mapOf("open_doc" to listOf("Open Docs", "Search or tap document"))),
        guide(name = "Google Sheets", aliases = listOf("sheets", "google sheets", "शीट्स"), pkg = "com.google.android.apps.docs.editors.sheets", tasks = mapOf("open_sheet" to listOf("Open Sheets", "Search or tap spreadsheet"))),
        guide(name = "Google Slides", aliases = listOf("slides", "google slides", "स्लाइड्स"), pkg = "com.google.android.apps.docs.editors.slides", tasks = mapOf("open_slides" to listOf("Open Slides", "Search or tap presentation"))),
        guide(name = "Google Translate", aliases = listOf("translate", "google translate", "अनुवाद"), pkg = "com.google.android.apps.translate", tasks = mapOf("translate_text" to listOf("Open Translate", "Enter text", "Read translation"))),
        guide(name = "Google Lens", aliases = listOf("lens", "google lens", "लेंस"), pkg = "com.google.android.googlequicksearchbox", tasks = mapOf("visual_search" to listOf("Open Google/Lens", "Scan image or text"))),
        guide(name = "Microsoft Outlook", aliases = listOf("outlook", "आउटलुक"), pkg = "com.microsoft.office.outlook", tasks = mapOf("open_mail" to listOf("Open Outlook", "Search mail or tap Compose"))),
        guide(name = "Microsoft Word", aliases = listOf("word", "ms word", "वर्ड"), pkg = "com.microsoft.office.word", tasks = mapOf("open_doc" to listOf("Open Word", "Select document"))),
        guide(name = "Microsoft Excel", aliases = listOf("excel", "ms excel", "एक्सेल"), pkg = "com.microsoft.office.excel", tasks = mapOf("open_sheet" to listOf("Open Excel", "Select workbook"))),
        guide(name = "Notion", aliases = listOf("notion", "नोशन"), pkg = "notion.id", tasks = mapOf("open_page" to listOf("Open Notion", "Search or open page"))),
        guide(name = "Evernote", aliases = listOf("evernote", "एवरनोट"), pkg = "com.evernote", tasks = mapOf("open_note" to listOf("Open Evernote", "Search or create note"))),
        guide(name = "Dropbox", aliases = listOf("dropbox", "ड्रॉपबॉक्स"), pkg = "com.dropbox.android", tasks = mapOf("find_file" to listOf("Open Dropbox", "Search or browse files"))),
        guide(name = "OneDrive", aliases = listOf("onedrive", "one drive", "वनड्राइव"), pkg = "com.microsoft.skydrive", tasks = mapOf("find_file" to listOf("Open OneDrive", "Search or browse files"))),
        guide(name = "Adobe Acrobat Reader", aliases = listOf("pdf", "acrobat", "adobe reader", "पीडीएफ"), pkg = "com.adobe.reader", tasks = mapOf("open_pdf" to listOf("Open Acrobat", "Select PDF file"))),
        guide(name = "Canva", aliases = listOf("canva", "कैनवा"), pkg = "com.canva.editor", tasks = mapOf("search_template" to listOf("Open Canva", "Tap Search", "Type design type"))),

        // --- Government, Telecom, Utilities & System (22) ---
        guide(name = "DigiLocker", aliases = listOf("digilocker", "डिजिलॉकर"), pkg = "com.digilocker.android", category = "Government", tasks = mapOf("open_doc" to listOf("Open DigiLocker", "Tap Issued", "Select document")), landmarks = listOf("Home", "Search", "Issued", "Menu")),
        guide(name = "UMANG", aliases = listOf("umang", "उमंग"), pkg = "in.gov.umang.negd.g2c", category = "Government", tasks = mapOf("search_service" to listOf("Open UMANG", "Tap Search", "Type service name")), landmarks = listOf("Home", "All Services", "Search")),
        guide(name = "mParivahan", aliases = listOf("mparivahan", "parivahan", "rc", "driving licence"), pkg = "com.nic.mparivahan", category = "Government", tasks = mapOf("check_rc" to listOf("Open mParivahan", "Enter RC/DL details"))),
        guide(name = "MyJio", aliases = listOf("myjio", "jio", "मायजियो", "जियो"), pkg = "com.jio.myjio", category = "Telecom", tasks = mapOf("check_balance" to listOf("Open MyJio", "Check Mobile data/plan/recharge")), landmarks = listOf("Home", "Mobile", "Fiber", "Recharge")),
        guide(name = "Airtel Thanks", aliases = listOf("airtel", "airtel thanks", "एयरटेल"), pkg = "com.myairtelapp", category = "Telecom", tasks = mapOf("check_balance" to listOf("Open Airtel Thanks", "Check data/validity/recharge")), landmarks = listOf("Manage", "Pay", "Shop", "Recharge")),
        guide(name = "Vi App", aliases = listOf("vi", "vodafone idea", "वीआई"), pkg = "com.myvodafoneapp", category = "Telecom", tasks = mapOf("check_balance" to listOf("Open Vi", "Check data/plan/recharge"))),
        guide(name = "BSNL Selfcare", aliases = listOf("bsnl", "बीएसएनएल"), pkg = "com.bsnl.selfcare", category = "Telecom", tasks = mapOf("check_balance" to listOf("Open BSNL Selfcare", "Check balance/recharge"))),
        guide(
            name = "Android Settings",
            aliases = listOf("settings", "setting", "सेटिंग्स", "सेटिंग", "सेटिंगस"),
            pkg = "com.android.settings",
            category = "System",
            tasks = mapOf(
                "toggle_wifi" to listOf("Open Settings", "Tap Network & internet / Wi-Fi", "Toggle Wi-Fi"),
                "toggle_bluetooth" to listOf("Open Settings", "Tap Connected devices / Bluetooth", "Toggle Bluetooth"),
                "check_battery" to listOf("Open Settings", "Tap Battery", "Read battery percentage")
            ),
            landmarks = listOf("Network & internet", "Connected devices", "Apps", "Battery", "Display", "Sound")
        ),
        guide(
            name = "Clock",
            aliases = listOf("clock", "alarm", "timer", "stopwatch", "घड़ी", "क्लॉक", "अलार्म", "टाइमर"),
            pkg = "com.google.android.deskclock",
            category = "System",
            tasks = mapOf(
                "set_alarm" to listOf("Open Clock", "Tap Alarm", "Tap +", "Set time", "Confirm"),
                "set_timer" to listOf("Open Clock", "Tap Timer", "Set duration", "Start")
            ),
            landmarks = listOf("Alarm", "Clock", "Timer", "Stopwatch")
        ),
        guide(
            name = "Google Play Store",
            aliases = listOf("play store", "playstore", "प्ले स्टोर", "प्लेस्टोर"),
            pkg = "com.android.vending",
            category = "System",
            deepLinks = mapOf("app_page" to "market://details?id={package_name}"),
            tasks = mapOf("install_app" to listOf("Open Play Store", "Tap Search", "Type app name", "Tap Install")),
            landmarks = listOf("Games", "Apps", "Search", "Install", "Update", "Open")
        ),
        guide(name = "Calculator", aliases = listOf("calculator", "कैलकुलेटर", "कैल्कुलेटर"), pkg = "com.google.android.calculator", category = "System", tasks = mapOf("calculate" to listOf("Open Calculator", "Enter expression"))),
        guide(name = "Camera", aliases = listOf("camera", "कैमरा", "कैमेरा"), pkg = "com.android.camera", category = "System", tasks = mapOf("open_camera" to listOf("Open Camera", "Select Photo/Video/Portrait"))),
        guide(name = "Files", aliases = listOf("files", "file manager", "my files", "फाइल", "फाइल्स", "फाइलमैनेजर"), pkg = "com.google.android.apps.nbu.files", category = "System", tasks = mapOf("browse_files" to listOf("Open Files", "Select Downloads/Images/Documents/Storage"))),
        guide(name = "Contacts", aliases = listOf("contacts", "contact", "कॉन्टैक्ट", "कॉन्टैक्ट्स", "कांटेक्ट"), pkg = "com.google.android.contacts", category = "System", tasks = mapOf("find_contact" to listOf("Open Contacts", "Tap Search", "Type name"))),
        guide(name = "Recorder", aliases = listOf("recorder", "voice recorder", "रिकॉर्डर"), pkg = "com.android.soundrecorder", category = "System", tasks = mapOf("record_audio" to listOf("Open Recorder", "Tap Record"))),
        guide(name = "Weather", aliases = listOf("weather", "मौसम"), pkg = "com.google.android.apps.weather", category = "System", tasks = mapOf("check_weather" to listOf("Open Weather", "View forecast"))),
        guide(name = "WhatsApp Status / Gallery Picker", aliases = listOf("gallery", "गैलरी"), pkg = "com.android.gallery3d", category = "Media", tasks = mapOf("view_media" to listOf("Open Gallery", "Browse photos and videos"))),
        guide(name = "Snapseed", aliases = listOf("snapseed", "स्नैपसीड"), pkg = "com.niksoftware.snapseed", category = "Photo Editing", tasks = mapOf("edit_photo" to listOf("Open Snapseed", "Open photo", "Select Tools"))),
        guide(name = "Picsart", aliases = listOf("picsart", "पिक्सआर्ट"), pkg = "com.picsart.studio", category = "Photo Editing", tasks = mapOf("edit_image" to listOf("Open Picsart", "Tap +", "Select image or template"))),
        guide(name = "CapCut", aliases = listOf("capcut", "कैपकट"), pkg = "com.lemon.lvoverseas", category = "Video Editing", tasks = mapOf("edit_video" to listOf("Open CapCut", "Tap New project", "Select clips"))),
        guide(name = "InShot", aliases = listOf("inshot", "इनशॉट"), pkg = "com.camerasideas.instashot", category = "Video Editing", tasks = mapOf("edit_media" to listOf("Open InShot", "Choose Video/Photo/Collage"))),
        guide(name = "VN Video Editor", aliases = listOf("vn", "vn editor", "वीएन"), pkg = "com.frontrow.vlog", category = "Video Editing", tasks = mapOf("edit_video" to listOf("Open VN", "Tap +", "Select video clips"))),

        // --- AI, Learning, News, Fitness & Games (30) ---
        guide(name = "ChatGPT", aliases = listOf("chatgpt", "gpt", "चैटजीपीटी"), pkg = "com.openai.chatgpt", category = "AI", tasks = mapOf("ask_ai" to listOf("Open ChatGPT", "Type prompt in message box", "Tap Send"))),
        guide(name = "Gemini", aliases = listOf("gemini", "जेमिनी"), pkg = "com.google.android.apps.bard", category = "AI", tasks = mapOf("ask_gemini" to listOf("Open Gemini", "Enter prompt", "Send"))),
        guide(name = "Perplexity", aliases = listOf("perplexity", "परप्लेक्सिटी"), pkg = "ai.perplexity.app.android", category = "AI", tasks = mapOf("search_ai" to listOf("Open Perplexity", "Type question", "Submit"))),
        guide(name = "Claude", aliases = listOf("claude", "क्लाउड"), pkg = "com.anthropic.claude", category = "AI", tasks = mapOf("ask_claude" to listOf("Open Claude", "Enter prompt", "Send"))),
        guide(name = "Microsoft Copilot", aliases = listOf("copilot", "कोपायलट"), pkg = "com.microsoft.copilot", category = "AI", tasks = mapOf("ask_copilot" to listOf("Open Copilot", "Enter prompt", "Send"))),
        guide(name = "Duolingo", aliases = listOf("duolingo", "डुओलिंगो"), pkg = "com.duolingo", category = "Learning", tasks = mapOf("practice_lesson" to listOf("Open Duolingo", "Tap Start/Continue lesson"))),
        guide(name = "Khan Academy", aliases = listOf("khan academy", "खान एकेडमी"), pkg = "org.khanacademy.android", category = "Learning", tasks = mapOf("search_topic" to listOf("Open Khan Academy", "Search subject or topic"))),
        guide(name = "BYJU'S", aliases = listOf("byjus", "byju's", "बायजूज"), pkg = "com.byjus.thelearningapp", category = "Learning", tasks = mapOf("open_learning" to listOf("Open BYJU'S", "Browse courses/lessons"))),
        guide(name = "Unacademy", aliases = listOf("unacademy", "अनअकैडमी"), pkg = "com.unacademyapp", category = "Learning", tasks = mapOf("search_class" to listOf("Open Unacademy", "Search exam/course/educator"))),
        guide(name = "Physics Wallah (PW)", aliases = listOf("pw", "physics wallah", "फिजिक्स वाला"), pkg = "xyz.penpencil.physicswal", category = "Learning", tasks = mapOf("open_batch" to listOf("Open PW", "Go to Batches/Study"))),
        guide(name = "Coursera", aliases = listOf("coursera", "कौरसेरा"), pkg = "org.coursera.android", category = "Learning", tasks = mapOf("search_course" to listOf("Open Coursera", "Search course"))),
        guide(name = "Udemy", aliases = listOf("udemy", "यूडेमी"), pkg = "com.udemy.android", category = "Learning", tasks = mapOf("search_course" to listOf("Open Udemy", "Search course"))),
        guide(name = "Inshorts", aliases = listOf("inshorts", "इनशॉर्ट्स", "news", "न्यूज़"), pkg = "com.nis.app", category = "News", tasks = mapOf("read_news" to listOf("Open Inshorts", "Swipe to read short news"))),
        guide(name = "Dailyhunt", aliases = listOf("dailyhunt", "डेलीहंट"), pkg = "com.eterno", category = "News", tasks = mapOf("read_news" to listOf("Open Dailyhunt", "Browse news or search topic"))),
        guide(name = "Aaj Tak", aliases = listOf("aaj tak", "आज तक"), pkg = "in.AajTak.android", category = "News", tasks = mapOf("watch_news" to listOf("Open Aaj Tak", "Open Live TV or news stories"))),
        guide(name = "NDTV", aliases = listOf("ndtv", "एनडीटीवी"), pkg = "com.ndtv.india", category = "News", tasks = mapOf("read_news" to listOf("Open NDTV", "Read headlines or live"))),
        guide(name = "Cricbuzz", aliases = listOf("cricbuzz", "क्रिकबज़", "cricket score"), pkg = "com.cricbuzz.android", category = "Sports", tasks = mapOf("check_score" to listOf("Open Cricbuzz", "Tap Matches/Live", "Select match"))),
        guide(name = "ESPN", aliases = listOf("espn", "ईएसपीएन"), pkg = "com.espn.score_center", category = "Sports", tasks = mapOf("check_scores" to listOf("Open ESPN", "Browse scores or news"))),
        guide(name = "Strava", aliases = listOf("strava", "स्ट्रावा"), pkg = "com.strava", category = "Fitness", tasks = mapOf("track_activity" to listOf("Open Strava", "Tap Record or check activity"))),
        guide(name = "Healthify", aliases = listOf("healthify", "healthifyme", "हेल्थीफाई"), pkg = "com.healthifyme.basic", category = "Fitness", tasks = mapOf("log_health" to listOf("Open Healthify", "Log meal/water/workout"))),
        guide(name = "Google Fit", aliases = listOf("google fit", "fit", "गूगल फिट"), pkg = "com.google.android.apps.fitness", category = "Fitness", tasks = mapOf("check_steps" to listOf("Open Google Fit", "View steps/activity"))),
        guide(name = "Cult.fit", aliases = listOf("cult", "cultfit", "curefit", "कल्ट"), pkg = "fit.cure.android", category = "Fitness", tasks = mapOf("book_session" to listOf("Open Cult.fit", "Select workout/class"))),
        guide(name = "BGMI", aliases = listOf("bgmi", "pubg", "बीजीएमआई"), pkg = "com.pubg.imobile", category = "Games", tasks = mapOf("launch_game" to listOf("Open BGMI", "Wait for lobby load"))),
        guide(name = "Free Fire MAX", aliases = listOf("free fire", "ff max", "फ्री फायर"), pkg = "com.dts.freefiremax", category = "Games", tasks = mapOf("launch_game" to listOf("Open Free Fire MAX", "Wait for lobby load"))),
        guide(name = "Call of Duty Mobile", aliases = listOf("cod mobile", "call of duty", "codm"), pkg = "com.activision.callofduty.shooter", category = "Games", tasks = mapOf("launch_game" to listOf("Open COD Mobile", "Wait for lobby load"))),
        guide(name = "Minecraft", aliases = listOf("minecraft", "माइनक्राफ्ट"), pkg = "com.mojang.minecraftpe", category = "Games", tasks = mapOf("launch_game" to listOf("Open Minecraft", "Tap Play"))),
        guide(name = "Roblox", aliases = listOf("roblox", "रोब्लॉक्स"), pkg = "com.roblox.client", category = "Games", tasks = mapOf("search_game" to listOf("Open Roblox", "Tap Search", "Type experience", "Tap Play"))),
        guide(name = "Ludo King", aliases = listOf("ludo", "ludo king", "लूडो"), pkg = "com.ludo.king", category = "Games", tasks = mapOf("launch_game" to listOf("Open Ludo King", "Choose mode"))),
        guide(name = "Chess.com", aliases = listOf("chess", "chess.com", "चेस"), pkg = "com.chess", category = "Games", tasks = mapOf("play_chess" to listOf("Open Chess.com", "Tap Play"))),
        guide(name = "Subway Surfers", aliases = listOf("subway surfers", "सबवे सर्फर्स"), pkg = "com.kiloo.subwaysurf", category = "Games", tasks = mapOf("launch_game" to listOf("Open Subway Surfers", "Tap Play")))
    )

    private val byPackage: Map<String, AppGuide> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        HashMap<String, AppGuide>(apps.size * 2).apply {
            for (app in apps) {
                put(app.packageName.lowercase(Locale.ROOT), app)
            }
        }
    }

    private val byAlias: Map<String, AppGuide> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        HashMap<String, AppGuide>(apps.size * 5).apply {
            for (app in apps) {
                put(norm(app.name), app)
                put(compact(app.name), app)
                for (alias in app.aliases) {
                    put(norm(alias), app)
                    put(compact(alias), app)
                }
            }
        }
    }

    private val phraseAliases: List<Pair<String, AppGuide>> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        buildList {
            for (app in apps) {
                for (a in (listOf(app.name) + app.aliases)) {
                    val n = norm(a)
                    if (n.contains(' ') && n.length >= 4) add(n to app)
                }
            }
        }.sortedByDescending { it.first.length }
    }

    private val promptCache = ConcurrentHashMap<String, String>(apps.size)

    fun warmUp() {
        byPackage.size
        byAlias.size
        phraseAliases.size
        for (app in apps) {
            buildPromptContext(app.packageName)
        }
    }

    fun findApp(query: String): AppGuide? {
        val clean = norm(query)
        val comp = compact(query)
        if (clean.isEmpty() && comp.isEmpty()) return null
        return byPackage[query.trim().lowercase(Locale.ROOT)]
            ?: byAlias[clean]
            ?: byAlias[comp]
            ?: apps.firstOrNull { app ->
                val nName = norm(app.name)
                val cName = compact(app.name)
                (clean.length >= 2 && (nName.contains(clean) || cName.contains(comp))) ||
                    app.aliases.any { a ->
                        val na = norm(a)
                        val ca = compact(a)
                        (clean.length >= 2 && (na.contains(clean) || (clean.length >= 4 && clean.contains(na)))) ||
                            (comp.length >= 2 && (ca.contains(comp) || (comp.length >= 4 && comp.contains(ca))))
                    }
            }
    }

    fun detectAppFromCommand(command: String): AppGuide? {
        val lower = norm(command)
        if (lower.isEmpty()) return null
        for ((phrase, guide) in phraseAliases) {
            if (" $lower ".contains(" $phrase ")) {
                return guide
            }
        }
        val words = lower.split(Regex("[^\\p{L}\\p{N}.+]+")).filter { it.isNotEmpty() }
        for (word in words) {
            if (word.length >= 2) {
                byAlias[word]?.let { return it }
                byAlias[compact(word)]?.let { return it }
            }
        }
        return null
    }

    fun buildPromptContext(appQuery: String): String {
        val app = findApp(appQuery) ?: return "App '$appQuery' not in prebuilt playbook."
        return promptCache.getOrPut(app.packageName) {
            buildString(512) {
                appendLine("APP: ${app.name} (${app.packageName}) | Category: ${app.category}")
                if (app.deepLinks.isNotEmpty()) {
                    appendLine("DEEP LINKS: ${app.deepLinks}")
                }
                appendLine("UI LANDMARKS: ${app.uiLandmarks.joinToString(", ")}")
                appendLine("WORKFLOWS:")
                for ((task, steps) in app.workflows) {
                    appendLine("- $task: ${steps.joinToString(" -> ")}")
                }
                if (app.warnings.isNotBlank()) {
                    appendLine("SAFETY RULE: ${app.warnings}")
                }
            }
        }
    }

    fun buildContextForCommand(userCommand: String): String {
        val detected = detectAppFromCommand(userCommand) ?: return ""
        return buildPromptContext(detected.packageName)
    }
}