package com.zyro.app

import java.util.Locale

/**
 * Layer 1: Universal 80+ App Knowledge Base for Zyro / Jarvis.
 * Covers 80+ apps across video editing, social media, commerce, travel,
 * entertainment, productivity, and system utilities with A-to-Z workflows.
 */
object AppPlaybook {

    data class AppGuide(
        val name: String,
        val packageName: String,
        val aliases: List<String>,
        val category: String,
        val workflows: Map<String, List<String>>,
        val uiLandmarks: List<String> = emptyList(),
        val warnings: String = ""
    )

    private fun parseFlow(flow: String): Map<String, List<String>> {
        val steps = flow.split("->")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        return mapOf("default" to if (steps.isNotEmpty()) steps else listOf(flow.trim()))
    }

    private val CATALOG: List<AppGuide> = listOf(
        // Video & Photo Editors (10)
        AppGuide(
            name = "CapCut",
            packageName = "com.lemon.lvoverseas",
            aliases = listOf("capcut", "कैपकट"),
            category = "Video Editor",
            workflows = parseFlow("New Project -> Select clips/photos -> Add -> Trim/Split/Speed/Text/Effects -> Ratio 9:16 for Reels/Shorts -> Export -> Save to device"),
            uiLandmarks = listOf("New project", "Aspect ratio", "Export"),
            warnings = "Verify exported video resolution and aspect ratio before sharing."
        ),
        AppGuide(
            name = "VN Video Editor",
            packageName = "com.frontrow.vlog",
            aliases = listOf("vn", "vn editor", "वीएन"),
            category = "Video Editor",
            workflows = parseFlow("Plus (+) -> New Project -> Pick clips -> Next -> Trim/Cut/Filter/Text/Music -> Export -> Choose resolution -> Save"),
            uiLandmarks = listOf("New Project", "Next", "Export"),
            warnings = "Confirm export settings before rendering long videos."
        ),
        AppGuide(
            name = "InShot",
            packageName = "com.camerasideas.instashot",
            aliases = listOf("inshot", "इनशॉट"),
            category = "Video Editor",
            workflows = parseFlow("Video -> New -> Select clips -> Canvas 9:16 -> Trim/Cut/Music/Text -> Save/Export -> Resolution -> Save"),
            uiLandmarks = listOf("Video", "Canvas", "Save"),
            warnings = "Check watermark and canvas ratio before saving."
        ),
        AppGuide(
            name = "KineMaster",
            packageName = "com.nexstreaming.app.kinemasterfree",
            aliases = listOf("kinemaster", "काइनमास्टर"),
            category = "Video Editor",
            workflows = parseFlow("Create New -> Aspect ratio (9:16 or 16:9) -> Select media -> Trim/Layer/Audio -> Export -> Save video"),
            uiLandmarks = listOf("Create New", "Media", "Export"),
            warnings = "Confirm aspect ratio and export format before rendering."
        ),
        AppGuide(
            name = "Alight Motion",
            packageName = "com.alightcreative.motion",
            aliases = listOf("alight motion", "अलाइट मोशन"),
            category = "Video Editor",
            workflows = parseFlow("Plus (+) -> Ratio/FPS -> Create Project -> Add media/keyframes/effects -> Export -> Video -> Export"),
            uiLandmarks = listOf("Create Project", "Export"),
            warnings = "Verify frame rate and export format before rendering."
        ),
        AppGuide(
            name = "YouCut",
            packageName = "com.ryzenrise.youcut",
            aliases = listOf("youcut", "यूकट"),
            category = "Video Editor",
            workflows = parseFlow("Plus (+) -> Select clips -> Trim/Merge/Filter/Text -> Save -> Quality -> Save"),
            uiLandmarks = listOf("New Project", "Trim", "Save"),
            warnings = "Confirm output quality before saving."
        ),
        AppGuide(
            name = "Vita",
            packageName = "com.snowcorp.vita",
            aliases = listOf("vita", "वीटा"),
            category = "Video Editor",
            workflows = parseFlow("New Project -> Select clips -> Edit/Template/Text/Music -> Export -> Done"),
            uiLandmarks = listOf("New Project", "Export"),
            warnings = "Check template and export options before finishing."
        ),
        AppGuide(
            name = "Mojo",
            packageName = "video.mojo.app",
            aliases = listOf("mojo", "मोजो"),
            category = "Video Editor",
            workflows = parseFlow("Pick template or blank -> Add media -> Edit text/style -> Share/Export"),
            uiLandmarks = listOf("Templates", "Export"),
            warnings = "Review text overlays before exporting."
        ),
        AppGuide(
            name = "Snapseed",
            packageName = "com.niksoftware.snapseed",
            aliases = listOf("snapseed", "स्नैपसीड"),
            category = "Photo Editor",
            workflows = parseFlow("Open photo -> Tools -> Tune Image / Healing / Details -> Export -> Save"),
            uiLandmarks = listOf("Tools", "Export"),
            warnings = "Save a copy so the original photo stays intact."
        ),
        AppGuide(
            name = "Picsart",
            packageName = "com.picsart.studio",
            aliases = listOf("picsart", "पिक्सआर्ट"),
            category = "Photo & Video Editor",
            workflows = parseFlow("Plus (+) -> Pick media -> Tools/Effects/Text/Cutout -> Next -> Save/Export"),
            uiLandmarks = listOf("Create", "Tools", "Export"),
            warnings = "Confirm edits and export format before saving."
        ),

        // Social, Short Video & Messaging (14)
        AppGuide(
            name = "Instagram",
            packageName = "com.instagram.android",
            aliases = listOf("instagram", "insta", "reels", "इंस्टाग्राम", "रील्स"),
            category = "Social & Reels",
            workflows = mapOf(
                "send_dm" to listOf("Open Direct Messages", "Search recipient", "Select chat", "Type message", "Confirm before Send"),
                "default" to listOf("Search/Explore for trends", "Create (+)/Reel", "Select/Edit clip", "Add trending audio/caption/hashtags", "Confirm before final Share/Post")
            ),
            uiLandmarks = listOf("Search", "Create", "Reel", "Share"),
            warnings = "Always confirm before publishing a post/reel or sending a DM."
        ),
        AppGuide(
            name = "YouTube",
            packageName = "com.google.android.youtube",
            aliases = listOf("youtube", "yt", "shorts", "यूट्यूब", "शॉर्ट्स"),
            category = "Video & Shorts",
            workflows = mapOf(
                "play_video" to listOf("Tap Search", "Type query", "Submit search", "Select video/short", "Play"),
                "default" to listOf("Search query or channel", "Open video/short", "Play/Pause/Like/Save/Download", "Or Create (+) -> Upload video/Short")
            ),
            uiLandmarks = listOf("Search", "Shorts", "You", "Downloads"),
            warnings = "Respect copyright and account visibility settings before uploading."
        ),
        AppGuide(
            name = "YouTube Studio",
            packageName = "com.google.android.apps.youtube.creator",
            aliases = listOf("yt studio", "youtube studio", "यूट्यूब स्टूडियो"),
            category = "Creator Studio",
            workflows = parseFlow("Content -> Select video -> Edit title/tags/visibility/thumbnail -> Save"),
            uiLandmarks = listOf("Content", "Visibility", "Save"),
            warnings = "Confirm visibility and metadata changes before saving."
        ),
        AppGuide(
            name = "WhatsApp",
            packageName = "com.whatsapp",
            aliases = listOf("whatsapp", "wa", "व्हाट्सएप"),
            category = "Messaging",
            workflows = mapOf(
                "send_message" to listOf("Search contact/chat", "Open chat", "Type message or attach media", "Confirm recipient & text before Send"),
                "voice_call" to listOf("Search contact", "Open chat", "Tap voice call", "Confirm before calling"),
                "video_call" to listOf("Search contact", "Open chat", "Tap video call", "Confirm before calling"),
                "default" to listOf("Search contact/chat", "Open chat", "Type message or attach media", "Confirm recipient/content before Send")
            ),
            uiLandmarks = listOf("Search", "Chats", "Message", "Send"),
            warnings = "Confirm recipient name and message content before sending."
        ),
        AppGuide(
            name = "WhatsApp Business",
            packageName = "com.whatsapp.w4b",
            aliases = listOf("whatsapp business", "wa business"),
            category = "Business Messaging",
            workflows = parseFlow("Search chat -> Open conversation -> Type reply/catalog/media -> Confirm before Send"),
            uiLandmarks = listOf("Search", "Chats", "Send"),
            warnings = "Confirm customer chat and text before sending."
        ),
        AppGuide(
            name = "Telegram",
            packageName = "org.telegram.messenger",
            aliases = listOf("telegram", "टेलीग्राम"),
            category = "Messaging & Channels",
            workflows = parseFlow("Search channel/user/bot -> Open chat -> Type/attach -> Confirm before Send"),
            uiLandmarks = listOf("Search", "Message", "Send"),
            warnings = "Confirm chat or channel before sending messages or files."
        ),
        AppGuide(
            name = "X (Twitter)",
            packageName = "com.twitter.android",
            aliases = listOf("twitter", "x app", "ट्विटर"),
            category = "Social & News",
            workflows = parseFlow("Search trends/topics -> Read posts -> Compose (+) -> Confirm before Post"),
            uiLandmarks = listOf("Search", "Post"),
            warnings = "Confirm before posting publicly."
        ),
        AppGuide(
            name = "Snapchat",
            packageName = "com.snapchat.android",
            aliases = listOf("snapchat", "स्नैपचैट"),
            category = "Camera & Social",
            workflows = parseFlow("Capture/Select snap -> Add lens/text/caption -> Send To -> Confirm before Send"),
            uiLandmarks = listOf("Camera", "Send To"),
            warnings = "Confirm recipients before sending snaps."
        ),
        AppGuide(
            name = "Reddit",
            packageName = "com.reddit.frontpage",
            aliases = listOf("reddit", "रेडिट"),
            category = "Community & Discussions",
            workflows = parseFlow("Search topic/subreddit -> Open thread -> Read top comments/posts"),
            uiLandmarks = listOf("Search", "Comments"),
            warnings = "Confirm before posting or commenting in communities."
        ),
        AppGuide(
            name = "Pinterest",
            packageName = "com.pinterest",
            aliases = listOf("pinterest", "पिंटरेस्ट"),
            category = "Visual Discovery",
            workflows = parseFlow("Search idea/reference/moodboard -> Open pin -> Save/Download image"),
            uiLandmarks = listOf("Search", "Save"),
            warnings = "Verify image rights before reusing visual assets."
        ),
        AppGuide(
            name = "LinkedIn",
            packageName = "com.linkedin.android",
            aliases = listOf("linkedin", "लिंक्डइन"),
            category = "Professional Network",
            workflows = parseFlow("Search people/jobs/posts -> Open feed/profile/messages -> Confirm before Post/Send"),
            uiLandmarks = listOf("Search", "Post", "Send"),
            warnings = "Confirm before sending messages or publishing posts."
        ),
        AppGuide(
            name = "Threads",
            packageName = "com.instagram.barcelona",
            aliases = listOf("threads", "थ्रेड्स"),
            category = "Social Feed",
            workflows = parseFlow("Search topic -> Browse/Post thread -> Confirm before Post"),
            uiLandmarks = listOf("Search", "New thread", "Post"),
            warnings = "Confirm before posting threads publicly."
        ),
        AppGuide(
            name = "Discord",
            packageName = "com.discord",
            aliases = listOf("discord", "डिस्कॉर्ड"),
            category = "Community Chat",
            workflows = parseFlow("Select server/channel -> Read messages -> Type message -> Confirm before Send"),
            uiLandmarks = listOf("Servers", "Message", "Send"),
            warnings = "Confirm target channel before sending messages."
        ),
        AppGuide(
            name = "Moj",
            packageName = "in.mohalla.video",
            aliases = listOf("moj", "मोज"),
            category = "Short Video",
            workflows = parseFlow("Browse feed or search -> Open creator/video -> Create/Upload"),
            uiLandmarks = listOf("Search", "Create"),
            warnings = "Confirm before uploading videos."
        ),

        // Food, Grocery & Quick Commerce (10)
        AppGuide(
            name = "Zomato",
            packageName = "com.application.zomato",
            aliases = listOf("zomato", "ज़ोमैटो", "जोमैटो"),
            category = "Food Delivery",
            workflows = mapOf(
                "order_food" to listOf("Search restaurant/dish", "Select item/add-ons", "Add to Cart", "View Cart", "Verify total & address", "Confirm before Place Order/Pay"),
                "default" to listOf("Search restaurant/dish", "Select item/add-ons", "Add to Cart", "View Cart", "Verify total & address", "Confirm before Place Order/Pay")
            ),
            uiLandmarks = listOf("Search", "Add to cart", "View Cart", "Place Order"),
            warnings = "Always confirm items, delivery address, and total price before placing an order."
        ),
        AppGuide(
            name = "Swiggy",
            packageName = "in.swiggy.android",
            aliases = listOf("swiggy", "स्विगी"),
            category = "Food Delivery",
            workflows = mapOf(
                "order_food" to listOf("Search food/restaurant", "Add item", "View Cart", "Check price/eta", "Confirm before Proceed to Pay/Order"),
                "default" to listOf("Search food/restaurant", "Add item", "View Cart", "Check price/eta", "Confirm before Proceed to Pay/Order")
            ),
            uiLandmarks = listOf("Search", "Add", "View Cart", "Proceed to Pay"),
            warnings = "Always confirm items, address, and final payable amount before ordering."
        ),
        AppGuide(
            name = "Blinkit",
            packageName = "com.grofers.customerapp",
            aliases = listOf("blinkit", "ब्लिंकिट"),
            category = "Quick Grocery",
            workflows = mapOf(
                "order_grocery" to listOf("Search grocery item", "Add (+)", "Open Cart", "Check item count & total", "Confirm before Pay"),
                "default" to listOf("Search grocery item", "Add (+)", "Open Cart", "Check item count & total", "Confirm before Pay")
            ),
            uiLandmarks = listOf("Search", "ADD", "Cart", "Pay"),
            warnings = "Confirm cart items and total amount before payment."
        ),
        AppGuide(
            name = "Zepto",
            packageName = "com.zeptoconeuro.app",
            aliases = listOf("zepto", "ज़ेप्टो"),
            category = "Quick Grocery",
            workflows = mapOf(
                "order_grocery" to listOf("Search item", "Add to cart", "Go to Cart", "Verify total", "Confirm before Pay"),
                "default" to listOf("Search item", "Add to cart", "Go to Cart", "Verify total", "Confirm before Pay")
            ),
            uiLandmarks = listOf("Search", "Add", "Cart", "Pay"),
            warnings = "Confirm items and total before checkout."
        ),
        AppGuide(
            name = "Swiggy Instamart",
            packageName = "in.swiggy.android",
            aliases = listOf("instamart", "इंस्टामार्ट"),
            category = "Quick Grocery",
            workflows = mapOf(
                "order_grocery" to listOf("Open Instamart", "Search item", "Add", "View Cart", "Confirm before Checkout/Pay"),
                "default" to listOf("Open Instamart", "Search item", "Add", "View Cart", "Confirm before Checkout/Pay")
            ),
            uiLandmarks = listOf("Instamart", "Search", "Cart"),
            warnings = "Confirm items and amount before checkout."
        ),
        AppGuide(
            name = "BigBasket",
            packageName = "com.bigbasket.mobileapp",
            aliases = listOf("bigbasket", "बिगबास्केट"),
            category = "Grocery",
            workflows = mapOf(
                "order_grocery" to listOf("Search item", "Add to basket", "View Basket", "Confirm before Checkout"),
                "default" to listOf("Search item", "Add to basket", "View Basket", "Confirm before Checkout")
            ),
            uiLandmarks = listOf("Search", "Add", "Basket", "Checkout"),
            warnings = "Confirm basket items and total before checkout."
        ),
        AppGuide(
            name = "JioMart",
            packageName = "com.jpl.jiomart",
            aliases = listOf("jiomart", "जियोमार्ट"),
            category = "Grocery & Shopping",
            workflows = parseFlow("Search product -> Add to Cart -> Cart -> Confirm before Checkout/Pay"),
            uiLandmarks = listOf("Search", "Add to Cart", "Cart"),
            warnings = "Confirm items and amount before payment."
        ),
        AppGuide(
            name = "EatSure",
            packageName = "com.cure.mobileapp",
            aliases = listOf("eatsure", "ईटश्योर"),
            category = "Food Delivery",
            workflows = parseFlow("Search meal -> Add to bag -> View bag -> Confirm before Order"),
            uiLandmarks = listOf("Search", "Add to Bag", "Bag"),
            warnings = "Confirm meal items and total before ordering."
        ),
        AppGuide(
            name = "Dominos",
            packageName = "com.Dominos",
            aliases = listOf("dominos", "domino's", "डोमिनोज़"),
            category = "Pizza Delivery",
            workflows = parseFlow("Select pizza/meal -> Add to cart -> Cart -> Confirm before Checkout/Pay"),
            uiLandmarks = listOf("Menu", "Add to Cart", "Cart"),
            warnings = "Confirm items and price before checkout."
        ),
        AppGuide(
            name = "KFC India",
            packageName = "com.kfc.india",
            aliases = listOf("kfc", "केएफसी"),
            category = "Food Delivery",
            workflows = parseFlow("Select item -> Add to cart -> Cart -> Confirm before Checkout/Pay"),
            uiLandmarks = listOf("Search", "Add to Cart", "Cart"),
            warnings = "Confirm items and total before checkout."
        ),

        // Shopping & E-Commerce (10)
        AppGuide(
            name = "Amazon",
            packageName = "in.amazon.mShop.android.shopping",
            aliases = listOf("amazon", "अमेज़न", "अमेजन"),
            category = "Shopping",
            workflows = mapOf(
                "search_product" to listOf("Tap Search", "Type product name", "Submit search", "Compare price & rating", "Open product"),
                "default" to listOf("Search product", "Filter/Sort/Check price & rating", "Open product", "Add to Cart/Buy Now", "Confirm before final Buy/Pay")
            ),
            uiLandmarks = listOf("Search", "Add to Cart", "Buy Now"),
            warnings = "Always confirm product variant, price, and address before buying."
        ),
        AppGuide(
            name = "Flipkart",
            packageName = "com.flipkart.android",
            aliases = listOf("flipkart", "फ्लिपकार्ट"),
            category = "Shopping",
            workflows = mapOf(
                "search_product" to listOf("Tap Search", "Type product name", "Submit search", "Compare price/specs", "Open item"),
                "default" to listOf("Search product", "Compare price/specs", "Open item", "Add to Cart", "Confirm before Buy/Pay")
            ),
            uiLandmarks = listOf("Search", "Add to cart", "Buy now"),
            warnings = "Always confirm item details and price before checkout."
        ),
        AppGuide(
            name = "Myntra",
            packageName = "com.myntra.android",
            aliases = listOf("myntra", "मिंत्रा"),
            category = "Fashion Shopping",
            workflows = parseFlow("Search apparel -> Select size -> Add to Bag -> Bag -> Confirm before Place Order/Pay"),
            uiLandmarks = listOf("Search", "Select Size", "Add to Bag", "Bag"),
            warnings = "Confirm size, price, and address before ordering."
        ),
        AppGuide(
            name = "Meesho",
            packageName = "com.meesho.supply",
            aliases = listOf("meesho", "मीशो"),
            category = "Budget Shopping",
            workflows = parseFlow("Search item -> Select size/variant -> Add to Cart -> Confirm before Order"),
            uiLandmarks = listOf("Search", "Add to Cart"),
            warnings = "Confirm variant and total before placing order."
        ),
        AppGuide(
            name = "Ajio",
            packageName = "com.ril.ajio",
            aliases = listOf("ajio", "अजियो"),
            category = "Fashion Shopping",
            workflows = parseFlow("Search style -> Select size -> Add to Bag -> Confirm before Checkout"),
            uiLandmarks = listOf("Search", "Add to Bag"),
            warnings = "Confirm size and price before checkout."
        ),
        AppGuide(
            name = "Nykaa",
            packageName = "com.fsn.nykaa",
            aliases = listOf("nykaa", "नायका"),
            category = "Beauty & Personal Care",
            workflows = parseFlow("Search product -> Select shade/size -> Add to Bag -> Confirm before Checkout"),
            uiLandmarks = listOf("Search", "Add to Bag"),
            warnings = "Confirm shade/size and amount before checkout."
        ),
        AppGuide(
            name = "1mg",
            packageName = "com.aranoah.healthkart.plus",
            aliases = listOf("1mg", "tata 1mg", "वनएमजी"),
            category = "Pharmacy & Health",
            workflows = parseFlow("Search medicine/lab test -> Add to cart -> Confirm before Order"),
            uiLandmarks = listOf("Search", "Add to cart"),
            warnings = "Verify medicine name, strength, and prescription rules before ordering."
        ),
        AppGuide(
            name = "PharmEasy",
            packageName = "com.phonepe.android.pharmeasy",
            aliases = listOf("pharmeasy", "फार्मेसी"),
            category = "Pharmacy",
            workflows = parseFlow("Search medicine/health product -> Add to cart -> Confirm before Checkout"),
            uiLandmarks = listOf("Search", "Add to cart"),
            warnings = "Confirm medicine details and total before checkout."
        ),
        AppGuide(
            name = "Croma",
            packageName = "com.croma.app",
            aliases = listOf("croma", "क्रोमा"),
            category = "Electronics",
            workflows = parseFlow("Search gadget/appliance -> Check price & specs -> Add to Cart -> Confirm before Buy"),
            uiLandmarks = listOf("Search", "Add to Cart"),
            warnings = "Confirm model specs and price before buying."
        ),
        AppGuide(
            name = "Reliance Digital",
            packageName = "com.ril.reliancedigital",
            aliases = listOf("reliance digital", "रिलायंस डिजिटल"),
            category = "Electronics",
            workflows = parseFlow("Search product -> Check details/price -> Add to Cart -> Confirm before Buy"),
            uiLandmarks = listOf("Search", "Add to Cart"),
            warnings = "Confirm product details and price before buying."
        ),

        // Travel, Cabs & Navigation (10)
        AppGuide(
            name = "Google Maps",
            packageName = "com.google.android.apps.maps",
            aliases = listOf("maps", "google maps", "मैप", "मैप्स", "navigation"),
            category = "Maps & Navigation",
            workflows = mapOf(
                "start_navigation" to listOf("Tap Search", "Enter destination", "Select result", "Tap Directions", "Start navigation"),
                "default" to listOf("Tap search", "Enter destination/place", "Select result", "Tap Directions", "Choose mode (Driving/Walk/Transit)", "Start")
            ),
            uiLandmarks = listOf("Search here", "Directions", "Start"),
            warnings = "Follow road safety rules and verify route before driving."
        ),
        AppGuide(
            name = "Uber",
            packageName = "com.ubercab",
            aliases = listOf("uber", "उबर"),
            category = "Cab & Ride",
            workflows = mapOf(
                "book_ride" to listOf("Enter pickup & drop location", "Compare ride options & fare", "Confirm before Request/Book Ride"),
                "default" to listOf("Enter pickup & drop location", "Compare ride options & fare", "Confirm before Request/Book Ride")
            ),
            uiLandmarks = listOf("Where to?", "Confirm"),
            warnings = "Confirm pickup, drop, and fare before booking a ride."
        ),
        AppGuide(
            name = "Ola",
            packageName = "com.olacabs.customer",
            aliases = listOf("ola", "ओला"),
            category = "Cab & Auto",
            workflows = mapOf(
                "book_ride" to listOf("Enter drop location", "Pick cab/auto/bike & check fare", "Confirm before Book"),
                "default" to listOf("Enter drop location", "Pick cab/auto/bike & check fare", "Confirm before Book")
            ),
            uiLandmarks = listOf("Search destination", "Book"),
            warnings = "Confirm route and fare before booking."
        ),
        AppGuide(
            name = "Rapido",
            packageName = "com.rapido.passenger",
            aliases = listOf("rapido", "रैपिडो"),
            category = "Bike & Auto Ride",
            workflows = mapOf(
                "book_ride" to listOf("Set pickup & drop", "Check fare", "Confirm before Book Ride"),
                "default" to listOf("Set pickup & drop", "Check fare", "Confirm before Book Ride")
            ),
            uiLandmarks = listOf("Pickup", "Drop", "Book"),
            warnings = "Confirm pickup, drop, and fare before booking."
        ),
        AppGuide(
            name = "IRCTC Rail Connect",
            packageName = "cris.org.in.prs.ima",
            aliases = listOf("irctc", "train", "ट्रेन"),
            category = "Train Booking",
            workflows = mapOf(
                "search_trains" to listOf("Plan My Journey", "Enter stations & date", "Search trains", "Check availability"),
                "check_live_status" to listOf("Open train status/PNR section", "Enter train number/PNR", "Check status"),
                "default" to listOf("Plan My Journey", "Enter stations & date", "Search trains", "Check availability", "Confirm before Booking/Payment")
            ),
            uiLandmarks = listOf("Plan My Journey", "Search Trains"),
            warnings = "Confirm passenger details, date, and fare before booking/payment."
        ),
        AppGuide(
            name = "MakeMyTrip",
            packageName = "com.makemytrip",
            aliases = listOf("makemytrip", "mmt", "मेकमायट्रिप"),
            category = "Flights, Hotels & Trains",
            workflows = parseFlow("Select tab (Flights/Hotels/Trains/Bus) -> Enter route/dates -> Search -> Compare fares -> Confirm before Book/Pay"),
            uiLandmarks = listOf("Flights", "Hotels", "Trains", "Search"),
            warnings = "Confirm travel dates, passenger details, and fare before booking."
        ),
        AppGuide(
            name = "redBus",
            packageName = "in.redbus.android",
            aliases = listOf("redbus", "रेडबस"),
            category = "Bus Booking",
            workflows = parseFlow("Enter From/To/Date -> Search buses -> Select bus & seat -> Confirm before Proceed/Pay"),
            uiLandmarks = listOf("From", "To", "Search buses"),
            warnings = "Confirm boarding point, seat, and fare before paying."
        ),
        AppGuide(
            name = "Ixigo",
            packageName = "com.ixigo.train.activities",
            aliases = listOf("ixigo", "इक्सिगो"),
            category = "Travel & Train/Flight",
            workflows = parseFlow("Search trains/flights/PNR -> Check status or options -> Confirm before Booking"),
            uiLandmarks = listOf("Search", "PNR"),
            warnings = "Confirm details and fare before booking."
        ),
        AppGuide(
            name = "BookMyShow",
            packageName = "com.bt.paiss",
            aliases = listOf("bookmyshow", "bms", "बुकमायशो"),
            category = "Movies & Events",
            workflows = parseFlow("Search movie/event -> Select showtime & seats -> Confirm before Pay"),
            uiLandmarks = listOf("Search", "Book tickets"),
            warnings = "Confirm showtime, seats, and total before paying."
        ),
        AppGuide(
            name = "IndiGo",
            packageName = "net.inn.indigo",
            aliases = listOf("indigo", "इंडिगो"),
            category = "Flights",
            workflows = parseFlow("Enter origin/destination/date -> Search flights -> Confirm before Booking"),
            uiLandmarks = listOf("From", "To", "Search Flights"),
            warnings = "Confirm flight timing, passenger details, and fare before booking."
        ),

        // Music, Video OTT & Media (10)
        AppGuide(
            name = "Spotify",
            packageName = "com.spotify.music",
            aliases = listOf("spotify", "स्पोटिफाई"),
            category = "Music & Podcasts",
            workflows = mapOf(
                "play_song" to listOf("Tap Search", "Type song/artist/playlist", "Select result", "Play"),
                "default" to listOf("Tap Search", "Type song/artist/playlist", "Tap result", "Play")
            ),
            uiLandmarks = listOf("Search", "Play"),
            warnings = ""
        ),
        AppGuide(
            name = "YouTube Music",
            packageName = "com.google.android.apps.youtube.music",
            aliases = listOf("yt music", "youtube music", "यूट्यूब म्यूजिक"),
            category = "Music",
            workflows = mapOf(
                "play_song" to listOf("Tap Search", "Type track/artist", "Open result", "Play"),
                "default" to listOf("Search track/artist", "Open result", "Play")
            ),
            uiLandmarks = listOf("Search", "Play"),
            warnings = ""
        ),
        AppGuide(
            name = "JioSaavn",
            packageName = "com.jio.media.jiobeats",
            aliases = listOf("jiosaavn", "saavn", "जियोसावन"),
            category = "Music",
            workflows = parseFlow("Search song/playlist -> Play track"),
            uiLandmarks = listOf("Search", "Play"),
            warnings = ""
        ),
        AppGuide(
            name = "Netflix",
            packageName = "com.netflix.mediaclient",
            aliases = listOf("netflix", "नेटफ्लिक्स"),
            category = "Streaming OTT",
            workflows = parseFlow("Search title or browse -> Select show/movie -> Play"),
            uiLandmarks = listOf("Search", "Play"),
            warnings = ""
        ),
        AppGuide(
            name = "JioHotstar",
            packageName = "in.startv.hotstar",
            aliases = listOf("hotstar", "jiohotstar", "jio hotstar", "हॉटस्टार", "match", "क्रिकेट"),
            category = "Live Sports & OTT",
            workflows = parseFlow("Search match/show/movie or tap Sports/Live -> Open stream -> Play"),
            uiLandmarks = listOf("Search", "Sports", "Watch"),
            warnings = ""
        ),
        AppGuide(
            name = "Prime Video",
            packageName = "com.amazon.avod.thirdpartyclient",
            aliases = listOf("prime video", "amazon prime", "प्राइम वीडियो"),
            category = "Streaming OTT",
            workflows = parseFlow("Search movie/series -> Select title -> Watch"),
            uiLandmarks = listOf("Find", "Watch now"),
            warnings = ""
        ),
        AppGuide(
            name = "SonyLIV",
            packageName = "com.sonyliv",
            aliases = listOf("sonyliv", "सोनीलिव"),
            category = "Sports & OTT",
            workflows = parseFlow("Search live match/show -> Open stream -> Play"),
            uiLandmarks = listOf("Search", "Watch"),
            warnings = ""
        ),
        AppGuide(
            name = "ZEE5",
            packageName = "com.graymatrix.did",
            aliases = listOf("zee5", "ज़ी5"),
            category = "Streaming OTT",
            workflows = parseFlow("Search show/movie -> Select -> Play"),
            uiLandmarks = listOf("Search", "Play"),
            warnings = ""
        ),
        AppGuide(
            name = "MX Player",
            packageName = "com.mxtech.videoplayer.ad",
            aliases = listOf("mx player", "एमएक्स प्लेयर"),
            category = "Video Player",
            workflows = parseFlow("Browse local videos or search -> Play video"),
            uiLandmarks = listOf("Local", "Video"),
            warnings = ""
        ),
        AppGuide(
            name = "Photos / Gallery",
            packageName = "com.google.android.apps.photos",
            aliases = listOf("gallery", "photos", "गैलरी", "फोटो"),
            category = "Media Library",
            workflows = parseFlow("Open Photos/Gallery -> Browse recent photos/videos/clips -> Select media"),
            uiLandmarks = listOf("Photos", "Library", "Videos"),
            warnings = "Confirm before deleting any photos or video clips."
        ),

        // Browsers, AI, Productivity & System Utilities (16+)
        AppGuide(
            name = "Google Chrome",
            packageName = "com.android.chrome",
            aliases = listOf("chrome", "browser", "क्रोम", "ब्राउज़र"),
            category = "Web Browser",
            workflows = parseFlow("Tap address/search bar -> Type query or URL -> Enter -> Read/scroll results or download media"),
            uiLandmarks = listOf("Search or type URL", "Downloads"),
            warnings = "Verify website source before downloading files or entering details."
        ),
        AppGuide(
            name = "Google App",
            packageName = "com.google.android.googlequicksearchbox",
            aliases = listOf("google", "गूगल", "news", "खबर", "खबरें"),
            category = "Search & News/Discover",
            workflows = parseFlow("Search query, live scores, or latest news -> Read top results/headlines"),
            uiLandmarks = listOf("Search", "Discover"),
            warnings = ""
        ),
        AppGuide(
            name = "Gmail",
            packageName = "com.google.android.gm",
            aliases = listOf("gmail", "email", "mail", "जीमेल", "ईमेल"),
            category = "Email",
            workflows = mapOf(
                "send_email" to listOf("Tap Compose", "Enter To address", "Enter Subject & Body", "Confirm recipient & text before Send"),
                "default" to listOf("Search inbox or Compose", "Fill To/Subject/Body", "Confirm recipient & text before Send")
            ),
            uiLandmarks = listOf("Compose", "To", "Subject", "Send"),
            warnings = "Confirm email address, subject, and message before sending."
        ),
        AppGuide(
            name = "Google Calendar",
            packageName = "com.google.android.calendar",
            aliases = listOf("calendar", "कैलेंडर"),
            category = "Schedule & Events",
            workflows = parseFlow("View schedule or tap (+) -> Set event title/time/date -> Save"),
            uiLandmarks = listOf("Create", "Save"),
            warnings = "Confirm event date and time before saving."
        ),
        AppGuide(
            name = "Clock / Alarms",
            packageName = "com.google.android.deskclock",
            aliases = listOf("clock", "alarm", "timer", "अलार्म", "टाइमर"),
            category = "Alarm & Timer",
            workflows = mapOf(
                "set_alarm" to listOf("Open Alarm tab", "Add/edit alarm time", "Enable alarm"),
                "default" to listOf("Switch to Alarm or Timer", "Set time", "Start/Enable")
            ),
            uiLandmarks = listOf("Alarm", "Timer", "Stopwatch"),
            warnings = ""
        ),
        AppGuide(
            name = "Camera",
            packageName = "com.android.camera",
            aliases = listOf("camera", "कैमरा"),
            category = "Camera",
            workflows = parseFlow("Select Photo/Video/Portrait -> Frame shot -> Capture/Record"),
            uiLandmarks = listOf("Photo", "Video", "Shutter"),
            warnings = ""
        ),
        AppGuide(
            name = "Files / Downloads",
            packageName = "com.google.android.apps.nbu.files",
            aliases = listOf("files", "downloads", "file manager", "फाइल्स", "डाउनलोड"),
            category = "File Manager",
            workflows = parseFlow("Open Downloads/Videos/Images -> Locate exported/downloaded files -> Open/Share"),
            uiLandmarks = listOf("Downloads", "Videos", "Images"),
            warnings = "Confirm before deleting any files."
        ),
        AppGuide(
            name = "Google Play Store",
            packageName = "com.android.vending",
            aliases = listOf("play store", "playstore", "install", "प्ले स्टोर", "इंस्टॉल"),
            category = "App Store",
            workflows = parseFlow("Tap search -> Type app name -> Enter -> Select app -> Tap Install -> Wait for download -> Open"),
            uiLandmarks = listOf("Search apps", "Install", "Open"),
            warnings = "Confirm app name and developer before installing."
        ),
        AppGuide(
            name = "Google Keep",
            packageName = "com.google.android.keep",
            aliases = listOf("keep", "notes", "नोट्स"),
            category = "Notes & Lists",
            workflows = parseFlow("Tap (+) -> Type note/list -> Save"),
            uiLandmarks = listOf("Take a note", "Save"),
            warnings = ""
        ),
        AppGuide(
            name = "Google Docs",
            packageName = "com.google.android.apps.docs.editors.docs",
            aliases = listOf("docs", "google docs", "डॉक्स"),
            category = "Documents",
            workflows = parseFlow("Open document or (+) -> Edit text -> Save"),
            uiLandmarks = listOf("New", "Save"),
            warnings = ""
        ),
        AppGuide(
            name = "Google Sheets",
            packageName = "com.google.android.apps.docs.editors.sheets",
            aliases = listOf("sheets", "google sheets", "शीट्स"),
            category = "Spreadsheets",
            workflows = parseFlow("Open spreadsheet -> View/edit cells"),
            uiLandmarks = listOf("Sheets", "Edit"),
            warnings = ""
        ),
        AppGuide(
            name = "Google Drive",
            packageName = "com.google.android.apps.docs",
            aliases = listOf("drive", "google drive", "ड्राइव"),
            category = "Cloud Storage",
            workflows = parseFlow("Search/browse files -> Open or upload"),
            uiLandmarks = listOf("Search in Drive", "Files"),
            warnings = "Check file sharing permissions before sharing links."
        ),
        AppGuide(
            name = "Phone / Dialer",
            packageName = "com.google.android.dialer",
            aliases = listOf("phone", "call", "dialer", "कॉल", "फोन"),
            category = "Calls",
            workflows = mapOf(
                "call_number" to listOf("Search contact or enter number", "Confirm before placing Call"),
                "default" to listOf("Search contact or enter number", "Confirm before placing Call")
            ),
            uiLandmarks = listOf("Keypad", "Contacts", "Call"),
            warnings = "Confirm contact/number before placing a call."
        ),
        AppGuide(
            name = "Messages",
            packageName = "com.google.android.apps.messaging",
            aliases = listOf("messages", "sms", "मैसेज"),
            category = "SMS",
            workflows = mapOf(
                "send_sms" to listOf("Open thread or start chat", "Type text", "Confirm recipient & text before Send"),
                "default" to listOf("Open thread or start chat", "Type text", "Confirm before Send")
            ),
            uiLandmarks = listOf("Start chat", "Text message", "Send"),
            warnings = "Confirm recipient and SMS content before sending."
        ),
        AppGuide(
            name = "Settings",
            packageName = "com.android.settings",
            aliases = listOf("settings", "सेटिंग", "सेटिंग्स"),
            category = "System Settings",
            workflows = mapOf(
                "toggle_wifi" to listOf("Open Network & internet / Wi-Fi", "Toggle Wi-Fi"),
                "toggle_bluetooth" to listOf("Open Connected devices / Bluetooth", "Toggle Bluetooth"),
                "default" to listOf("Search setting", "Toggle/adjust preference carefully")
            ),
            uiLandmarks = listOf("Search settings", "Network & internet", "Connected devices"),
            warnings = "Avoid changing critical security or device-admin settings unintentionally."
        ),
        AppGuide(
            name = "Gemini",
            packageName = "com.google.android.apps.bard",
            aliases = listOf("gemini", "जेमिनी"),
            category = "AI Assistant",
            workflows = parseFlow("Type/ask prompt -> Read response"),
            uiLandmarks = listOf("Ask Gemini", "Send"),
            warnings = ""
        )
    )

    fun warmUp() {
        if (CATALOG.isEmpty()) return
    }

    fun totalAppsCount(): Int = CATALOG.size

    fun detectAppFromCommand(command: String): AppGuide? {
        val q = command.lowercase(Locale.ROOT)
        return CATALOG.firstOrNull { entry ->
            entry.aliases.any { alias ->
                val a = alias.lowercase(Locale.ROOT).trim()
                a.isNotEmpty() && Regex("(^|[^\\p{L}\\p{N}])${Regex.escape(a)}([^\\p{L}\\p{N}]|$)").containsMatchIn(q)
            }
        }
    }

    fun buildContextForCommand(command: String): String {
        val q = command.lowercase(Locale.ROOT)
        val matched = CATALOG.filter { entry ->
            entry.aliases.any { alias ->
                val a = alias.lowercase(Locale.ROOT).trim()
                a.isNotEmpty() && (q.contains(a) || Regex("(^|[^\\p{L}\\p{N}])${Regex.escape(a)}([^\\p{L}\\p{N}]|$)").containsMatchIn(q))
            }
        }.distinctBy { it.packageName }.take(4)

        val sb = StringBuilder()
        sb.append("Playbook Catalog Size: ").append(CATALOG.size).append("+ apps.\n")

        if (matched.isNotEmpty()) {
            for (m in matched) {
                val flowText = m.workflows["default"]?.joinToString(" -> ").orEmpty()
                sb.append("- ").append(m.name).append(" (").append(m.category).append(", pkg=").append(m.packageName).append("): ")
                    .append(flowText).append('\n')
            }
        }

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