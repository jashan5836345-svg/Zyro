package com.zyro.app

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import java.util.Locale

/**
 * Opens things straight through Android's own commands: no button hunting, no AI, so it takes about a second.
 *   Settings pages (date, language, keyboard, NFC, storage, security, privacy, Do Not Disturb, VPN, data usage, sync, accounts, cast,
 *   developer options, all apps, default apps ...), the info / notification / uninstall page of any installed app by its name,
 *   a new-contact form or a mail with the details already filled in, selfie and video camera, the alarm and timer lists,
 *   Downloads, the voice recorder, a website, and the default Gallery, Music, Calculator, Calendar, Contacts, Email, Browser,
 *   Messages and Maps apps. Saving, sending, recording and deleting are always left to the user.
 * Anything it does not understand returns null, so the normal agent takes over.
 */
object IntentPack {

    private class Page(val keys: List<String>, val say: String, val action: String)

    private val PAGES = listOf(
        Page(listOf("date and time", "date time", "time zone", "तारीख और समय", "समय सेटिंग"), "तारीख और समय की सेटिंग खोल दी।", "android.settings.DATE_SETTINGS"),
        Page(listOf("language", "भाषा", "लैंग्वेज"), "भाषा की सेटिंग खोल दी।", "android.settings.LOCALE_SETTINGS"),
        Page(listOf("keyboard", "कीबोर्ड", "input method"), "कीबोर्ड की सेटिंग खोल दी।", "android.settings.INPUT_METHOD_SETTINGS"),
        Page(listOf("nfc", "एनएफसी"), "NFC की सेटिंग खोल दी।", "android.settings.NFC_SETTINGS"),
        Page(listOf("about phone", "device info", "model number", "android version", "फोन के बारे"), "फोन की जानकारी वाला पेज खोल दिया।", "android.settings.DEVICE_INFO_SETTINGS"),
        Page(listOf("storage", "स्टोरेज"), "स्टोरेज का पेज खोल दिया।", "android.settings.INTERNAL_STORAGE_SETTINGS"),
        Page(listOf("security", "सिक्योरिटी", "screen lock", "unknown sources"), "सिक्योरिटी की सेटिंग खोल दी। यहाँ कुछ भी बदलना तुम्हारा काम है।", "android.settings.SECURITY_SETTINGS"),
        Page(listOf("privacy", "प्राइवेसी"), "प्राइवेसी की सेटिंग खोल दी।", "android.settings.PRIVACY_SETTINGS"),
        Page(listOf("do not disturb", "dnd", "डू नॉट डिस्टर्ब"), "डू नॉट डिस्टर्ब की सेटिंग खोल दी।", "android.settings.ZEN_MODE_PRIORITY_SETTINGS"),
        Page(listOf("vpn", "वीपीएन"), "VPN की सेटिंग खोल दी।", "android.settings.VPN_SETTINGS"),
        Page(listOf("data usage", "mobile data usage", "डेटा यूसेज", "net kitna", "internet kharch"), "डेटा इस्तेमाल का पेज खोल दिया।", "android.settings.DATA_USAGE_SETTINGS"),
        Page(listOf("sync", "सिंक"), "सिंक की सेटिंग खोल दी।", "android.settings.SYNC_SETTINGS"),
        Page(listOf("add account", "account jodo", "अकाउंट जोड़ो"), "अकाउंट जोड़ने का पेज खोल दिया।", "android.settings.ADD_ACCOUNT_SETTINGS"),
        Page(listOf("cast", "screen cast", "screen mirroring", "मिररिंग"), "कास्ट की सेटिंग खोल दी।", "android.settings.CAST_SETTINGS"),
        Page(listOf("developer options", "developer", "डेवलपर"), "डेवलपर ऑप्शन खोल दिए।", "android.settings.APPLICATION_DEVELOPMENT_SETTINGS"),
        Page(listOf("all apps", "app list", "app manager", "apps manager", "सारे ऐप"), "सारे ऐप की सूची खोल दी।", "android.settings.MANAGE_ALL_APPLICATIONS_SETTINGS"),
        Page(listOf("default apps", "default app", "डिफ़ॉल्ट ऐप", "डिफॉल्ट ऐप"), "डिफ़ॉल्ट ऐप की सेटिंग खोल दी।", "android.settings.MANAGE_DEFAULT_APPS_SETTINGS"),
        Page(listOf("usage access", "usage stats"), "यूसेज एक्सेस का पेज खोल दिया।", "android.settings.USAGE_ACCESS_SETTINGS"),
        Page(listOf("default launcher", "home screen settings", "launcher badlo"), "होम स्क्रीन की सेटिंग खोल दी।", "android.settings.HOME_SETTINGS"),
        Page(listOf("voice input", "आवाज़ इनपुट"), "वॉइस इनपुट की सेटिंग खोल दी।", "android.settings.VOICE_INPUT_SETTINGS"),
        Page(listOf("print", "प्रिंट"), "प्रिंट की सेटिंग खोल दी।", "android.settings.PRINT_SETTINGS"),
        Page(listOf("apn"), "APN की सेटिंग खोल दी।", "android.settings.APN_SETTINGS"),
        Page(listOf("sim", "network operator", "mobile network", "नेटवर्क ऑपरेटर"), "मोबाइल नेटवर्क की सेटिंग खोल दी।", "android.settings.NETWORK_OPERATOR_SETTINGS"),
        Page(listOf("roaming", "रोमिंग"), "रोमिंग की सेटिंग खोल दी।", "android.settings.DATA_ROAMING_SETTINGS"),
        Page(listOf("captions", "subtitle settings"), "कैप्शन की सेटिंग खोल दी।", "android.settings.CAPTIONING_SETTINGS"),
        Page(listOf("screen saver", "daydream"), "स्क्रीन सेवर की सेटिंग खोल दी।", "android.settings.DREAM_SETTINGS"),
        Page(listOf("notification access", "notification policy"), "नोटिफिकेशन एक्सेस का पेज खोल दिया।", "android.settings.NOTIFICATION_POLICY_ACCESS_SETTINGS")
    )

    private val CATS: List<Pair<List<String>, String>> = listOf(
        listOf("gallery", "albums", "album", "गैलरी", "photos") to Intent.CATEGORY_APP_GALLERY,
        listOf("music", "म्यूज़िक", "gaana") to Intent.CATEGORY_APP_MUSIC,
        listOf("calculator", "कैलकुलेटर") to Intent.CATEGORY_APP_CALCULATOR,
        listOf("calendar", "कैलेंडर") to Intent.CATEGORY_APP_CALENDAR,
        listOf("contacts", "कॉन्टैक्ट", "contact list") to Intent.CATEGORY_APP_CONTACTS,
        listOf("email app", "mail app", "ईमेल ऐप") to Intent.CATEGORY_APP_EMAIL,
        listOf("browser", "ब्राउज़र") to Intent.CATEGORY_APP_BROWSER,
        listOf("messages", "sms app", "message app", "मैसेज ऐप") to Intent.CATEGORY_APP_MESSAGING,
        listOf("maps", "मैप्स") to Intent.CATEGORY_APP_MAPS
    )

    private val NAME_NOISE = setOf(
        "ka", "ki", "ke", "number", "no", "save", "karo", "kar", "do", "contact", "add", "banao", "jodo", "naya", "naam", "se", "ye", "ko", "phone",
        "mobile", "zyro", "hey", "ek", "mera", "meri", "नंबर", "सेव", "करो", "का", "की", "के", "में", "नाम", "कॉन्टैक्ट", "बनाओ", "जोड़ो", "ज़ायरो"
    )

    /** True when the key is in the text as a whole word (or the start of a long word); Hindi keys match anywhere. */
    private fun hit(t: String, k: String): Boolean {
        if (k.isEmpty()) return false
        if (k.any { it.code > 127 }) return t.contains(k)
        var i = t.indexOf(k)
        while (i >= 0) {
            val before = i == 0 || !t[i - 1].isLetterOrDigit()
            val end = i + k.length
            val after = end >= t.length || !t[end].isLetterOrDigit()
            if (before && (after || k.length >= 6)) return true
            i = t.indexOf(k, i + 1)
        }
        return false
    }

    private fun start(hands: Hands, i: Intent): Boolean =
        try {
            hands.openActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: Exception) {
            false
        }

    private fun launchables(ctx: Context): List<Pair<String, String>> = try {
        val pm = ctx.packageManager
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
    } catch (_: Exception) {
        emptyList()
    }

    /** The installed app whose name appears in the sentence (the longest name wins). */
    private fun appsIn(ctx: Context, low: String): List<Pair<String, String>> =
        launchables(ctx)
            .filter { it.first.length >= 3 && hit(low, it.first.lowercase(Locale.ROOT)) }
            .sortedByDescending { it.first.length }

    private fun appIn(ctx: Context, low: String): Pair<String, String>? = appsIn(ctx, low).firstOrNull()

    private fun isSystem(ctx: Context, pkg: String): Boolean =
        try {
            @Suppress("DEPRECATION")
            (ctx.packageManager.getApplicationInfo(pkg, 0).flags and ApplicationInfo.FLAG_SYSTEM) != 0
        } catch (_: Exception) {
            false
        }

    fun handle(ctx: Context, hands: Hands, t: String, raw: String): String? {
        val low = raw.lowercase(Locale.ROOT)
        fun has(vararg w: String) = w.any { hit(t, Local.strip(it)) || hit(low, it) }
        val verb = has("kholo", "khol", "open", "dikhao", "dikha", "dekho", "jao", "खोलो", "खोल", "दिखाओ", "दिखा", "देखो", "जाओ", "setting", "settings", "सेटिंग")
        val toggle = has("on", "off", "band", "chalu", "enable", "disable", "बंद", "चालू")
        val short = low.split(Regex("\\s+")).size <= 6

        // 1) an installed app by its name: info and permissions, notifications, uninstall
        val app = appIn(ctx, low)
        if (app != null) {
            val pkg = app.second
            if (has("uninstall", "अनइंस्टॉल", "app hatao", "ऐप हटाओ")) {
                val target = appsIn(ctx, low).firstOrNull { it.second != ctx.packageName && !isSystem(ctx, it.second) }
                    ?: return if (pkg == ctx.packageName) "मैं खुद को हटा नहीं सकता।" else "${app.first} फोन की अपनी ऐप है, उसे हटाया नहीं जा सकता।"
                return if (start(hands, Intent(Intent.ACTION_DELETE, Uri.parse("package:${target.second}")))) {
                    "${target.first} हटाने का पेज खोल दिया। Android पूछेगा, OK तुम दबाना।"
                } else null
            }
            if (has("notification settings", "notifications band", "notification band", "नोटिफिकेशन सेटिंग")) {
                val i = Intent("android.settings.APP_NOTIFICATION_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE", pkg)
                return if (start(hands, i)) "${app.first} की नोटिफिकेशन सेटिंग खोल दी। यहाँ से तुम चाहो तो बंद कर सकते हो।" else null
            }
            if (has("app info", "ऐप इन्फो", "permission", "permissions", "परमिशन", "clear cache", "cache saaf", "force stop", "app settings")) {
                val i = Intent("android.settings.APPLICATION_DETAILS_SETTINGS", Uri.parse("package:$pkg"))
                return if (start(hands, i)) "${app.first} का इन्फो पेज खोल दिया। यहाँ परमिशन, स्टोरेज और कैश मिलेंगे।" else null
            }
        }

        // 2) a Settings page
        if (verb && !toggle) {
            for (p in PAGES) {
                if (p.keys.any { hit(t, Local.strip(it)) || hit(low, it) }) {
                    return if (start(hands, Intent(p.action))) p.say else null
                }
            }
        }

        // 3) a new contact with the details already filled in (the user taps Save)
        if (has("save karo", "save kar do", "contact banao", "contact add", "contact jodo", "number save", "नंबर सेव", "कॉन्टैक्ट जोड़ो")) {
            val num = Regex("(\\+?\\d[\\d\\s-]{8,14}\\d)").find(raw)?.value?.replace(Regex("[\\s-]"), "")
            if (num != null) {
                val name = raw.split(Regex("\\s+")).map { it.trim { c -> c in ",.!?।\"'" } }
                    .filter { it.isNotBlank() && it.lowercase(Locale.ROOT) !in NAME_NOISE && !it.any { c -> c.isDigit() } }
                    .take(3).joinToString(" ")
                val i = Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI)
                    .putExtra(ContactsContract.Intents.Insert.PHONE, num)
                if (name.isNotBlank()) i.putExtra(ContactsContract.Intents.Insert.NAME, name)
                return if (start(hands, i)) {
                    "नया कॉन्टैक्ट का फॉर्म भर दिया${if (name.isNotBlank()) ": $name" else ""}, $num। Save तुम दबाना।"
                } else null
            }
        }

        // 4) a mail with the address, subject and text already filled in (the user taps Send)
        if (has("mail likho", "email likho", "mail bhejo", "email bhejo", "gmail likho", "compose mail", "ईमेल लिखो", "मेल लिखो", "ईमेल भेजो", "मेल भेजो")) {
            val spoken = low.replace(" at the rate ", "@").replace(" at ", "@").replace(" dot ", ".").replace(" एट द रेट ", "@").replace(" डॉट ", ".")
            val mail = spoken.split(Regex("\\s+")).firstOrNull { Regex("^[a-z0-9._%+-]+@[a-z0-9.-]+\\.[a-z]{2,}$").matches(it) }
            val subject = Regex("subject\\s+(.+?)(?:\\s+body\\s+|\\s+message\\s+|$)").find(spoken)?.groupValues?.get(1)?.trim()
            val body = Regex("(?:body|message)\\s+(.+)$").find(spoken)?.groupValues?.get(1)?.trim()
            val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
            if (mail != null) i.putExtra(Intent.EXTRA_EMAIL, arrayOf(mail))
            if (!subject.isNullOrBlank()) i.putExtra(Intent.EXTRA_SUBJECT, subject)
            if (!body.isNullOrBlank()) i.putExtra(Intent.EXTRA_TEXT, body)
            return if (start(hands, i)) "मेल तैयार है" + (if (mail != null) ": $mail" else "") + "। Send तुम दबाना।" else null
        }

        // 5) cameras (recording starts only when the user taps the button)
        if (has("selfie", "सेल्फी") && verb) {
            @Suppress("DEPRECATION")
            val i = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                .putExtra("android.intent.extras.CAMERA_FACING", 1)
                .putExtra("android.intent.extras.LENS_FACING_FRONT", 1)
                .putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
            return if (start(hands, i)) "सेल्फी कैमरा खोल दिया, फोटो का बटन तुम दबाना।" else null
        }
        if (has("video camera", "video record", "वीडियो रिकॉर्ड") && !has("video maker")) {
            return if (start(hands, Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA))) "वीडियो कैमरा खोल दिया, रिकॉर्ड का बटन तुम दबाना।" else null
        }

        // 6) lists and folders
        if (has("alarm", "alarms", "अलार्म") && has("dikhao", "dekho", "list", "kholo", "दिखाओ", "देखो") && !has("lagao", "laga", "set", "लगाओ")) {
            return if (start(hands, Intent(AlarmClock.ACTION_SHOW_ALARMS))) "अलार्म की सूची खोल दी।" else null
        }
        if (has("timer", "टाइमर") && has("dikhao", "dekho", "list", "दिखाओ", "देखो") && !has("lagao", "laga", "set", "लगाओ")) {
            return if (start(hands, Intent(AlarmClock.ACTION_SHOW_TIMERS))) "टाइमर की सूची खोल दी।" else null
        }
        if (verb && (has("downloads", "download folder", "डाउनलोड फोल्डर", "डाउनलोड्स"))) {
            return if (start(hands, Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))) "डाउनलोड्स खोल दिए।" else null
        }
        if (verb && has("voice recorder", "sound recorder", "रिकॉर्डर", "awaaz record")) {
            return if (start(hands, Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION))) "रिकॉर्डर खोल दिया, रिकॉर्ड का बटन तुम दबाना।" else null
        }

        // 7) a website
        if (verb) {
            val site = Regex("\\b([a-z0-9-]+\\.(?:com|in|org|net|co|io|edu|gov\\.in|co\\.in)(?:/[a-z0-9._~/?=&%-]*)?)").find(low)?.groupValues?.get(1)
            if (site != null) return if (start(hands, Intent(Intent.ACTION_VIEW, Uri.parse("https://$site")))) "$site खोल दी।" else null
        }

        // 8) the default app of a kind, for short sentences like "gallery kholo"
        if (verb && short && !toggle) {
            for ((keys, cat) in CATS) {
                if (keys.any { hit(t, Local.strip(it)) || hit(low, it) }) {
                    return if (start(hands, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, cat))) "खोल दिया।" else null
                }
            }
        }
        return null
    }
}