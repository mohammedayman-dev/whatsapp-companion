package com.wa.beastclient.domain.translate

import com.google.mlkit.nl.translate.TranslateLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The source language now comes from the letters, not from ML Kit's identifier. These pin the four
 * shapes a message can have (one script, Latin, several scripts, no letters) and what each one is
 * allowed to claim.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ScriptLanguageTest {

    @Test
    fun `arabic letters mean arabic`() {
        assertEquals(ScriptGuess.Certain("ar"), guessScriptLanguage("إزيك يا صاحبي، عامل إيه النهاردة؟"))
    }

    @Test
    fun `cyrillic letters mean russian`() {
        assertEquals(ScriptGuess.Certain("ru"), guessScriptLanguage("Привет, как дела сегодня?"))
    }

    @Test
    fun `latin letters name no language`() {
        assertEquals(ScriptGuess.Latin, guessScriptLanguage("see you tomorrow morning"))
    }

    @Test
    fun `two scripts with neither dominant is mixed`() {
        assertEquals(ScriptGuess.Mixed, guessScriptLanguage("hello مرحبا"))
    }

    @Test
    fun `digits and emoji have no language in them`() {
        assertEquals(ScriptGuess.NoLetters, guessScriptLanguage("12345 😀🎉 6.75"))
    }

    @Test
    fun `a short latin word inside an arabic sentence stays arabic`() {
        assertEquals(ScriptGuess.Certain("ar"), guessScriptLanguage("هبعتلك الـ ok بعد شوية إن شاء الله"))
    }

    @Test
    fun `arabic text into english translates from arabic`() {
        val plan = planTranslation("إزيك", target = "en", guess = ScriptGuess.Certain("ar"), deviceLanguage = "ar")
        assertEquals(TranslationPlan.Translate(source = TranslateLanguage.ARABIC, target = "en"), plan)
    }

    @Test
    fun `arabic text with arabic as the target needs no translation`() {
        val plan = planTranslation("إزيك", target = "ar", guess = ScriptGuess.Certain("ar"), deviceLanguage = "ar")
        assertEquals(TranslationPlan.AlreadyThere("ar"), plan)
    }

    @Test
    fun `latin text into arabic translates from english`() {
        val plan = planTranslation("good morning", target = "ar", guess = ScriptGuess.Latin, deviceLanguage = "ar")
        assertEquals(TranslationPlan.Translate(source = TranslateLanguage.ENGLISH, target = "ar"), plan)
    }

    @Test
    fun `latin text into english still gets an attempt from a language that is not the target`() {
        val plan = planTranslation("bonjour tout le monde", target = "en", guess = ScriptGuess.Latin, deviceLanguage = "ar")
        assertEquals(TranslationPlan.Translate(source = TranslateLanguage.FRENCH, target = "en"), plan)
    }

    @Test
    fun `the language the user picked is the one used`() {
        val plan = planTranslation("good morning", target = "fr", guess = ScriptGuess.Latin, deviceLanguage = "ar")
        assertEquals(TranslationPlan.Translate(source = TranslateLanguage.ENGLISH, target = "fr"), plan)
    }

    @Test
    fun `text with no letters has nothing to translate`() {
        assertEquals(TranslationPlan.Empty, planTranslation("12345 😀", target = "ar", guess = ScriptGuess.NoLetters, deviceLanguage = "ar"))
    }

    @Test
    fun `a script the engine cannot translate says so`() {
        val plan = planTranslation("ᚠᚢᚦᚨᚱᚲ", target = "en", guess = ScriptGuess.Certain("xx"), deviceLanguage = "en")
        assertTrue("an unmapped script is named, not guessed", plan is TranslationPlan.Unsupported)
    }
}
