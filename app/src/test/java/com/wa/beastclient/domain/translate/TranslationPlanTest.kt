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
            detectedTag = "en",
            deviceLanguage = "ar"
        )

        assertEquals(TranslationPlan.Translate(source = "en", target = "ar"), plan)
    }

    @Test
    fun `a message already in the target language says so`() {
        val plan = planTranslation(
            text = "صباح الخير",
            target = "ar",
            detectedTag = "ar",
            deviceLanguage = "ar"
        )

        assertEquals(TranslationPlan.AlreadyThere("ar"), plan)
    }

    @Test
    fun `an unsupported language is named instead of being forced through the engine`() {
        val plan = planTranslation(
            text = "Kaixo mundua",
            target = "en",
            detectedTag = "xx",
            deviceLanguage = "en"
        )

        assertTrue("no ML Kit model exists for that tag, so the user has to be told", plan is TranslationPlan.Unsupported)
    }

    @Test
    fun `when detection is unsure the phone's language is the fallback`() {
        val plan = planTranslation(
            text = "ok",
            target = "en",
            detectedTag = null,
            deviceLanguage = "ar"
        )

        assertEquals(TranslationPlan.Translate(source = "ar", target = "en"), plan)
    }

    @Test
    fun `an unsure detection on a phone that speaks the target says it could not tell`() {
        val plan = planTranslation(
            text = "ok",
            target = "ar",
            detectedTag = "und",
            deviceLanguage = "ar"
        )

        assertEquals(TranslationPlan.Undetectable, plan)
    }

    @Test
    fun `a blank body has nothing to translate`() {
        assertEquals(
            TranslationPlan.Empty,
            planTranslation(text = "   ", target = "en", detectedTag = "ar", deviceLanguage = "ar")
        )
    }
}
