package com.wa.beastclient.domain.translate

/**
 * What the letters in a message say about its language.
 *
 * This replaces ML Kit's language identifier, which came up null on a real phone and took the
 * app down with it. A script cannot be wrong the way a model can: Arabic letters are Arabic
 * letters. The price is that Latin script alone cannot tell English from French, so that case is
 * named honestly and the caller picks a default.
 */
internal sealed interface ScriptGuess {
    /** One script carried the text and it maps to a single language. */
    data class Certain(val languageTag: String) : ScriptGuess

    /** Latin letters: the script cannot tell one Latin-script language from another. */
    data object Latin : ScriptGuess

    /** Two or more scripts, none of them dominant. */
    data object Mixed : ScriptGuess

    /** No letters at all: digits, punctuation, emoji. There is no language to detect. */
    data object NoLetters : ScriptGuess
}

/** A script and the language it stands for when it carries a message. */
private data class Script(val languageTag: String, val ranges: List<IntRange>)

private val SCRIPTS = listOf(
    Script("ar", listOf(0x0600..0x06FF, 0x0750..0x077F, 0x08A0..0x08FF, 0xFB50..0xFDFF, 0xFE70..0xFEFF)),
    Script("he", listOf(0x0590..0x05FF)),
    Script("ru", listOf(0x0400..0x04FF, 0x0500..0x052F)),
    Script("el", listOf(0x0370..0x03FF, 0x1F00..0x1FFF)),
    Script("hi", listOf(0x0900..0x097F)),
    Script("bn", listOf(0x0980..0x09FF)),
    Script("ta", listOf(0x0B80..0x0BFF)),
    Script("te", listOf(0x0C00..0x0C7F)),
    Script("th", listOf(0x0E00..0x0E7F)),
    Script("ko", listOf(0x1100..0x11FF, 0x3130..0x318F, 0xAC00..0xD7AF)),
    Script("ja", listOf(0x3040..0x30FF)),
    Script("zh", listOf(0x3400..0x4DBF, 0x4E00..0x9FFF))
)

private val LATIN_RANGES = listOf(0x0041..0x005A, 0x0061..0x007A, 0x00C0..0x024F, 0x1E00..0x1EFF)

/** A script has to carry this much of the text before it is allowed to name the language. */
private const val DOMINANCE_PERCENT = 60

/**
 * Reads the script of [text] and says which language it implies.
 *
 * Letters only: a message of digits and emoji has no language, and guessing one for it would put
 * a wrong sentence on screen.
 */
internal fun guessScriptLanguage(text: String): ScriptGuess {
    if (text.isBlank()) return ScriptGuess.NoLetters
    val counts = LinkedHashMap<String, Int>()
    var latin = 0
    var total = 0
    for (char in text) {
        val code = char.code
        val script = SCRIPTS.firstOrNull { s -> s.ranges.any { code in it } }
        if (script != null) {
            counts[script.languageTag] = (counts[script.languageTag] ?: 0) + 1
            total++
        } else if (LATIN_RANGES.any { code in it }) {
            latin++
            total++
        }
    }
    if (total == 0) return ScriptGuess.NoLetters

    val best = counts.maxByOrNull { it.value }
    val bestCount = best?.value ?: 0
    if (latin * 100 >= total * DOMINANCE_PERCENT) return ScriptGuess.Latin
    if (best != null && bestCount * 100 >= total * DOMINANCE_PERCENT) {
        return ScriptGuess.Certain(best.key)
    }
    // Something non-Latin is there, but no single script carries the message.
    return ScriptGuess.Mixed
}

/**
 * The source language to try when the script could not name one.
 *
 * English is the sensible default when translating into anything else, because that is what most
 * Latin-script messages in this app turn out to be. Translating into English is the awkward case:
 * there is no source that is obviously right, so the phone's own language is used when it is a
 * Latin-script language, and French otherwise. The caller checks whether the answer came back
 * unchanged, which is how a wrong default becomes a plain sentence instead of a false result.
 */
internal fun defaultSourceFor(target: String, deviceLanguage: String): String {
    if (target != "en") return "en"
    return if (deviceLanguage != "en" && deviceLanguage in LATIN_SCRIPT_LANGUAGES) deviceLanguage else "fr"
}

/** Languages written in Latin script that the engine can translate from. */
private val LATIN_SCRIPT_LANGUAGES = setOf(
    "af", "ca", "cs", "cy", "da", "de", "es", "et", "fi", "fr", "ga", "hr", "hu", "id", "is",
    "it", "lt", "lv", "ms", "mt", "nl", "no", "pl", "pt", "ro", "sk", "sl", "sq", "sv", "sw",
    "tl", "tr", "vi"
)
