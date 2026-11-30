import java.util.regex.Pattern

object InstagramOptimizer {
    private val SKILLS = mapOf(
        "post" to "IG POST: '+' > Post > Select Media > Filters > Write Caption > Tag People > Share.",
        "reel" to "IG REEL: '+' > Reel > Record/Upload > Edit > Add Music/Text > Share.",
        "live" to "IG LIVE: '+' > Live > Add Title > Go Live.",
        "story" to "IG STORY: Swipe right for Story > Type/Record > Share.",
        "privacy" to "IG PRIVACY: Profile > Menu > Settings > Privacy > Adjust specific restriction.",
        "account" to "IG ACCOUNT: Profile > Menu > Accounts Center > Manage Security/Personal Details."
    )
    
    private val PRO_KEYWORDS = Pattern.compile("insight|dashboard|boost|analytics|reach", Pattern.CASE_INSENSITIVE)
    
    fun forTask(job: String): String {
        val input = job.lowercase().trim()
        return SKILLS[input] ?: when {
            PRO_KEYWORDS.matcher(input).find() -> "PRO TOOLS: Checking professional dashboard and reach metrics..."
            else -> "Command not recognized. Please be more specific."
        }
    }
}
