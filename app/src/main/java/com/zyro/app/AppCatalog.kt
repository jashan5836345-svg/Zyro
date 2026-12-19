package com.zyro.app

import android.content.Intent
import android.net.Uri
import java.net.URLEncoder
import java.util.Locale

/**
 * AppCatalog.kt
 * One fast engine for 190+ popular apps (Snapchat, Telegram, Facebook, Netflix, Zomato, Uber, Gmail, Duolingo ...).
 * No AI call: it opens the app, taps tabs by their label, searches (deep link where the app has one, otherwise the
 * app's own search box) and does the simple reversible actions (like, follow, save, share, open comments).
 * The labels are from general knowledge of these apps, NOT from a recording, so a step that does not match what is
 * on the real screen just returns null and the normal flow (Agent) takes the job. YouTube, Instagram and WhatsApp
 * have their own recorded drivers and are not in this list.
 *
 * Never run here (null -> normal flow with its confirmations): paying, ordering, booking, buying, sending a message,
 * calling, posting, uploading, deleting, logging in, installing.
 */
object AppCatalog {

    private class App(
        val key: String,
        val aliases: List<String>,
        val pkgs: List<String>,
        val search: String,
        val tabs: Map<String, String>,
        val acts: Map<String, List<String>>
    )

    private val DEFAULT_ACTS = mapOf(
        "like" to listOf("Like"),
        "follow" to listOf("Follow"),
        "subscribe" to listOf("Subscribe"),
        "save" to listOf("Save"),
        "share" to listOf("Share"),
        "comment" to listOf("Comment")
    )

    private val BLOCK = setOf(
        "bhejo", "send", "भेजो", "भेज", "pay", "payment", "पेमेंट", "order", "buy", "book", "kharido", "खरीदो",
        "delete", "डिलीट", "call", "कॉल", "install", "uninstall", "upload", "अपलोड", "post", "likho", "likh",
        "लिखो", "लिख", "recharge", "transfer", "paise", "पैसे", "message", "msg", "मैसेज", "block", "ब्लॉक",
        "unfollow", "unsubscribe", "logout", "login", "signup", "cancel", "mangao", "मंगाओ", "mangwao", "मंगवाओ"
    )

    private val SEARCH_WORDS = setOf(
        "search", "find", "dhundo", "dhundh", "khojo", "khoj", "सर्च", "ढूंढो", "ढूँढो", "खोजो", "खोज"
    )

    private val FILLERS = setOf(
        "open", "kholo", "khol", "खोलो", "खोल", "dikhao", "dikha", "दिखाओ", "दिखा", "par", "pe", "me", "mein", "main",
        "ko", "ka", "ki", "ke", "for", "on", "in", "the", "app", "zyro", "please", "bhai", "kar", "karo", "do", "de",
        "to", "mujhe", "पर", "पे", "में", "को", "का", "की", "के", "ऐप", "भाई", "कर", "करो", "दो", "दे", "मुझे"
    )

    private val NORM = mapOf(
        "होम" to "home", "चैट" to "chat", "चैट्स" to "chats", "मैप" to "map", "स्टोरीज" to "stories",
        "सर्च" to "search", "नोटिफिकेशन" to "notifications", "नोटिफिकेशंस" to "notifications",
        "प्रोफाइल" to "profile", "मैसेजेस" to "messages", "कॉल्स" to "calls", "वीडियो" to "video",
        "रील्स" to "reels", "डाउनलोड्स" to "downloads", "डाउनलोड" to "downloads", "लाइब्रेरी" to "library",
        "ऑर्डर्स" to "orders", "अकाउंट" to "account", "मेनू" to "menu", "जॉब्स" to "jobs", "नेटवर्क" to "network",
        "फ्रेंड्स" to "friends", "कैमरा" to "camera", "सेटिंग्स" to "settings", "सेटिंग" to "settings",
        "विशलिस्ट" to "wishlist", "सेव्ड" to "saved", "इनबॉक्स" to "inbox", "कम्युनिटीज" to "communities"
    )

    private val ACT_WORDS = mapOf(
        "like" to "like", "likes" to "like", "लाइक" to "like", "follow" to "follow", "फॉलो" to "follow",
        "subscribe" to "subscribe", "सब्सक्राइब" to "subscribe", "save" to "save", "सेव" to "save",
        "share" to "share", "शेयर" to "share", "comment" to "comment", "comments" to "comment", "कमेंट" to "comment"
    )

    private val APPS: List<App> by lazy { parse(DATA) }

    private fun parse(data: String): List<App> {
        val out = ArrayList<App>()
        for (line in data.lines()) {
            val ln = line.trim()
            if (ln.isEmpty() || ln.startsWith("#")) continue
            val f = ln.split(";")
            if (f.size < 3) continue
            fun field(i: Int): String = if (i < f.size) f[i].trim() else ""
            val aliases = field(1).split(",").map { Local.strip(it.trim().lowercase(Locale.ROOT)) }.filter { it.isNotBlank() }
            val tabs = LinkedHashMap<String, String>()
            for (p in field(4).split(",")) {
                val kv = p.split("=")
                if (kv.size == 2 && kv[0].isNotBlank()) tabs[Local.strip(kv[0].trim().lowercase(Locale.ROOT))] = kv[1].trim()
            }
            val acts = LinkedHashMap<String, List<String>>()
            for (p in field(5).split(",")) {
                val a = p.trim()
                if (a.isEmpty()) continue
                val kv = a.split(":")
                val name = kv[0].trim()
                val labels = if (kv.size > 1) kv[1].split("|").map { it.trim() }.filter { it.isNotEmpty() }
                else (DEFAULT_ACTS[name] ?: emptyList())
                if (labels.isNotEmpty()) acts[name] = labels
            }
            val pkgs = field(2).split(",").map { it.trim() }.filter { it.isNotEmpty() }
            out.add(App(field(0), aliases, pkgs, field(3), tabs, acts))
        }
        return out
    }

    private fun pause(ms: Long) {
        try { Thread.sleep(ms) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
    }

    private fun screen(h: Hands): String = try { h.readScreen() } catch (_: Exception) { "" }
    private fun clicked(r: String) = r.startsWith("Clicked") || r.startsWith("Tapped")
    private fun seen(s: String, vararg w: String) = w.any { s.contains(it, ignoreCase = true) }

    private fun tapAny(h: Hands, vararg labels: String): Boolean {
        for (l in labels) {
            val t0 = android.os.SystemClock.uptimeMillis()
            if (clicked(h.click(l))) {
                Settle.after(t0)
                return true
            }
        }
        return false
    }

    private fun installedPkg(h: Hands, ap: App): String? = ap.pkgs.firstOrNull { p ->
        try { h.appContext.packageManager.getLaunchIntentForPackage(p) != null } catch (_: Exception) { false }
    }

    private fun isFront(s: String, ap: App) = ap.pkgs.any { s.startsWith("App: $it") }

    /** Makes sure the app is on screen (opens it when it is not) and returns the screen text, or null. */
    private fun ensure(h: Hands, ap: App): String? {
        var s = screen(h)
        if (isFront(s, ap)) return s
        val pkg = installedPkg(h, ap)
        val opened = if (pkg != null) {
            try {
                val li = h.appContext.packageManager.getLaunchIntentForPackage(pkg)
                if (li != null) { h.openActivity(li); true } else false
            } catch (_: Exception) { false }
        } else {
            h.openApp(ap.key).startsWith("Opened")
        }
        if (!opened) return null
        if (pkg != null) Settle.foreground(h, *ap.pkgs.toTypedArray()) else Settle.foreground(h)
        s = screen(h)
        return s
    }

    private fun display(ap: App) = ap.key.replaceFirstChar { it.uppercase() }

    fun tryHandle(h: Hands, raw: String): String? {
        val t = Local.strip(raw.lowercase(Locale.ROOT)).replace(Regex("[।,?!.]+"), " ").trim()
        if (t.isEmpty() || t.length > 90) return null
        val tok = t.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tok.size > 10 || tok.any { it in BLOCK }) return null
        val norm = tok.map { NORM[it] ?: it }
        val padded = " " + tok.joinToString(" ") + " "

        var found: App? = null
        var aliasHit = ""
        for (a in APPS) {
            for (al in a.aliases) {
                if (al.length > aliasHit.length && padded.contains(" $al ")) {
                    found = a
                    aliasHit = al
                }
            }
        }
        val ap = found
        val actKey = norm.firstNotNullOfOrNull { ACT_WORDS[it] }

        if (ap != null) {
            val aliasToks = aliasHit.split(" ").toSet()
            val wantsSearch = tok.any { it in SEARCH_WORDS }
            val q = tok.filter { it !in aliasToks && it !in SEARCH_WORDS && it !in FILLERS }.joinToString(" ")
            if (wantsSearch && q.isNotBlank()) return doSearch(h, ap, q)

            val tabKey = norm.firstOrNull { it in ap.tabs && it !in aliasToks }
            if (tabKey != null && actKey == null) {
                val label = ap.tabs[tabKey] ?: return null
                ensure(h, ap) ?: return null
                return if (tapAny(h, label)) "${display(ap)} में $label खोल दिया।" else null
            }
            if (actKey != null && ap.acts.containsKey(actKey)) return doAct(h, ap, actKey)
            return null
        }

        // no app named: an action on the app that is on screen right now
        if (actKey == null || tok.size > 6) return null
        val s = screen(h)
        val pkg = Regex("^App: ([\\w.]+)").find(s)?.groupValues?.get(1) ?: return null
        val cur = APPS.firstOrNull { it.pkgs.contains(pkg) } ?: return null
        if (!cur.acts.containsKey(actKey)) return null
        return doAct(h, cur, actKey, s)
    }

    private fun doSearch(h: Hands, ap: App, q: String): String? {
        if (ap.search.startsWith("http")) {
            val pkg = installedPkg(h, ap)
            if (pkg != null) {
                try {
                    val url = ap.search.replace("{q}", URLEncoder.encode(q, "UTF-8"))
                    val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(pkg)
                    if (i.resolveActivity(h.appContext.packageManager) != null) {
                        h.openActivity(i)
                        return "${display(ap)} पर $q ढूँढ दिया।"
                    }
                } catch (_: Exception) {
                }
            }
        }
        ensure(h, ap) ?: return null
        val label = if (ap.search.startsWith("label:")) ap.search.removePrefix("label:") else "Search"
        tapAny(h, label, "Search")
        pause(200)
        var r = h.typeText(q)
        if (!r.startsWith("Typed")) {
            tapAny(h, "Search")
            pause(200)
            r = h.typeText(q)
        }
        if (!r.startsWith("Typed")) return null
        pause(150)
        val sent = h.press("enter").startsWith("Pressed")
        if (sent) Settle.quick(900)
        return if (sent) "${display(ap)} में $q सर्च कर दिया।" else "${display(ap)} में $q टाइप कर दिया।"
    }

    private fun doAct(h: Hands, ap: App, act: String, known: String? = null): String? {
        val s = known ?: (ensure(h, ap) ?: return null)
        val labels = ap.acts[act] ?: return null
        if (act == "like" && seen(s, "Unlike", "Remove like", "Liked")) return "ये पहले से लाइक है।"
        if (act == "follow" && seen(s, "Following", "Requested")) return "आप पहले से फॉलो करते हैं।"
        if (act == "save" && seen(s, "Unsave", "Remove from saved")) return "ये पहले से सेव है।"
        if (!tapAny(h, *labels.toTypedArray())) return null
        return when (act) {
            "like" -> "लाइक कर दिया।"
            "follow" -> "फॉलो कर दिया।"
            "subscribe" -> "सब्सक्राइब कर दिया।"
            "save" -> "सेव कर दिया।"
            "share" -> "शेयर मेन्यू खुल गया।"
            else -> "कमेंट्स खोल दिए।"
        }
    }

    private val DATA = """
snapchat;snapchat,snap chat,snap,स्नैपचैट,स्नैप;com.snapchat.android;;chat=Chat,camera=Camera,map=Map,stories=Stories,spotlight=Spotlight;
telegram;telegram,टेलीग्राम,टेलिग्राम;org.telegram.messenger,org.telegram.messenger.web;;chats=Chats,contacts=Contacts,calls=Calls,settings=Settings;
facebook;facebook,fb,फेसबुक;com.facebook.katana;https://www.facebook.com/search/top/?q={q};home=Home,friends=Friends,video=Video,reels=Reels,marketplace=Marketplace,notifications=Notifications,menu=Menu;like,comment,share
messenger;messenger,fb messenger,मैसेंजर;com.facebook.orca;;chats=Chats,calls=Calls,people=People,stories=Stories;
twitter;twitter,x app,ट्विटर,एक्स ऐप;com.twitter.android;https://x.com/search?q={q};home=Home,search=Search,notifications=Notifications,messages=Messages,communities=Communities;like,share
linkedin;linkedin,linked in,लिंक्डइन;com.linkedin.android;https://www.linkedin.com/search/results/all/?keywords={q};home=Home,network=My Network,jobs=Jobs,notifications=Notifications;like,comment,share,follow
pinterest;pinterest,पिंटरेस्ट;com.pinterest;https://www.pinterest.com/search/pins/?q={q};home=Home,search=Search,inbox=Inbox,saved=Saved;save,share
reddit;reddit,रेडिट;com.reddit.frontpage;https://www.reddit.com/search/?q={q};home=Home,communities=Communities,inbox=Inbox,chat=Chat;like:Upvote,save,share
threads;threads app,threads,थ्रेड्स;com.instagram.barcelona;;home=Home,search=Search,activity=Activity,profile=Profile;like,share
discord;discord,डिस्कॉर्ड;com.discord;;home=Home,notifications=Notifications,you=You;
signal;signal app,सिग्नल ऐप;org.thoughtcrime.securesms;;;
skype;skype,स्काइप;com.skype.raider;;chats=Chats,calls=Calls,contacts=Contacts;
zoom;zoom,ज़ूम,जूम;us.zoom.videomeetings;;meetings=Meetings,contacts=Contacts,settings=Settings;
teams;microsoft teams,ms teams,teams app,टीम्स;com.microsoft.teams;;activity=Activity,chat=Chat,teams=Teams,calendar=Calendar,calls=Calls;
slack;slack,स्लैक;com.Slack;;home=Home,dms=DMs,activity=Activity,you=You;
quora;quora,कोरा;com.quora.android;https://www.quora.com/search?q={q};home=Home,following=Following,notifications=Notifications;like:Upvote,share
sharechat;sharechat,share chat,शेयरचैट;in.mohalla.sharechat;;;like,comment,share,follow
moj;moj app,moj,मोज;in.mohalla.video;;;like,comment,share,follow
josh;josh app,josh,जोश ऐप;com.eterno.shortvideos;;;like,comment,share,follow
tumblr;tumblr,टंबलर;com.tumblr;;;like,share
viber;viber,वाइबर;com.viber.voip;;;
imo;imo app,imo,इमो;com.imo.android.imoim;;;
googlechat;google chat,गूगल चैट;com.google.android.apps.dynamite;;;
bitmoji;bitmoji,बिटमोजी;com.bitstrips.imoji;;;
truecaller;truecaller,ट्रूकॉलर;com.truecaller;;;
clubhouse;clubhouse,क्लबहाउस;com.clubhouse.app;;;
koo;koo app,कू ऐप;com.koo.app;;;
netflix;netflix,नेटफ्लिक्स;com.netflix.mediaclient;https://www.netflix.com/search?q={q};home=Home,games=Games,hot=New & Hot,downloads=Downloads,search=Search;
primevideo;prime video,amazon prime,प्राइम वीडियो;com.amazon.avod.thirdpartyclient;;home=Home,downloads=Downloads,search=Find;
hotstar;hotstar,jiohotstar,jio hotstar,हॉटस्टार,जियोहॉटस्टार;in.startv.hotstar,in.startv.hotstar.dplus;;home=Home,search=Search,downloads=Downloads;
jiocinema;jiocinema,jio cinema,जियोसिनेमा;com.jio.media.ondemand;;home=Home,search=Search;
sonyliv;sonyliv,sony liv,सोनीलिव;com.sonyliv;;home=Home,search=Search;
zee5;zee5,zee 5,ज़ी फाइव,ज़ी5;com.graymatrix.did;;home=Home,search=Search;
mxplayer;mx player,mxplayer,एमएक्स प्लेयर;com.mxtech.videoplayer.ad;;;
vlc;vlc,वीएलसी;org.videolan.vlc;;;
youtubemusic;youtube music,yt music,यूट्यूब म्यूजिक;com.google.android.apps.youtube.music;;home=Home,samples=Samples,explore=Explore,library=Library;like
jiosaavn;jiosaavn,jio saavn,saavn,सावन,जियोसावन;com.jio.media.jiobeats;;home=Home,search=Search;
wynk;wynk music,wynk,विंक;com.bsbportal.music;;;
amazonmusic;amazon music,अमेज़न म्यूजिक;com.amazon.mp3;;home=Home,find=Find,library=Library;
audible;audible,ऑडिबल;com.audible.application;;;
kindle;kindle,किंडल;com.amazon.kindle;;home=Home,library=Library;
pocketfm;pocket fm,pocketfm,पॉकेट एफएम;com.radio.pocketfm;;;
kukufm;kuku fm,kukufm,कुकू एफएम;com.vlv.aravali;;;
wattpad;wattpad,वाटपैड;wp.wattpad;;;
shazam;shazam,शज़ाम,शाज़ाम;com.shazam.android;;;
twitch;twitch,ट्विच;tv.twitch.android.app;;;
voot;voot,वूट;com.tv.v18.viola;;;
aha;aha video,आहा वीडियो;ahaflix.tv;;;
sunnxt;sun nxt,sunnxt,सन नेक्स्ट;com.suntv.sunnxt;;;
hoichoi;hoichoi,होइचोई;com.viewlift.hoichoi;;;
altbalaji;altbalaji,alt balaji,ऑल्ट बालाजी;com.balaji.alt;;;
crunchyroll;crunchyroll,क्रंचीरोल;com.crunchyroll.crunchyroid;;;
jiotv;jiotv,jio tv,जियो टीवी;com.jio.jioplay.tv;;;
airtelxstream;airtel xstream,xstream,एयरटेल एक्सस्ट्रीम;tv.accedo.airtel.wynk;;;
hungama;hungama music,हंगामा;com.hungama.myplay.activity;;;
resso;resso,रेसो;com.moonvideo.android.resso;;;
myntra;myntra,मिंत्रा;com.myntra.android;;home=Home,categories=Categories,wishlist=Wishlist,profile=Profile;
meesho;meesho,मीशो;com.meesho.supply;;home=Home,categories=Categories,orders=Orders,account=Account;
ajio;ajio,अजियो;com.ril.ajio;;;
nykaa;nykaa,नायका;com.fsn.nykaa;;;
snapdeal;snapdeal,स्नैपडील;com.snapdeal.main;;;
jiomart;jiomart,jio mart,जियोमार्ट;com.jpl.jiomart;;;
bigbasket;bigbasket,big basket,बिगबास्केट;com.bigbasket.mobileapp;;;
blinkit;blinkit,ब्लिंकिट,grofers;com.grofers.customersapp;;;
zepto;zepto,ज़ेप्टो,जेप्टो;com.zeptoconsumerapp;;;
zomato;zomato,ज़ोमैटो,जोमैटो;com.application.zomato;;;
swiggy;swiggy,स्विगी;in.swiggy.android;;;
dominos;dominos,domino's,डोमिनोज;com.Dominos;;;
mcdonalds;mcdonalds,mcdonald's,मैकडॉनल्ड्स;com.mcdonalds.mobileapp;;;
kfc;kfc,केएफसी;com.yum.kfc.in;;;
pizzahut;pizza hut,पिज़्ज़ा हट;com.pizzahutin.app;;;
lenskart;lenskart,लेंसकार्ट;com.lenskart.app;;;
firstcry;firstcry,first cry,फर्स्टक्राई;com.firstcry.android;;;
cred;cred app,क्रेड;com.dreamplug.androidapp;;;
olx;olx,ओएलएक्स;com.olx.southasia;;;
tataneu;tata neu,टाटा न्यू;com.tatadigital.tcp;;;
shopsy;shopsy,शॉप्सी;com.flipkart.shopsy;;;
croma;croma,क्रोमा;com.croma.cromaapp;;;
decathlon;decathlon,डिकैथलॉन;com.decathlon.app;;;
ikea;ikea,आइकिया;com.ikea.inter.android;;;
hm;h and m,h&m;com.hm.goe;;;
magicpin;magicpin,मैजिकपिन;com.magicpin;;;
bookmyshow;bookmyshow,book my show,बुकमाईशो;com.bt.bms;;;
eatsure;eatsure,ईटश्योर;com.eatsure.app;;;
dunzo;dunzo,डंज़ो;com.dunzo.user;;;
pepperfry;pepperfry,पेपरफ्राई;com.pepperfry.android;;;
urbancompany;urban company,अर्बन कंपनी;com.urbanclap.urbanclap;;;
tatacliq;tata cliq,टाटा क्लिक;com.tul.tatacliq;;;
reliancedigital;reliance digital,रिलायंस डिजिटल;com.ril.reliancedigital;;;
amazonbusiness;amazon business;in.amazon.mShop.business;;;
zivame;zivame,ज़िवामे;com.zivame.android;;;
pharmeasyshop;pharmeasy,फार्मईज़ी,फार्मईजी;com.phonegap.rxpal;;;
uber;uber,उबर;com.ubercab;;;
ola;ola cabs,ola app,ओला;com.olacabs.customer;;;
rapido;rapido,रैपिडो;com.rapido.passenger;;;
irctc;irctc,rail connect,आईआरसीटीसी;cris.org.in.prs.ima;;;
makemytrip;makemytrip,make my trip,mmt,मेकमाईट्रिप;com.makemytrip;;;
goibibo;goibibo,गोइबिबो;com.goibibo;;;
ixigo;ixigo,इक्सिगो;com.ixigo.train.ixitrain;;;
redbus;redbus,red bus,रेडबस;in.redbus.android;;;
cleartrip;cleartrip,क्लियरट्रिप;com.cleartrip.android;;;
airbnb;airbnb,एयरबीएनबी;com.airbnb.android;;;
booking;booking com,booking app,बुकिंग डॉट कॉम;com.booking;;;
waze;waze,वेज़;com.waze;;;
indigo;indigo app,इंडिगो ऐप;in.goindigo.android;;;
yatra;yatra,यात्रा ऐप;com.yatra.base;;;
easemytrip;easemytrip,ease my trip,ईज़माईट्रिप;com.easemytrip.android;;;
oyo;oyo,ओयो;com.oyo.consumer;;;
mparivahan;mparivahan,एमपरिवहन;com.nic.mparivahan;;;
fastag;fastag,फास्टैग;com.netc.fastag;;;
gmail;gmail,जीमेल;com.google.android.gm;label:Search in mail;mail=Mail,meet=Meet;
drive;google drive,गूगल ड्राइव;com.google.android.apps.docs;label:Search in Drive;home=Home,starred=Starred,shared=Shared,files=Files;
photos;google photos,गूगल फोटोज;com.google.android.apps.photos;;photos=Photos,search=Search,sharing=Sharing,library=Library;
calendar;google calendar,गूगल कैलेंडर;com.google.android.calendar;;;
meet;google meet,गूगल मीट;com.google.android.apps.meet;;;
docs;google docs,गूगल डॉक्स;com.google.android.apps.docs.editors.docs;;;
sheets;google sheets,गूगल शीट्स;com.google.android.apps.docs.editors.sheets;;;
slides;google slides,गूगल स्लाइड्स;com.google.android.apps.docs.editors.slides;;;
keep;google keep,गूगल कीप;com.google.android.keep;;;
translate;google translate,गूगल ट्रांसलेट;com.google.android.apps.translate;;;
classroom;google classroom,गूगल क्लासरूम;com.google.android.apps.classroom;;;
googlenews;google news,गूगल न्यूज़;com.google.android.apps.magazines;;;
googlefit;google fit,गूगल फिट;com.google.android.apps.fitness;;;
filesgoogle;files by google,फाइल्स बाय गूगल;com.google.android.apps.nbu.files;;;
outlook;outlook,आउटलुक;com.microsoft.office.outlook;;mail=Mail,calendar=Calendar;
onedrive;onedrive,one drive,वनड्राइव;com.microsoft.skydrive;;;
word;microsoft word,ms word,माइक्रोसॉफ्ट वर्ड;com.microsoft.office.word;;;
excel;microsoft excel,ms excel,माइक्रोसॉफ्ट एक्सेल;com.microsoft.office.excel;;;
powerpoint;microsoft powerpoint,ms powerpoint;com.microsoft.office.powerpoint;;;
notion;notion,नोशन;notion.id;;;
evernote;evernote,एवरनोट;com.evernote;;;
todoist;todoist,टोडोइस्ट;com.todoist;;;
trello;trello,ट्रेलो;com.trello;;;
canva;canva,कैनवा;com.canva.editor;;;
acrobat;adobe acrobat,acrobat,एडोबी एक्रोबैट;com.adobe.reader;;;
camscanner;camscanner,cam scanner,कैमस्कैनर;com.intsig.camscanner;;;
wps;wps office,wps,डब्ल्यूपीएस;cn.wps.moffice_eng;;;
dropbox;dropbox,ड्रॉपबॉक्स;com.dropbox.android;;;
zohomail;zoho mail,ज़ोहो मेल;com.zoho.mail;;;
authenticator;google authenticator,गूगल ऑथेंटिकेटर;com.google.android.apps.authenticator2;;;
capcut;capcut,cap cut,कैपकट;com.lemon.lvoverseas;;;
inshot;inshot,in shot,इनशॉट;com.camerasideas.instashot;;;
picsart;picsart,pics art,पिक्सआर्ट;com.picsart.studio;;;
snapseed;snapseed,स्नैपसीड;com.niksoftware.snapseed;;;
lightroom;lightroom,लाइटरूम;com.adobe.lrmobile;;;
kinemaster;kinemaster,किनेमास्टर;com.nexstreaming.app.kinemasterfree;;;
vn;vn editor,vn video editor,वीएन एडिटर;com.xt.vn;;;
alightmotion;alight motion,एलाइट मोशन;com.alightcreative.motion;;;
remini;remini,रेमिनी;com.bigwinepot.nwdn.international;;;
duolingo;duolingo,duo lingo,ड्यूओलिंगो;com.duolingo;;learn=Learn,profile=Profile;
byjus;byjus,byju's,बायजूस;com.byjus.thelearningapp;;;
unacademy;unacademy,अनएकेडमी;com.unacademyapp;;;
physicswallah;physics wallah,physicswallah,फिजिक्स वाला;xyz.penpencil.physicswala;;;
khanacademy;khan academy,खान एकेडमी;org.khanacademy.android;;;
coursera;coursera,कोर्सेरा;org.coursera.android;;;
udemy;udemy,उडेमी;com.udemy.android;;;
quizlet;quizlet,क्विज़लेट;com.quizlet.quizletandroid;;;
photomath;photomath,फोटोमैथ;com.microblink.photomath;;;
testbook;testbook,टेस्टबुक;com.testbook.tbapp;;;
doubtnut;doubtnut,डाउटनट;com.doubtnutapp;;;
brainly;brainly,ब्रेनली;co.brainly;;;
vedantu;vedantu,वेदांतु;com.vedantu.app;;;
adda247;adda247,अड्डा247;com.adda247.app;;;
babbel;babbel,बैबेल;com.babbel.mobile.android.en;;;
healthifyme;healthifyme,हेल्दीफाईमी;com.healthifyme.basic;;;
cultfit;cult fit,cultfit,कल्ट फिट;com.curefit.curefit;;;
practo;practo,प्रैक्टो;com.practo.fabric;;;
tata1mg;tata 1mg,1mg,वनएमजी;com.aranoah.healthkart.plus;;;
apollo;apollo 24 7,apollo pharmacy,अपोलो;com.apollo.patientapp;;;
samsunghealth;samsung health,सैमसंग हेल्थ;com.sec.android.app.shealth;;;
strava;strava,स्ट्रावा;com.strava;;;
fitbit;fitbit,फिटबिट;com.fitbit.FitbitMobile;;;
mifitness;mi fitness,मी फिटनेस;com.xiaomi.wearable;;;
flo;flo app,फ्लो ऐप;org.iggymedia.periodtracker;;;
inshorts;inshorts,इनशॉर्ट्स;com.nis.app;;;
dailyhunt;dailyhunt,daily hunt,डेलीहंट;com.eterno;;;
toi;times of india,टाइम्स ऑफ इंडिया;com.toi.reader.activities;;;
aajtak;aaj tak,आज तक;in.AajTak.headlines;;;
ndtv;ndtv,एनडीटीवी;com.july.ndtv;;;
cricbuzz;cricbuzz,क्रिकबज़;com.cricbuzz.android;;;
cricinfo;espncricinfo,cricinfo,क्रिकइन्फो;com.july.cricinfo;;;
thehindu;the hindu,द हिंदू;com.mobstac.thehindu;;;
bbcnews;bbc news,बीबीसी न्यूज़;bbc.mobile.news.ww;;;
sofascore;sofascore,सोफास्कोर;com.sofascore.results;;;
hindustantimes;hindustan times,हिंदुस्तान टाइम्स;com.hindustantimes.android;;;
abpnews;abp news,एबीपी न्यूज़;com.abp.news;;;
digilocker;digilocker,डिजिलॉकर;com.digilocker.android;;;
maadhaar;maadhaar,m aadhaar,एमआधार;in.gov.uidai.mAadhaarPlus;;;
umang;umang,उमंग;in.gov.umang.negd.g2c;;;
aarogyasetu;aarogya setu,आरोग्य सेतु;nic.goi.aarogyasetu;;;
myjio;myjio,my jio,माईजियो;com.jio.myjio;;;
airtel;airtel thanks,airtel app,एयरटेल थैंक्स;com.myairtelapp;;;
vi;vi app,vodafone idea,वीआई ऐप;com.mventus.selfcare.activity;;;
speedtest;speedtest,speed test,स्पीडटेस्ट;org.zwanoo.android.speedtest;;;
xender;xender,ज़ेंडर;cn.xender;;;
voterhelpline;voter helpline,वोटर हेल्पलाइन;com.eci.citizen;;;
tataplay;tata play,टाटा प्ले;com.tatasky.binge;;;
"""
}
