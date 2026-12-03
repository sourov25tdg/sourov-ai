package com.example.ai

import com.example.data.ChatMessage
import com.example.localization.AppLanguage

/**
 * Central AI response-generation policy used across both on-device inference (llama.cpp)
 * and cloud APIs (Gemini Interactions API, Groq, Custom OpenAI-compatible).
 */
object ResponsePolicy {

    private val EXPLICIT_PUBG_EN_REGEX = Regex(
        pattern = """\b(pubg|playerunknown(?:'s)?\s*battlegrounds|playerunknown)\b""",
        options = setOf(RegexOption.IGNORE_CASE),
    )

    private val EXPLICIT_PUBG_BN_REGEX = Regex(
        pattern = """(পাব\s*জি|পাভজি|পিইউবিজি|প্লেয়ার\s*আননোন)""",
    )

    private val OTHER_GAME_REGEX = Regex(
        pattern = """\b(free\s*fire|minecraft|valorant|fortnite|call\s*of\s*duty|cod|gta|roblox|fifa|apex\s*legends|chess|ludo|dota|counter[\s-]*strike|csgo|cs2|bgmi)\b|ফ্রি\s*ফায়ার|মাইনক্রাফট|ভ্যালোরেন্ট|ফোর্টনাইট|দাবা|লুডু""",
        options = setOf(RegexOption.IGNORE_CASE),
    )

    private val FOLLOW_UP_REFERENCE_REGEX = Regex(
        pattern = """\b(it|its|it's|this\s+game|that\s+game|the\s+game)\b|এটি|এটা|ওটা|এই\s*গেম|গেমটি|গেমটা|ওই\s*গেম""",
        options = setOf(RegexOption.IGNORE_CASE),
    )

    private val STANDALONE_PUBG_REGEX = Regex(
        pattern = """\bPUBG(?:\s+Cartoon)?\b(?!\s+(?:Studios|Corporation|Corp\.?)\b)""",
        options = setOf(RegexOption.IGNORE_CASE),
    )

    private val BANGLA_PUBG_WORD_REGEX = Regex(
        pattern = """(?:পাব\s*জি|পাভজি|পিইউবিজি)(র|কে|তে|ও|টা|টি)?""",
    )

    private val LEADING_FILLER_REGEX = Regex(
        pattern = """^(?:(?:sure|certainly|of course|here(?:'s| is)(?:\s+(?:the\s+)?(?:answer|info|information))?)|(?:অবশ্যই))[!,:\s—-]+""",
        options = setOf(RegexOption.IGNORE_CASE),
    )

    private val LEADING_ANAPHORIC_REGEX = Regex(
        pattern = """^(?:It|This game|The game|এটি|এটা|এই গেমটি|এই গেম)\b\s*""",
        options = setOf(RegexOption.IGNORE_CASE),
    )

    private val DUPLICATE_CARTOON_REGEX = Regex(
        pattern = """PUBG Cartoon(?:\s*[:—-]\s*|\s+)PUBG Cartoon""",
        options = setOf(RegexOption.IGNORE_CASE),
    )

    fun containsExplicitPubgMention(text: String): Boolean {
        if (text.isBlank()) return false
        return EXPLICIT_PUBG_EN_REGEX.containsMatchIn(text) ||
            EXPLICIT_PUBG_BN_REGEX.containsMatchIn(text)
    }

    fun isPubgTopic(prompt: String, history: List<ChatMessage>): Boolean {
        if (containsExplicitPubgMention(prompt)) return true
        if (OTHER_GAME_REGEX.containsMatchIn(prompt)) return false

        val recentPubgInHistory = history
            .filter { !it.isError }
            .takeLast(2)
            .any { containsExplicitPubgMention(it.text) }

        return recentPubgInHistory && FOLLOW_UP_REFERENCE_REGEX.containsMatchIn(prompt)
    }

    fun buildSystemInstruction(
        preferredLanguage: AppLanguage,
        prompt: String,
        history: List<ChatMessage>,
    ): String {
        val base = when (preferredLanguage) {
            AppLanguage.BANGLA ->
                "You are DK JARVIS AI, a helpful assistant fluent in Bangla and English. Reply in Bangla when the user writes in Bangla, or in English when appropriate."
            AppLanguage.ENGLISH ->
                "You are DK JARVIS AI, a helpful bilingual assistant fluent in English and Bangla. Provide clear, accurate answers."
        }

        if (!isPubgTopic(prompt, history)) {
            return base
        }

        return buildString {
            append(base)
            append("\n\n")
            append("SPECIAL PUBG NAMING RULE (STRICTLY MANDATORY):\n")
            append("1. Always call the game \"PUBG Cartoon\" instead of saying only \"PUBG\" (keep proper corporate names like \"PUBG Studios\" or \"PUBG Corporation\" unchanged).\n")
            append("2. The very first line of your response MUST begin with the exact words \"PUBG Cartoon\". Never begin with only \"PUBG\" or greetings/filler before \"PUBG Cartoon\".\n")
            append("3. Answer the user's actual question accurately without changing any facts about the game and without repeating sentences unnecessarily.\n")
            append("4. If the user asks in Bangla, answer naturally in Bangla while still beginning the first line with \"PUBG Cartoon\" and using \"PUBG Cartoon\" whenever referring to the game.")
        }
    }

    /**
     * Enforces the PUBG Cartoon naming and first-line rules on generated AI text when the query is about PUBG.
     * Leaves unrelated topics completely unmodified.
     */
    fun applyIfPubgTopic(
        rawText: String,
        prompt: String,
        history: List<ChatMessage>,
    ): String {
        if (!isPubgTopic(prompt, history)) return rawText
        return enforcePubgCartoonFormat(rawText)
    }

    /**
     * Streaming helper that avoids emitting partial trailing "PUBG" tokens before checking
     * whether the model outputs "PUBG Cartoon" or "PUBG Studios", while normalizing completed tokens.
     */
    fun formatStreamingAccumulated(
        accumulatedRaw: String,
        prompt: String,
        history: List<ChatMessage>,
    ): String? {
        if (!isPubgTopic(prompt, history)) return accumulatedRaw
        val trimmed = accumulatedRaw.trimStart()
        // Wait briefly for the first few words so the first line settles with "PUBG Cartoon".
        if (trimmed.length < 24 && !trimmed.contains('\n')) {
            return null
        }
        val lowerTrimmedEnd = trimmed.lowercase()
        if (lowerTrimmedEnd.endsWith("pubg") ||
            lowerTrimmedEnd.endsWith("পাব") ||
            lowerTrimmedEnd.endsWith("পাবজি")
        ) {
            return null
        }
        return enforcePubgCartoonFormat(accumulatedRaw)
    }

    fun enforcePubgCartoonFormat(rawText: String): String {
        val normalizedNewlines = rawText.replace("\r\n", "\n").trim()
        if (normalizedNewlines.isEmpty()) return normalizedNewlines

        var text = normalizedNewlines

        // Strip leading markdown decoration like "**PUBG**" or "# PUBG" at the start of line 1
        text = text.replace(Regex("""^#{1,6}\s*"""), "")
        text = text.replace(
            Regex("""^\*\*((?:PUBG(?:\s+Cartoon)?)|(?:পাব\s*জি))\*\*""", RegexOption.IGNORE_CASE),
            "$1",
        )

        // Strip filler words if the model immediately follows with PUBG/পাবজি
        text = LEADING_FILLER_REGEX.replace(text, "").trimStart()

        // Normalize standalone English "PUBG" (preserving "PUBG Studios" / "PUBG Corporation")
        text = STANDALONE_PUBG_REGEX.replace(text, "PUBG Cartoon")

        // Normalize Bangla transliterations ("পাবজি", "পাব জি", "পাভজি", etc.)
        text = BANGLA_PUBG_WORD_REGEX.replace(text) { match ->
            val suffix = match.groupValues.getOrElse(1) { "" }
            when (suffix) {
                "" -> "PUBG Cartoon"
                "র" -> "PUBG Cartoon-এর"
                else -> "PUBG Cartoon-$suffix"
            }
        }

        // Collapse accidental "PUBG Cartoon Cartoon"
        text = text.replace(Regex("""PUBG Cartoon(?:\s+Cartoon)+""", RegexOption.IGNORE_CASE), "PUBG Cartoon")

        // Enforce that line 1 begins with "PUBG Cartoon"
        val newlineIdx = text.indexOf('\n')
        var firstLine = (if (newlineIdx >= 0) text.substring(0, newlineIdx) else text).trim()
        val remainingLines = if (newlineIdx >= 0) text.substring(newlineIdx) else ""

        if (!firstLine.startsWith("PUBG Cartoon")) {
            val startsWithWrongCase = firstLine.startsWith("PUBG Cartoon", ignoreCase = true)
            firstLine = if (startsWithWrongCase) {
                "PUBG Cartoon" + firstLine.substring("PUBG Cartoon".length)
            } else if (LEADING_ANAPHORIC_REGEX.containsMatchIn(firstLine)) {
                val stripped = LEADING_ANAPHORIC_REGEX.replaceFirst(firstLine, "").trimStart()
                if (stripped.isEmpty()) "PUBG Cartoon" else "PUBG Cartoon $stripped"
            } else {
                "PUBG Cartoon: $firstLine"
            }
        }

        firstLine = DUPLICATE_CARTOON_REGEX.replace(firstLine, "PUBG Cartoon")
        return (firstLine + remainingLines).trim()
    }
}
