package com.zyro.app

/**
 * Instagram-specific task hints for the on-screen agent.
 */
object InstagramSkills {

    fun forTask(t: String): String {
        val sb = StringBuilder()
        if (listOf("reel", "रील", "reels", "swipe", "scroll", "next").any { t.contains(it) }) {
            sb.append("IG REELS TIP: Use vertical swipe gestures to move between reels and tap once on the video area to pause or play.\n")
        }
        if (listOf("search", "सर्च", "ढूंढ", "profile", "प्रोफाइल", "follow", "फॉलो").any { t.contains(it) }) {
            sb.append("IG SEARCH/PROFILE TIP: Tap the Search tab or magnifier icon, enter the target handle or name in the search box, and open the matching account row.\n")
        }
        if (listOf("like", "लाइक", "comment", "कमेंट", "save", "सेव", "share", "शेयर", "भेज").any { t.contains(it) }) {
            sb.append("IG ACTION TIP: Verify the target post or reel before tapping Like, Comment, Save, or Share, and do not send messages or posts unless requested.\n")
        }
        return sb.toString()
    }
}