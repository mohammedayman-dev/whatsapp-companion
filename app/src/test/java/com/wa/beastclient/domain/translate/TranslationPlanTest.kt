package com.wa.beastclient.domain.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What translating one message should do, decided before any model is touched.
 *
 * What breaks quietly here: a phone set to Arabic reading an English message as Arabic (the bug
 * that made translation look broken), a message already in the target language being "translated"
 * into itself, and an unsupported language being handed to the engine anyway.
 */
class TranslationPlanTest {

    @Test
    fun `the message's own language is the source, not the phone's`() {
        val plan = planTranslation(
            text = "Good morning, see you at nine",
            target = "ar",
            guess = ScriptGuess.Latin,
            deviceLanguage = "ar"
        )

        assertEquals(TranslationPlan.Translate(source = "en", target = "ar"), plan)
    }

    @Test
    fun `a message already in the target language says so`() {
        val plan = planTranslation(
            text = "صباح الخير",
            target = "ar",
            guess = ScriptGuess.Certain("ar"),
            deviceLanguage = "ar"
        )

        assertEquals(TranslationPlan.AlreadyThere("ar"), plan)
    }

    @Test
    fun `an unsupported language is named instead of being forced through the engine`() {
        val plan = planTranslation(
            text = "Kaixo mundua",
            target = "en",
            guess = ScriptGuess.Certain("xx"),
            deviceLanguage = "en"
        )

        assertTrue("no ML Kit model exists for that tag, so the user has to be told", plan is TranslationPlan.Unsupported)
    }

    @Test
    fun `latin letters translate from english into another language`() {
        val plan = planTranslation(
            text = "ok",
            target = "ar",
            guess = ScriptGuess.Latin,
            deviceLanguage = "ar"
        )

        assertEquals(TranslationPlan.Translate(source = "en", target = "ar"), plan)
    }

    @Test
    fun `latin letters into english still get an attempt from a source that is not the target`() {
        // There is no honest way to tell an English message from a French one by its letters, so
        // the attempt happens from a language that is not the target, and an answer that comes
        // back unchanged is turned into "could not tell" by the manager.
        val plan = planTranslation(
            text = "bonjour tout le monde",
            target = "en",
            guess = ScriptGuess.Latin,
            deviceLanguage = "ar"
        )

        assertEquals(TranslationPlan.Translate(source = "fr", target = "en"), plan)
    }

    @Test
    fun `a blank body has nothing to translate`() {
        assertEquals(
            TranslationPlan.Empty,
            planTranslation(text = "   ", target = "en", guess = ScriptGuess.NoLetters, deviceLanguage = "ar")
        )
    }
}
