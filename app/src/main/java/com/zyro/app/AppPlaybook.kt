package com.zyro.app

import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * AppPlaybook.kt
 * File 1 of 3: 100+ popular Android apps ke workflows, aliases, deep links,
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

    val apps: List<AppGuide> = listOf(
        AppGuide(
            name = "WhatsApp",
            aliases = listOf("wa", "whatsapp", "watsapp"),
            packageName = "com.whatsapp",
            category = "Messaging",
            deepLinks = mapOf(
                "chat_number" to "[https://wa.me/](https://wa.me/){phone}",
                "send_text" to "[https://wa.me/](https://wa.me/){phone}?text={encoded_text}"
            ),
            workflows = mapOf(
                "send_message" to listOf(
                    "Launch com.whatsapp or wa.me deep link",
                    "Tap top-right Search icon (desc: 'Search')",
                    "Type contact name -> tap first matching chat row",
                    "Focus EditText ('Type a message' / 'Message')",
                    "Type text -> tap Send button (desc: 'Send')"
                ),
                "voice_call" to listOf("Open contact chat -> tap top-right 'Voice call' icon -> confirm dialog if shown"),
                "video_call" to listOf("Open contact chat -> tap top-right 'Video call' icon"),
                "status_post" to listOf("Tap 'Updates' tab -> tap 'My status' or Camera icon -> pick media -> tap Send")
            ),
            uiLandmarks = listOf("Chats", "Updates", "Communities", "Calls", "Search", "Type a message", "Send"),
            warnings = "If multiple contacts match the same name, confirm with user before sending."
        ),
        AppGuide(
            name = "WhatsApp Business",
            aliases = listOf("wa business", "whatsapp business", "w4b"),
            packageName = "com.whatsapp.w4b",
            category = "Messaging",
            workflows = mapOf(
                "send_message" to listOf("Open com.whatsapp.w4b -> Search contact -> Type message -> Tap Send")
            ),
            uiLandmarks = listOf("Chats", "Updates", "Tools", "Calls", "Type a message")
        ),
        AppGuide(
            name = "Telegram",
            aliases = listOf("tg", "telegram"),
            packageName = "org.telegram.messenger",
            category = "Messaging",
            deepLinks = mapOf("user" to "[https://t.me/](https://t.me/){username}"),
            workflows = mapOf(
                "send_message" to listOf(
                    "Open org.telegram.messenger -> Tap top-right Search lens",
                    "Type username/contact -> Tap result -> Type in 'Message' box -> Tap Send arrow"
                )
            ),
            uiLandmarks = listOf("Search", "Message", "Send", "Attach media", "Saved Messages")
        ),
        AppGuide(
            name = "Truecaller",
            aliases = listOf("truecaller", "caller id"),
            packageName = "com.truecaller",
            category = "Calling",
            workflows = mapOf(
                "search_number" to listOf(
                    "Open com.truecaller -> Tap top search bar -> Type number -> Read caller details"
                )
            ),
            uiLandmarks = listOf("Calls", "Messages", "Contacts", "Blocking")
        ),
        AppGuide(
            name = "Google Messages",
            aliases = listOf("sms", "messages", "text message"),
            packageName = "com.google.android.apps.messaging",
            category = "Messaging",
            workflows = mapOf(
                "send_sms" to listOf("Tap 'Start chat' -> Type name or number -> Type message -> Tap 'Send SMS'")
            ),
            uiLandmarks = listOf("Start chat", "Text message", "Send SMS")
        ),
        AppGuide(
            name = "Phone Dialer",
            aliases = listOf("phone", "dialer", "call"),
            packageName = "com.google.android.dialer",
            category = "Calling",
            deepLinks = mapOf("dial" to "tel:{number}"),
            workflows = mapOf(
                "call_number" to listOf("Launch tel:{number} intent or open Dialer -> Enter digits -> Tap Call")
            ),
            uiLandmarks = listOf("Favorites", "Recents", "Contacts", "Keypad", "End call")
        ),
        AppGuide(
            name = "Discord",
            aliases = listOf("discord"),
            packageName = "com.discord",
            category = "Messaging",
            workflows = mapOf(
                "send_dm" to listOf("Open app -> Tap Messages icon -> Search user -> Type message -> Send")
            ),
            uiLandmarks = listOf("Servers", "Messages", "Notifications", "You")
        ),
        AppGuide(
            name = "Snapchat",
            aliases = listOf("snap", "snapchat"),
            packageName = "com.snapchat.android",
            category = "Social",
            workflows = mapOf(
                "send_chat" to listOf("Swipe right to Chat tab -> Tap friend -> Type message -> Press Enter")
            ),
            uiLandmarks = listOf("Map", "Chat", "Camera", "Stories", "Spotlight")
        ),
        AppGuide(
            name = "Signal",
            aliases = listOf("signal"),
            packageName = "org.thoughtcrime.securesms",
            category = "Messaging",
            workflows = mapOf(
                "send_message" to listOf("Open Signal -> Tap compose icon -> Select contact -> Type message -> Send")
            ),
            uiLandmarks = listOf("Chats", "Calls", "Stories", "Signal message", "Send")
        ),
        AppGuide(
            name = "Google Pay",
            aliases = listOf("gpay", "google pay", "tez"),
            packageName = "com.google.android.apps.nbu.paisa.user",
            category = "Payments",
            workflows = mapOf(
                "scan_qr" to listOf("Open GPay -> Tap 'Scan any QR code' -> Enter amount -> Proceed to pay"),
                "pay_contact" to listOf("Tap 'Pay contacts' -> Search name/number -> Enter amount -> Stop at UPI PIN screen"),
                "check_balance" to listOf("Scroll down -> Tap 'Check bank balance' -> Stop at UPI PIN screen")
            ),
            uiLandmarks = listOf("Scan any QR code", "Pay contacts", "Check bank balance"),
            warnings = "CRITICAL: Stop immediately when the UPI PIN screen appears. Let user enter PIN manually."
        ),
        AppGuide(
            name = "PhonePe",
            aliases = listOf("phonepe", "phone pay"),
            packageName = "com.phonepe.app",
            category = "Payments",
            workflows = mapOf(
                "scan_qr" to listOf("Open PhonePe -> Tap QR scanner icon -> Enter amount -> Proceed"),
                "pay_number" to listOf("Tap 'To Mobile Number' -> Enter number -> Enter amount -> Stop at PIN")
            ),
            uiLandmarks = listOf("To Mobile Number", "To Bank/UPI ID", "Check Balance", "Mobile Recharge"),
            warnings = "CRITICAL: Never attempt to enter or read UPI PIN."
        ),
        AppGuide(
            name = "Paytm",
            aliases = listOf("paytm"),
            packageName = "net.one97.paytm",
            category = "Payments",
            workflows = mapOf(
                "scan_qr" to listOf("Open Paytm -> Tap 'Scan & Pay' -> Enter amount -> Stop at UPI PIN"),
                "pay_contact" to listOf("Tap 'To Mobile or Contact' -> Search -> Enter amount -> Pay")
            ),
            uiLandmarks = listOf("Scan & Pay", "To Mobile", "To Bank A/c", "Balance & History"),
            warnings = "CRITICAL: Stop before UPI PIN input."
        ),
        AppGuide(
            name = "CRED",
            aliases = listOf("cred"),
            packageName = "com.dreamplug.androidapp",
            category = "Finance",
            workflows = mapOf(
                "pay_cc_bill" to listOf("Open CRED -> Tap 'Cards' -> Select card -> Tap 'Pay now' -> Proceed")
            ),
            uiLandmarks = listOf("Cards", "Pay now", "Scan & Pay", "Rewards", "Bills")
        ),
        AppGuide(
            name = "BHIM",
            aliases = listOf("bhim", "bhim upi"),
            packageName = "in.org.npci.upiapp",
            category = "Payments",
            workflows = mapOf(
                "send_money" to listOf("Open BHIM -> Tap 'Send' -> Enter UPI ID/Number -> Amount -> Stop at PIN")
            ),
            uiLandmarks = listOf("Send", "Scan", "Transactions", "Profile")
        ),
        AppGuide(
            name = "Amazon Pay",
            aliases = listOf("amazon pay"),
            packageName = "in.amazon.mShop.android.shopping",
            category = "Payments",
            workflows = mapOf(
                "open_pay" to listOf("Open Amazon -> Tap 'Amazon Pay' -> Select Scan QR / Recharge / Bills")
            ),
            uiLandmarks = listOf("Amazon Pay", "Scan any QR", "Send Money", "Mobile Recharge")
        ),
        AppGuide(
            name = "Groww",
            aliases = listOf("groww"),
            packageName = "com.nextbillion.groww",
            category = "Investing",
            workflows = mapOf(
                "check_portfolio" to listOf("Open Groww -> Tap 'Holdings' or 'Mutual Funds' -> Read current value"),
                "search_stock" to listOf("Tap top search bar -> Type stock/fund name -> Open detail page")
            ),
            uiLandmarks = listOf("Stocks", "Mutual Funds", "Holdings", "Orders", "Watchlist"),
            warnings = "Ask explicit user confirmation before executing any Buy/Sell order."
        ),
        AppGuide(
            name = "Zerodha Kite",
            aliases = listOf("kite", "zerodha"),
            packageName = "com.zerodha.kite3",
            category = "Investing",
            workflows = mapOf(
                "check_holdings" to listOf("Open Kite -> Tap 'Portfolio' tab -> View Holdings or Positions")
            ),
            uiLandmarks = listOf("Watchlist", "Orders", "Portfolio", "Bids", "Account"),
            warnings = "Never swipe to Buy/Sell without explicit final user approval."
        ),
        AppGuide(
            name = "Angel One",
            aliases = listOf("angel one", "angel broking"),
            packageName = "com.msf.angelmobile",
            category = "Investing",
            workflows = mapOf(
                "check_portfolio" to listOf("Open Angel One -> Tap 'Portfolio' bottom tab -> Read total value")
            ),
            uiLandmarks = listOf("Home", "Watchlist", "Portfolio", "Orders", "Account")
        ),
        AppGuide(
            name = "YONO SBI",
            aliases = listOf("yono", "sbi", "yono sbi"),
            packageName = "com.sbi.lotusintouch",
            category = "Banking",
            workflows = mapOf(
                "open_banking" to listOf("Open YONO SBI -> Wait for user MPIN/Biometric login -> Tap 'Accounts'")
            ),
            uiLandmarks = listOf("Login", "Accounts", "YONO Pay", "YONO Cash"),
            warnings = "CRITICAL: Never enter MPIN or passwords."
        ),
        AppGuide(
            name = "HDFC Bank MobileBanking",
            aliases = listOf("hdfc", "hdfc bank"),
            packageName = "com.snapwork.hdfc",
            category = "Banking",
            workflows = mapOf(
                "check_account" to listOf("Open HDFC app -> Wait for fingerprint/PIN login -> Read account balance")
            ),
            uiLandmarks = listOf("Login", "Accounts", "Pay", "Cards")
        ),
        AppGuide(
            name = "iMobile Pay (ICICI)",
            aliases = listOf("icici", "imobile"),
            packageName = "com.csam.icici.bank.imobile",
            category = "Banking",
            workflows = mapOf(
                "check_account" to listOf("Open iMobile -> Wait for PIN/Fingerprint -> View balance or Scan QR")
            ),
            uiLandmarks = listOf("Accounts", "Scan any QR", "Send Money", "Cards")
        ),
        AppGuide(
            name = "Instagram",
            aliases = listOf("insta", "instagram", "ig"),
            packageName = "com.instagram.android",
            category = "Social",
            deepLinks = mapOf("profile" to "[https://instagram.com/](https://instagram.com/){username}"),
            workflows = mapOf(
                "send_dm" to listOf("Open Instagram -> Tap DM icon -> Search username -> Type message -> Tap 'Send'"),
                "watch_reels" to listOf("Tap bottom Reels icon -> Swipe up to next reel"),
                "search_user" to listOf("Tap bottom Search -> Type handle -> Tap 'Accounts'")
            ),
            uiLandmarks = listOf("Home", "Search and explore", "Create", "Reels", "Profile", "Message", "Send")
        ),
        AppGuide(
            name = "YouTube",
            aliases = listOf("yt", "youtube"),
            packageName = "com.google.android.youtube",
            category = "Video",
            deepLinks = mapOf("search" to "[https://www.youtube.com/results?search_query=](https://www.youtube.com/results?search_query=){query}"),
            workflows = mapOf(
                "play_video" to listOf("Open YouTube -> Tap top-right Search icon -> Type query -> Tap video"),
                "skip_ad" to listOf("Tap 'Skip' button on bottom-right of player when visible"),
                "shorts" to listOf("Tap 'Shorts' bottom tab -> Swipe up for next video")
            ),
            uiLandmarks = listOf("Home", "Shorts", "Subscriptions", "You", "Search", "Skip")
        ),
        AppGuide(
            name = "YouTube Music",
            aliases = listOf("yt music", "youtube music"),
            packageName = "com.google.android.apps.youtube.music",
            category = "Music",
            workflows = mapOf(
                "play_song" to listOf("Open YT Music -> Tap Search -> Type song/artist -> Tap top song -> Tap 'Play'")
            ),
            uiLandmarks = listOf("Home", "Samples", "Explore", "Library", "Search", "Play")
        ),
        AppGuide(
            name = "X (Twitter)",
            aliases = listOf("twitter", "x"),
            packageName = "com.twitter.android",
            category = "Social",
            workflows = mapOf(
                "post_tweet" to listOf("Open X -> Tap '+' -> Type text -> Tap 'Post'")
            ),
            uiLandmarks = listOf("Home", "Search", "Communities", "Notifications", "Messages", "Post")
        ),
        AppGuide(
            name = "Facebook",
            aliases = listOf("fb", "facebook"),
            packageName = "com.facebook.katana",
            category = "Social",
            workflows = mapOf(
                "search_person" to listOf("Open FB -> Tap Search -> Type name -> Tap 'People'")
            ),
            uiLandmarks = listOf("Home", "Friends", "Video", "Marketplace", "Notifications", "Menu")
        ),
        AppGuide(
            name = "LinkedIn",
            aliases = listOf("linkedin"),
            packageName = "com.linkedin.android",
            category = "Professional",
            workflows = mapOf(
                "search_jobs" to listOf("Open LinkedIn -> Tap 'Jobs' -> Search role & location")
            ),
            uiLandmarks = listOf("Home", "My Network", "Post", "Notifications", "Jobs", "Search")
        ),
        AppGuide(
            name = "Reddit",
            aliases = listOf("reddit"),
            packageName = "com.reddit.frontpage",
            category = "Social",
            workflows = mapOf(
                "search_topic" to listOf("Open Reddit -> Tap Search -> Type query")
            ),
            uiLandmarks = listOf("Home", "Communities", "Create", "Chat", "Inbox")
        ),
        AppGuide(
            name = "Pinterest",
            aliases = listOf("pinterest"),
            packageName = "com.pinterest",
            category = "Social",
            workflows = mapOf(
                "search_ideas" to listOf("Open Pinterest -> Tap Search -> Type idea -> Tap 'Save'")
            ),
            uiLandmarks = listOf("Home", "Search", "Create", "Notifications", "Saved")
        ),
        AppGuide(
            name = "Threads",
            aliases = listOf("threads"),
            packageName = "com.instagram.barcelona",
            category = "Social",
            workflows = mapOf(
                "post_thread" to listOf("Open Threads -> Tap compose icon -> Type text -> Tap 'Post'")
            ),
            uiLandmarks = listOf("Home", "Search", "Post", "Activity", "Profile")
        ),
        AppGuide(
            name = "Zomato",
            aliases = listOf("zomato"),
            packageName = "com.application.zomato",
            category = "Food",
            workflows = mapOf(
                "order_food" to listOf("Open Zomato -> Tap Search -> Type dish/restaurant -> Tap 'ADD' -> View Cart"),
                "track_order" to listOf("Tap active order banner at bottom -> Read ETA")
            ),
            uiLandmarks = listOf("Delivery", "Dining", "ADD", "View Cart", "Place Order"),
            warnings = "Confirm total bill & address with user before tapping final payment button."
        ),
        AppGuide(
            name = "Swiggy",
            aliases = listOf("swiggy"),
            packageName = "in.swiggy.android",
            category = "Food",
            workflows = mapOf(
                "order_food" to listOf("Open Swiggy -> Tap Search -> Type dish/restaurant -> Tap 'ADD' -> View Cart")
            ),
            uiLandmarks = listOf("Swiggy", "Food", "Instamart", "ADD", "View Cart", "Proceed to Pay")
        ),
        AppGuide(
            name = "Domino's Pizza",
            aliases = listOf("dominos", "domino's"),
            packageName = "com.Dominos",
            category = "Food",
            workflows = mapOf(
                "order_pizza" to listOf("Open Domino's -> Browse Menu -> Tap 'Add to Cart' -> View Cart")
            ),
            uiLandmarks = listOf("Delivery", "Takeaway", "Menu", "Add to Cart", "View Cart")
        ),
        AppGuide(
            name = "McDonald's India",
            aliases = listOf("mcd", "mcdonalds"),
            packageName = "com.mcdonalds.mobile",
            category = "Food",
            workflows = mapOf(
                "order_meal" to listOf("Open McDonald's -> Choose McDelivery -> Search item -> Add -> Checkout")
            ),
            uiLandmarks = listOf("McDelivery", "Deals", "Menu", "Cart")
        ),
        AppGuide(
            name = "Blinkit",
            aliases = listOf("blinkit", "grofers"),
            packageName = "com.grofers.customerapp",
            category = "Quick Commerce",
            workflows = mapOf(
                "order_grocery" to listOf("Open Blinkit -> Tap Search -> Type product -> Tap 'ADD' -> View Cart")
            ),
            uiLandmarks = listOf("Search", "ADD", "View Cart", "Proceed to Pay")
        ),
        AppGuide(
            name = "Zepto",
            aliases = listOf("zepto"),
            packageName = "com.zeptoconsumerapp",
            category = "Quick Commerce",
            workflows = mapOf(
                "order_grocery" to listOf("Open Zepto -> Tap Search -> Type item -> Tap 'Add' -> View Cart")
            ),
            uiLandmarks = listOf("Zepto", "Add", "View Cart", "Click to Pay")
        ),
        AppGuide(
            name = "BigBasket",
            aliases = listOf("bigbasket", "bb", "bbnow"),
            packageName = "com.bigbasket.mobileapp",
            category = "Grocery",
            workflows = mapOf(
                "order_grocery" to listOf("Open BigBasket -> Tap Search -> Type item -> Tap 'Add' -> Basket")
            ),
            uiLandmarks = listOf("Home", "Categories", "Search", "Add", "Basket", "Checkout")
        ),
        AppGuide(
            name = "JioMart",
            aliases = listOf("jiomart"),
            packageName = "com.jpl.jiomart",
            category = "Grocery",
            workflows = mapOf(
                "order_item" to listOf("Open JioMart -> Tap Search -> Type item -> Tap 'Add' -> Cart")
            ),
            uiLandmarks = listOf("Home", "Categories", "Add", "Cart")
        ),
        AppGuide(
            name = "Uber",
            aliases = listOf("uber"),
            packageName = "com.ubercab",
            category = "Cab",
            workflows = mapOf(
                "book_ride" to listOf("Open Uber -> Tap 'Where to?' -> Enter destination -> Select ride option")
            ),
            uiLandmarks = listOf("Where to?", "Rides", "Package", "Uber Go", "Uber Auto", "Moto")
        ),
        AppGuide(
            name = "Ola Cabs",
            aliases = listOf("ola"),
            packageName = "com.olacabs.customer",
            category = "Cab",
            workflows = mapOf(
                "book_ride" to listOf("Open Ola -> Tap 'Search Destination' -> Enter drop location -> Select ride")
            ),
            uiLandmarks = listOf("Search Destination", "Auto", "Mini", "Prime Sedan", "Book")
        ),
        AppGuide(
            name = "Rapido",
            aliases = listOf("rapido"),
            packageName = "com.rapido.passenger",
            category = "Bike/Auto",
            workflows = mapOf(
                "book_ride" to listOf("Open Rapido -> Tap 'Where are you going?' -> Enter destination -> Select Bike/Auto")
            ),
            uiLandmarks = listOf("Where are you going?", "Bike", "Auto", "Cab")
        ),
        AppGuide(
            name = "Namma Yatri",
            aliases = listOf("namma yatri"),
            packageName = "in.juspay.nammayatri",
            category = "Auto/Cab",
            workflows = mapOf(
                "book_auto" to listOf("Open Namma Yatri -> Enter destination -> Tap 'Book Auto'")
            ),
            uiLandmarks = listOf("Where to?", "Auto", "Cab", "Book Auto")
        ),
        AppGuide(
            name = "Google Maps",
            aliases = listOf("maps", "google maps", "navigation"),
            packageName = "com.google.android.apps.maps",
            category = "Navigation",
            deepLinks = mapOf("navigate" to "google.navigation:q={destination}"),
            workflows = mapOf(
                "start_navigation" to listOf("Launch google.navigation:q={destination} or search place -> Tap 'Directions' -> 'Start'")
            ),
            uiLandmarks = listOf("Search here", "Directions", "Start", "Explore", "Go")
        ),
        AppGuide(
            name = "Porter",
            aliases = listOf("porter"),
            packageName = "com.theporter.android.customerapp",
            category = "Logistics",
            workflows = mapOf(
                "book_delivery" to listOf("Open Porter -> Select vehicle -> Enter drop address -> Review fare")
            ),
            uiLandmarks = listOf("Two Wheelers", "Trucks", "Packers & Movers", "Proceed")
        ),
        AppGuide(
            name = "Amazon",
            aliases = listOf("amazon", "amazon india"),
            packageName = "in.amazon.mShop.android.shopping",
            category = "Shopping",
            workflows = mapOf(
                "search_product" to listOf("Open Amazon -> Tap 'Search Amazon.in' -> Type product -> Read results"),
                "add_to_cart" to listOf("Open product page -> Tap 'Add to Cart'"),
                "track_order" to listOf("Tap Profile -> Tap 'Your Orders'")
            ),
            uiLandmarks = listOf("Search Amazon.in", "Add to Cart", "Buy Now", "Your Orders", "Cart")
        ),
        AppGuide(
            name = "Flipkart",
            aliases = listOf("flipkart"),
            packageName = "com.flipkart.android",
            category = "Shopping",
            workflows = mapOf(
                "search_product" to listOf("Open Flipkart -> Tap 'Search for products' -> Type item -> Press Enter")
            ),
            uiLandmarks = listOf("Home", "Categories", "Account", "Cart", "Orders")
        ),
        AppGuide(
            name = "Myntra",
            aliases = listOf("myntra"),
            packageName = "com.myntra.android",
            category = "Fashion",
            workflows = mapOf(
                "search_fashion" to listOf("Open Myntra -> Search item -> Select size -> Tap 'ADD TO BAG'")
            ),
            uiLandmarks = listOf("Search", "ADD TO BAG", "GO TO BAG", "Orders")
        ),
        AppGuide(
            name = "Meesho",
            aliases = listOf("meesho"),
            packageName = "com.meesho.supply",
            category = "Shopping",
            workflows = mapOf(
                "search_product" to listOf("Open Meesho -> Tap Search -> Type query -> Open item")
            ),
            uiLandmarks = listOf("Home", "Categories", "My Orders", "Add to Cart")
        ),
        AppGuide(
            name = "Ajio",
            aliases = listOf("ajio"),
            packageName = "com.ril.ajio",
            category = "Fashion",
            workflows = mapOf(
                "search_fashion" to listOf("Open Ajio -> Search item -> Select size -> Tap 'Add to Bag'")
            ),
            uiLandmarks = listOf("Search", "Add to Bag", "Bag", "Account")
        ),
        AppGuide(
            name = "Nykaa",
            aliases = listOf("nykaa"),
            packageName = "com.fsn.nykaa",
            category = "Beauty",
            workflows = mapOf(
                "search_beauty" to listOf("Open Nykaa -> Search product -> Tap 'Add to Bag'")
            ),
            uiLandmarks = listOf("Search", "Add to Bag", "Bag", "Account")
        ),
        AppGuide(
            name = "JioHotstar",
            aliases = listOf("hotstar", "jiohotstar", "disney hotstar"),
            packageName = "in.startv.hotstar",
            category = "OTT",
            workflows = mapOf(
                "play_show_or_match" to listOf("Open JioHotstar -> Tap 'Search' -> Type title -> Tap 'Watch Now'")
            ),
            uiLandmarks = listOf("Home", "Search", "New & Hot", "Downloads", "Watch Now")
        ),
        AppGuide(
            name = "Netflix",
            aliases = listOf("netflix"),
            packageName = "com.netflix.mediaclient",
            category = "OTT",
            workflows = mapOf(
                "play_title" to listOf("Open Netflix -> Tap Search -> Type title -> Tap 'Play'")
            ),
            uiLandmarks = listOf("Home", "New & Hot", "My Netflix", "Search", "Play")
        ),
        AppGuide(
            name = "Amazon Prime Video",
            aliases = listOf("prime video", "prime"),
            packageName = "com.amazon.avod.thirdpartyclient",
            category = "OTT",
            workflows = mapOf(
                "play_title" to listOf("Open Prime Video -> Tap 'Search' -> Type title -> Tap 'Watch now'")
            ),
            uiLandmarks = listOf("Home", "Prime", "Downloads", "Search", "Watch now")
        ),
        AppGuide(
            name = "Spotify",
            aliases = listOf("spotify"),
            packageName = "com.spotify.music",
            category = "Music",
            deepLinks = mapOf("search" to "spotify:search:{query}"),
            workflows = mapOf(
                "play_song" to listOf("Open Spotify -> Tap 'Search' -> Type song/artist -> Tap top result")
            ),
            uiLandmarks = listOf("Home", "Search", "Your Library", "Play", "Pause")
        ),
        AppGuide(
            name = "JioSaavn",
            aliases = listOf("jiosaavn", "saavn"),
            packageName = "com.jio.media.jiobeats",
            category = "Music",
            workflows = mapOf(
                "play_song" to listOf("Open JioSaavn -> Tap Search -> Type song -> Tap Play")
            ),
            uiLandmarks = listOf("Music", "Podcasts", "Search", "My Library", "Play")
        ),
        AppGuide(
            name = "IRCTC Rail Connect",
            aliases = listOf("irctc", "train ticket"),
            packageName = "cris.org.in.prs.ima",
            category = "Travel",
            workflows = mapOf(
                "search_trains" to listOf("Open IRCTC -> Tap 'Train' -> 'Book Ticket' -> Enter stations & date -> 'Search Trains'"),
                "check_pnr" to listOf("Tap 'Train' -> 'PNR Enquiry' -> Enter 10-digit PNR -> 'Search'")
            ),
            uiLandmarks = listOf("Train", "Book Ticket", "My Bookings", "PNR Enquiry")
        ),
        AppGuide(
            name = "Where is my Train",
            aliases = listOf("where is my train", "live train"),
            packageName = "com.whereismytrain.android",
            category = "Travel",
            workflows = mapOf(
                "check_live_status" to listOf("Open app -> Enter Train No./Name -> Tap train -> Read status")
            ),
            uiLandmarks = listOf("SPOT", "PNR", "TICKETS", "Find Trains")
        ),
        AppGuide(
            name = "MakeMyTrip",
            aliases = listOf("mmt", "makemytrip"),
            packageName = "com.makemytrip",
            category = "Travel",
            workflows = mapOf(
                "search_flight_or_hotel" to listOf("Open MMT -> Select Flights/Hotels -> Enter details -> Tap 'Search'")
            ),
            uiLandmarks = listOf("Flights", "Hotels", "Trains", "Buses", "Search")
        ),
        AppGuide(
            name = "redBus",
            aliases = listOf("redbus"),
            packageName = "in.redbus.android",
            category = "Travel",
            workflows = mapOf(
                "search_bus" to listOf("Open redBus -> Enter Source & Destination -> Pick Date -> 'Search Buses'")
            ),
            uiLandmarks = listOf("Bus Tickets", "Search Buses", "My Bookings")
        ),
        AppGuide(
            name = "BookMyShow",
            aliases = listOf("bms", "bookmyshow"),
            packageName = "com.bt.bms",
            category = "Entertainment",
            workflows = mapOf(
                "book_movie" to listOf("Open BMS -> Search movie -> Tap 'Book tickets'")
            ),
            uiLandmarks = listOf("Home", "Movies", "Events", "Profile", "Book tickets")
        ),
        AppGuide(
            name = "Gmail",
            aliases = listOf("gmail", "email", "mail"),
            packageName = "com.google.android.gm",
            category = "Productivity",
            workflows = mapOf(
                "send_email" to listOf("Open Gmail -> Tap 'Compose' -> Enter To, Subject, Body -> Tap 'Send'")
            ),
            uiLandmarks = listOf("Compose", "To", "Subject", "Compose email", "Send")
        ),
        AppGuide(
            name = "Google Chrome",
            aliases = listOf("chrome", "browser"),
            packageName = "com.android.chrome",
            category = "Browser",
            workflows = mapOf(
                "search_web" to listOf("Open Chrome -> Tap address bar -> Type query/URL -> Press Enter")
            ),
            uiLandmarks = listOf("Search or type URL", "New tab", "Downloads")
        ),
        AppGuide(
            name = "Google Drive",
            aliases = listOf("drive", "google drive"),
            packageName = "com.google.android.apps.docs",
            category = "Cloud",
            workflows = mapOf(
                "find_file" to listOf("Open Drive -> Tap 'Search in Drive' -> Type filename")
            ),
            uiLandmarks = listOf("Home", "Starred", "Shared", "Files")
        ),
        AppGuide(
            name = "Google Photos",
            aliases = listOf("photos", "gallery", "google photos"),
            packageName = "com.google.android.apps.photos",
            category = "Media",
            workflows = mapOf(
                "find_photo" to listOf("Open Photos -> Tap 'Search' -> Type object/person/place")
            ),
            uiLandmarks = listOf("Photos", "Memories", "Library", "Search")
        ),
        AppGuide(
            name = "Google Calendar",
            aliases = listOf("calendar"),
            packageName = "com.google.android.calendar",
            category = "Productivity",
            workflows = mapOf(
                "create_event" to listOf("Open Calendar -> Tap '+' -> Tap 'Event' -> Enter details -> 'Save'")
            ),
            uiLandmarks = listOf("Schedule", "Day", "Month", "Event", "Save")
        ),
        AppGuide(
            name = "Google Keep",
            aliases = listOf("keep", "notes"),
            packageName = "com.google.android.keep",
            category = "Notes",
            workflows = mapOf(
                "take_note" to listOf("Open Keep -> Tap '+' -> Enter Title & Note -> Navigate back to save")
            ),
            uiLandmarks = listOf("Search your notes", "Title", "Note")
        ),
        AppGuide(
            name = "DigiLocker",
            aliases = listOf("digilocker"),
            packageName = "com.digilocker.android",
            category = "Government",
            workflows = mapOf(
                "open_doc" to listOf("Open DigiLocker -> Unlock PIN -> Tap 'Issued' -> Select document")
            ),
            uiLandmarks = listOf("Home", "Search", "Issued", "Menu")
        ),
        AppGuide(
            name = "UMANG",
            aliases = listOf("umang"),
            packageName = "in.gov.umang.negd.g2c",
            category = "Government",
            workflows = mapOf(
                "check_epfo" to listOf("Open UMANG -> Search 'EPFO' -> Open 'View Passbook'")
            ),
            uiLandmarks = listOf("Home", "All Services", "Search")
        ),
        AppGuide(
            name = "MyJio",
            aliases = listOf("myjio", "jio"),
            packageName = "com.jio.myjio",
            category = "Telecom",
            workflows = mapOf(
                "check_data_balance" to listOf("Open MyJio -> Tap 'Mobile' tab -> Read remaining data")
            ),
            uiLandmarks = listOf("Home", "Mobile", "Fiber", "Recharge")
        ),
        AppGuide(
            name = "Airtel Thanks",
            aliases = listOf("airtel", "airtel thanks"),
            packageName = "com.myairtelapp",
            category = "Telecom",
            workflows = mapOf(
                "check_balance" to listOf("Open Airtel Thanks -> Tap 'Manage' -> Read data & validity")
            ),
            uiLandmarks = listOf("Manage", "Pay", "Shop", "Recharge")
        ),
        AppGuide(
            name = "Tata 1mg",
            aliases = listOf("1mg", "tata 1mg"),
            packageName = "com.aranoah.healthkart.plus",
            category = "Health",
            workflows = mapOf(
                "order_medicine" to listOf("Open Tata 1mg -> Search medicine -> Tap 'ADD' -> Cart")
            ),
            uiLandmarks = listOf("Home", "Lab Tests", "ADD", "Cart")
        ),
        AppGuide(
            name = "Android Settings",
            aliases = listOf("settings", "setting"),
            packageName = "com.android.settings",
            category = "System",
            workflows = mapOf(
                "toggle_wifi" to listOf("Open Settings -> 'Network & internet' -> 'Internet' -> Toggle Wi-Fi"),
                "toggle_bluetooth" to listOf("Open Settings -> 'Connected devices' -> Bluetooth"),
                "check_battery" to listOf("Open Settings -> 'Battery' -> Read percentage")
            ),
            uiLandmarks = listOf("Network & internet", "Connected devices", "Apps", "Battery")
        ),
        AppGuide(
            name = "Clock",
            aliases = listOf("clock", "alarm", "timer"),
            packageName = "com.google.android.deskclock",
            category = "System",
            workflows = mapOf(
                "set_alarm" to listOf("Open Clock -> 'Alarm' tab -> '+' -> Pick time -> 'OK'")
            ),
            uiLandmarks = listOf("Alarm", "Clock", "Timer", "Stopwatch", "OK")
        ),
        AppGuide(
            name = "Google Play Store",
            aliases = listOf("play store", "playstore"),
            packageName = "com.android.vending",
            category = "System",
            deepLinks = mapOf("app_page" to "market://details?id={package_name}"),
            workflows = mapOf(
                "install_app" to listOf("Open Play Store -> Tap 'Search' -> Type app name -> Tap 'Install'")
            ),
            uiLandmarks = listOf("Games", "Apps", "Search", "Install", "Update", "Open")
        )
    )

    private val byPackage: Map<String, AppGuide> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        HashMap<String, AppGuide>(apps.size * 2).apply {
            for (app in apps) {
                put(app.packageName.lowercase(Locale.ROOT), app)
            }
        }
    }

    private val byAlias: Map<String, AppGuide> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        HashMap<String, AppGuide>(apps.size * 4).apply {
            for (app in apps) {
                put(app.name.lowercase(Locale.ROOT), app)
                for (alias in app.aliases) {
                    put(alias.lowercase(Locale.ROOT), app)
                }
            }
        }
    }

    private val promptCache = ConcurrentHashMap<String, String>(apps.size)

    fun warmUp() {
        byPackage.size
        byAlias.size
        for (app in apps) {
            buildPromptContext(app.packageName)
        }
    }

    fun findApp(query: String): AppGuide? {
        val clean = query.trim().lowercase(Locale.ROOT)
        if (clean.isEmpty()) return null
        return byPackage[clean]
            ?: byAlias[clean]
            ?: apps.firstOrNull { app ->
                app.name.lowercase(Locale.ROOT).contains(clean) ||
                    app.aliases.any { clean.contains(it) || it.contains(clean) }
            }
    }

    fun detectAppFromCommand(command: String): AppGuide? {
        val lower = command.lowercase(Locale.ROOT)
        val words = lower.split(Regex("[^a-z0-9.+]+"))
        for (word in words) {
            if (word.length >= 2) {
                byAlias[word]?.let { return it }
            }
        }
        for ((alias, guide) in byAlias) {
            if (alias.contains(' ') && lower.contains(alias)) {
                return guide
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