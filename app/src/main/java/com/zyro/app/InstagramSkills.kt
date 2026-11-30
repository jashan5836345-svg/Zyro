package com.zyro.app

import java.util.concurrent.ConcurrentHashMap

/**
 * High-speed Instagram skill & UI navigation provider for Zyro.
 * Uses normalized matching, inverted keyword indexing, weighted scoring,
 * and a bounded LRU cache so prompt context stays compact and fast.
 */
object InstagramSkills {

    private const val MAX_CACHE_SIZE = 256
    private const val DEFAULT_CHAR_BUDGET = 3800

    private data class SkillEntry(
        val id: String,
        val primaryKeys: Set<String>,
        val secondaryKeys: Set<String>,
        val content: String
    )

    private data class ScoredFlow(
        val score: Int,
        val entry: SkillEntry
    )

    private val queryCache = object : LinkedHashMap<String, String>(MAX_CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean {
            return size > MAX_CACHE_SIZE
        }
    }

    private const val RULES = """
[IG RULES — FAST & SAFE]
1. Trust live screen labels over text (app version, language, and account type vary).
2. NEVER send DM, post/share reel/story, comment, follow/unfollow, block, delete, archive, change privacy/password, or logout unless explicitly asked with exact target/text.
3. NEVER bulk like/follow/comment. If 'Try again later', 'Action blocked', or verification appears -> STOP immediately and inform user.
4. NEVER enter passwords, OTPs, or login codes without explicit user input/ask_user.
5. NEVER open third-party downloaders or 'who viewed me' apps/sites. If Download/Remix/Message is absent -> creator/IG disabled it; report honestly.
6. Navigate via real UI elements; verify state change after key actions.
""".trimIndent()

    private const val LINKS = """
[IG DEEP LINKS / ROUTES (tap UI or use intent if supported)]
- Profile: instagram://user?username=NAME | https://www.instagram.com/NAME/
- Hashtag: https://www.instagram.com/explore/tags/TAG/
- Reels: https://www.instagram.com/reels/ | DMs: https://www.instagram.com/direct/inbox/
- Post/Reel: https://www.instagram.com/p/CODE/ or /reel/CODE/ | Fallback: Magnifier Search tab.
""".trimIndent()

    private const val PRO_MAP = """
[IG PROFESSIONAL / INSIGHTS]
- Profile > 'Professional dashboard' / 'Your dashboard' => reach, engaged accounts, followers, top content.
- Post/Reel > 'View insights' => plays, likes, comments, shares, saves, reach.
- Switch account type: Settings and activity > Account type and tools.
- NEVER tap Boost/Ad spend unless explicitly requested with budget confirmation.
""".trimIndent()

    private val FLOWS: List<SkillEntry> = listOf(
        SkillEntry(
            id = "profile_open",
            primaryKeys = setOf("open profile", "profile kholo", "प्रोफाइल खोलो", "account kholo", "username", "@"),
            secondaryKeys = setOf("profile", "प्रोफाइल", "dekho", "देखो", "find", "ढूंढो", "bio", "followers", "following"),
            content = "[PROFILE OPEN] Search (magnifier) > top search box > type username/name > tap matching account (verified tick if shown) > view bio, counts, Follow/Message, and tabs (Posts grid, Reels, Tagged). Tap thumbnail to open; swipe L/R for carousel."
        ),
        SkillEntry(
            id = "search_explore",
            primaryKeys = setOf("search", "सर्च", "explore", "एक्सप्लोर", "hashtag", "हैशटैग"),
            secondaryKeys = setOf("audio", "music", "place", "location", "reels search", "recent search", "tag"),
            content = "[SEARCH & EXPLORE] Bottom magnifier = Explore grid. Tap top search box > enter query > press Search key. Swipe result tabs: For you, Accounts, Audio, Tags, Places. Hashtags show Top & Recent; Audio shows reels using sound. Tap 'X' on recent item to remove."
        ),
        SkillEntry(
            id = "follow_manage",
            primaryKeys = setOf("follow", "फॉलो", "unfollow", "अनफॉलो", "follow request", "remove follower"),
            secondaryKeys = setOf("following", "requested", "private account", "followers", "फॉलोअर्स", "requests"),
            content = "[FOLLOW / UNFOLLOW] Profile > tap 'Follow' ('Following' or 'Requested' on private). Unfollow: 'Following' > 'Unfollow' (confirm if asked). Lists: Profile > Followers/Following count > search or manage rows. Remove follower: Followers > menu/Remove > confirm. Requests: Activity/Heart > Follow requests > Confirm/Delete. Pace actions slowly."
        ),
        SkillEntry(
            id = "like_media",
            primaryKeys = setOf("like", "लाइक", "unlike", "पसंद"),
            secondaryKeys = setOf("heart", "double tap", "liked", "activity likes"),
            content = "[LIKE / UNLIKE] Tap heart icon under post or right edge of reel (turns red, count updates) or double-tap media. Tap again to unlike. Liked history: Profile > menu > Your activity > Likes."
        ),
        SkillEntry(
            id = "comments",
            primaryKeys = setOf("comment", "कमेंट", "reply", "रिप्लाई", "pin comment", "delete comment"),
            secondaryKeys = setOf("turn off comments", "emoji", "add a comment", "कमेंट करो"),
            content = "[COMMENTS] Tap speech bubble > read/filter list > bottom input ('Add a comment...') > type exact user text > tap Post/arrow. Reply: 'Reply' under comment. Like comment: small heart beside it. Own comment: long-press/swipe > Delete. Own post: long-press comment > Pin, or post 3-dots > Turn off commenting."
        ),
        SkillEntry(
            id = "save_collections",
            primaryKeys = setOf("save", "सेव", "unsave", "collection", "कलेक्शन"),
            secondaryKeys = setOf("bookmark", "saved", "add to collection"),
            content = "[SAVE & COLLECTIONS] Tap bookmark icon (bottom-right of post / right edge of reel) > bottom 'Saved' bar > 'Add to collection' (pick existing or create named collection). View saved: Profile > menu > Saved (All, Collections, Posts, Reels, Audio). Tap filled bookmark to unsave."
        ),
        SkillEntry(
            id = "share_repost",
            primaryKeys = setOf("share", "शेयर", "repost", "रीपोस्ट", "copy link", "लिंक"),
            secondaryKeys = setOf("send reel", "send post", "भेजो", "bhejo", "forward", "add to story"),
            content = "[SHARE / REPOST] Tap paper-plane under post/reel > search/select exact recipient(s) > optional note > tap Send. Bottom strip has Add to story, Copy link, Download (if enabled), external apps. Repost: double-arrow/repost icon when available."
        ),
        SkillEntry(
            id = "dm_inbox",
            primaryKeys = setOf("dm", "message", "मैसेज", "chat", "inbox", "इनबॉक्स", "dm bhejo"),
            secondaryKeys = setOf("send message", "unsend", "vanish", "voice message", "reply message", "text", "bhej", "requests"),
            content = "[DIRECT MESSAGES] Top-right paper-plane or Messages tab > Inbox, Requests, top search, or compose icon. Inside chat: bottom 'Message...' box + Send; mic = hold to record/release to send; gallery/sticker/'+' for media. Long-press msg > React/Reply/Copy/Forward/Unsend (only if asked). Header tap > Mute/Vanish/Block/Delete chat (only if asked)."
        ),
        SkillEntry(
            id = "stories",
            primaryKeys = setOf("story", "स्टोरी", "stories", "story dalo", "post story", "highlight", "हाइलाइट"),
            secondaryKeys = setOf("close friends", "archive", "your story", "status", "viewers"),
            content = "[STORIES] Watch: tap colored ring > tap right=next, left=back, hold=pause, swipe down=close, swipe up on own story=viewers; bottom box=reply. Create: '+' > Story > pick/capture media > edit (text/stickers/music) > 'Your story' or 'Close friends' > Share (only when user clearly asked & selected media). Highlights: Profile > New. Archive: Profile > menu > Archive."
        ),
        SkillEntry(
            id = "reels_watch",
            primaryKeys = setOf("reel", "reels", "रील", "रील्स", "reel dekho", "watch reel"),
            secondaryKeys = setOf("video", "next reel", "scroll", "mute", "audio off", "playback"),
            content = "[REELS WATCH] Reels tab or reels URL. Swipe UP = next reel, DOWN = previous. Tap once = pause/play (top corner speaker toggles mute), hold = pause, double-tap = like. Right bar: Like, Comment, Repost, Share, Save, 3-dots (Remix, captions/Playback, Not interested, Report). Bottom-left: creator, Follow, caption ('more'), audio link."
        ),
        SkillEntry(
            id = "create_reel",
            primaryKeys = setOf("create reel", "reel banao", "reel upload", "new reel", "reel post"),
            secondaryKeys = setOf("record reel", "reels create", "draft", "cover"),
            content = "[CREATE REEL] '+' > Reel > choose clip (Next) or hold record button > 'Add audio' / edit / trim / text > Next > caption, cover, tags, audience > Share or Save draft. NEVER tap Share unless user clearly specified video & caption."
        ),
        SkillEntry(
            id = "create_post",
            primaryKeys = setOf("post", "पोस्ट", "photo post", "new post", "post banao", "carousel"),
            secondaryKeys = setOf("upload", "अपलोड", "caption", "tag", "location", "filters", "archive post"),
            content = "[CREATE POST] '+' > Post > select photo(s) (multi-select for carousel up to 20) > Next > filters/edit > Next > caption, Tag people, Add location > Share (top right, only when confirmed). Edit/Delete/Archive: open own post > 3-dots."
        ),
        SkillEntry(
            id = "live_stream",
            primaryKeys = setOf("live", "लाइव", "go live", "stream"),
            secondaryKeys = setOf("broadcast live", "end live"),
            content = "[LIVE] '+' > swipe bottom mode to Live > optional title/audience > Go Live; view comments/viewers; tap End (top) > End now. Start only when explicitly requested."
        ),
        SkillEntry(
            id = "notes",
            primaryKeys = setOf("notes", "नोट", "note", "note dalo", "status note"),
            secondaryKeys = setOf("share a note", "60 chars"),
            content = "[NOTES] DM inbox > top bubble above profile photo ('Share a note') > type short note (up to 60 chars) > pick audience (Followers you follow back / Close friends) > Share. Only when asked."
        ),
        SkillEntry(
            id = "notifications",
            primaryKeys = setOf("notification", "नोटिफिकेशन", "activity", "bell", "mention", "tagged", "टैग"),
            secondaryKeys = setOf("heart icon", "mentions", "tags and mentions"),
            content = "[NOTIFICATIONS & MENTIONS] Top-right heart icon => Follow requests & recent activity; tap item to open. Tagged posts: Profile > tag tab. Mentions/tags settings: Settings and activity > Tags and mentions (and Notifications)."
        ),
        SkillEntry(
            id = "privacy_safety",
            primaryKeys = setOf("privacy", "प्राइवेसी", "private", "block", "ब्लॉक", "mute", "म्यूट", "restrict"),
            secondaryKeys = setOf("public", "close friends list", "hidden words", "limit", "who can message", "comments control"),
            content = "[PRIVACY & SAFETY] Profile > menu > Settings and activity > Account privacy (toggle Private account), Close friends, Blocked, Messages & story replies, Tags & mentions, Comments, Hidden words, Restricted, Muted, Limit. Block: profile > 3-dots > Block. Mute/Restrict: profile > Following > Mute/Restrict. Apply only requested change & verify toggle."
        ),
        SkillEntry(
            id = "account_settings",
            primaryKeys = setOf("account", "अकाउंट", "switch account", "log out", "logout", "लॉगआउट", "password", "पासवर्ड"),
            secondaryKeys = setOf("add account", "sign out", "username change", "delete account", "deactivate", "data", "time", "screen time"),
            content = "[ACCOUNT & SETTINGS] Profile > menu > Accounts Center (password, security, download info), Account type & tools, Your activity (Time spent), Time management, Archiving & downloading. Switch account: tap username header or add account. Logout at bottom of Settings only if asked. Never change password/delete/deactivate without explicit confirmation."
        ),
        SkillEntry(
            id = "edit_profile",
            primaryKeys = setOf("edit profile", "bio", "बायो", "profile photo", "change name", "change photo"),
            secondaryKeys = setOf("link in bio", "profile song", "pronouns", "banner", "qr", "share profile"),
            content = "[EDIT PROFILE] Profile > 'Edit profile' => Name, Username, Pronouns, Bio, Links, Banners, Music > Done/tick. Photo: 'Edit picture or avatar' > New profile picture > pick > Done. QR: Profile > 'Share profile' > QR code. Change only what was asked."
        ),
        SkillEntry(
            id = "feed_control",
            primaryKeys = setOf("feed", "फीड", "not interested", "suggested", "sponsored", "विज्ञापन", "following feed"),
            secondaryKeys = setOf("interested", "recommend", "ads", "favorites", "favourites", "reset suggestions", "snooze"),
            content = "[FEED CONTROL] Top-left Instagram logo menu => Following (chronological), Favorites, or default For you. Post 3-dots => 'Not interested', 'Snooze suggested posts', Mute, or Report. Ignore/skip 'Sponsored' ads unless asked. Reset suggestions: Settings & activity > Content preferences > Reset suggested content."
        ),
        SkillEntry(
            id = "download_media",
            primaryKeys = setOf("download", "डाउनलोड", "reel download", "download reel", "save video"),
            secondaryKeys = setOf("save photo", "download story", "save to camera roll"),
            content = "[DOWNLOAD MEDIA] Public reel: Share/paper-plane > scroll bottom actions to 'Download' (saves to gallery). No Download button = creator disabled it; inform user and stop. Own posts/stories: open > 3-dots > Save / Save to camera roll. Never use third-party downloader sites/apps."
        ),
        SkillEntry(
            id = "threads_channels",
            primaryKeys = setOf("threads", "थ्रेड्स", "broadcast", "channel", "चैनल", "collab"),
            secondaryKeys = setOf("collab post", "megaphone"),
            content = "[THREADS, CHANNELS & COLLABS] Profile 'Threads' button opens Threads app (install from Play Store only if asked). Broadcast channels appear in DM inbox with megaphone icon; tap to read or join/leave. Collab posts display co-creators at top."
        ),
        SkillEntry(
            id = "fixes_errors",
            primaryKeys = setOf("problem", "दिक्कत", "not loading", "नहीं चल", "error", "एरर", "action blocked", "try again later"),
            secondaryKeys = setOf("crash", "stuck", "slow", "feed not refreshing", "cant", "can't", "login problem", "logged out", "verify", "suspicious", "cache"),
            content = "[IG FIXES] Feed/reels stuck: pull to refresh, check network, restart app. Still stuck: Android Settings > Apps > Instagram > Storage > Clear cache (never Clear data without asking). 'Try again later' / 'Action blocked': stop actions for 24h, do not retry. Login/OTP/verification wall: ask_user. Update via Play Store if outdated."
        )
    )

    // Precomputed inverted index: normalized keyword -> matching SkillEntry indices
    private val keywordIndex: Map<String, IntArray> = buildKeywordIndex(FLOWS)

    private fun buildKeywordIndex(flows: List<SkillEntry>): Map<String, IntArray> {
        val map = HashMap<String, MutableSet<Int>>()
        flows.forEachIndexed { idx, entry ->
            for (k in entry.primaryKeys) {
                val nk = normalize(k)
                if (nk.isNotEmpty()) map.getOrPut(nk) { LinkedHashSet() }.add(idx)
            }
            for (k in entry.secondaryKeys) {
                val nk = normalize(k)
                if (nk.isNotEmpty()) map.getOrPut(nk) { LinkedHashSet() }.add(idx)
            }
        }
        return map.mapValues { (_, set) -> set.toIntArray() }
    }

    private fun normalize(raw: String): String {
        return raw.lowercase()
            .replace("’", "'")
            .replace(Regex("[\\u0964\\u0965]"), " ")
            .replace(Regex("[^\\p{L}\\p{Nd}@#\\s']"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun containsTokenOrPhrase(text: String, key: String): Boolean {
        if (key.isEmpty()) return false
        if (key.any { it.code > 127 }) return text.contains(key)

        var idx = text.indexOf(key)
        while (idx >= 0) {
            val leftOk = idx == 0 || !text[idx - 1].isLetterOrDigit()
            val end = idx + key.length
            val rightOk = end >= text.length || !text[end].isLetterOrDigit() || key.length >= 5
            if (leftOk && rightOk) return true
            idx = text.indexOf(key, idx + 1)
        }
        return false
    }

    /**
     * Returns compact, prioritized Instagram guidance for the given user task/intent.
     */
    fun forTask(
        job: String,
        maxFlows: Int = 3,
        charBudget: Int = DEFAULT_CHAR_BUDGET
    ): String {
        val normJob = normalize(job)
        if (normJob.isEmpty()) {
            return "$RULES\n$LINKS".take(charBudget)
        }

        val cacheKey = "$maxFlows|$charBudget|$normJob"
        synchronized(queryCache) {
            queryCache[cacheKey]?.let { return it }
        }

        val candidateIndices = LinkedHashSet<Int>()
        for ((key, indices) in keywordIndex) {
            if (containsTokenOrPhrase(normJob, key)) {
                for (i in indices) candidateIndices.add(i)
            }
        }

        // Fallback scan if no exact index key matched directly
        if (candidateIndices.isEmpty()) {
            FLOWS.indices.forEach { candidateIndices.add(it) }
        }

        val scored = ArrayList<ScoredFlow>(candidateIndices.size)
        for (idx in candidateIndices) {
            val entry = FLOWS[idx]
            var score = 0
            for (pk in entry.primaryKeys) {
                val npk = normalize(pk)
                if (containsTokenOrPhrase(normJob, npk)) {
                    score += if (npk.contains(" ")) 14 else 10
                }
            }
            for (sk in entry.secondaryKeys) {
                val nsk = normalize(sk)
                if (containsTokenOrPhrase(normJob, nsk)) {
                    score += if (nsk.contains(" ")) 6 else 4
                }
            }
            if (score > 0) {
                scored.add(ScoredFlow(score, entry))
            }
        }

        scored.sortByDescending { it.score }

        val sb = StringBuilder(charBudget.coerceAtLeast(512))
        sb.append(RULES).append('\n')

        val chosen = scored.take(maxFlows.coerceIn(1, 5))
        if (chosen.isNotEmpty()) {
            for (item in chosen) {
                sb.append(item.entry.content).append('\n')
            }
        } else {
            // Default to general navigation + fixes if intent is vague
            sb.append(FLOWS[1].content).append('\n')
            sb.append(FLOWS.last().content).append('\n')
        }

        sb.append(LINKS).append('\n')

        val needsPro = setOf("insight", "insights", "dashboard", "boost", "analytics", "reach", "ad", "ads", "विज्ञापन")
            .any { containsTokenOrPhrase(normJob, normalize(it)) }
        if (needsPro) {
            sb.append(PRO_MAP).append('\n')
        }

        val result = sb.toString().trim().take(charBudget)
        synchronized(queryCache) {
            queryCache[cacheKey] = result
        }
        return result
    }

    fun clearCache() {
        synchronized(queryCache) {
            queryCache.clear()
        }
    }
}