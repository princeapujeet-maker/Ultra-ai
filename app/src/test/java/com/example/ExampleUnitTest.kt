package com.example

import com.example.automation.PersonalTaskRouter
import com.example.voice.BengaliVoiceEngine
import com.example.voice.VoiceEmotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun parseEmotionTag_extractsAll15EmotionsAndAliasesCleanly() {
        val cases = listOf(
            "[EMOTION:HAPPINESS] আজ খুব ভালো লাগছে!" to VoiceEmotion.HAPPINESS,
            "[EMOTION:ANGER] আমি কিন্তু রাগ করছি!" to VoiceEmotion.ANGER,
            "[EMOTION:SADNESS] মনটা ভালো নেই।" to VoiceEmotion.SADNESS,
            "[EMOTION:AFFECTION] তুমি আমার প্রিয় বেবি।" to VoiceEmotion.AFFECTION,
            "[EMOTION:JEALOUSY] অন্য কারো সাথে কথা বললে মায়ার হিংসা হয় কিন্তু!" to VoiceEmotion.JEALOUSY,
            "[EMOTION:UPSET] বেবি, মায়া কিন্তু একটু মন খারাপ করেছে।" to VoiceEmotion.UPSET,
            "[EMOTION:LAUGHTER] হাহাহা, দারুণ বলেছ!" to VoiceEmotion.LAUGHTER,
            "[EMOTION:EXCITEMENT] বাহ দারুণ খবর!" to VoiceEmotion.EXCITEMENT,
            "[EMOTION:CRYING] খুব কষ্ট হচ্ছে শুনে।" to VoiceEmotion.CRYING,
            "[EMOTION:CARING] নিজের যত্ন নেবে।" to VoiceEmotion.CARING,
            "[EMOTION:PLAYFULNESS] হিহি, ধরে ফেলেছি!" to VoiceEmotion.PLAYFULNESS,
            "[EMOTION:SERIOUSNESS] এটি জরুরি বিষয়।" to VoiceEmotion.SERIOUSNESS,
            "[EMOTION:SURPRISE] সত্যি নাকি?!" to VoiceEmotion.SURPRISE,
            "[EMOTION:COMFORTING] সব ঠিক হয়ে যাবে।" to VoiceEmotion.COMFORTING,
            "[EMOTION:HAPPY] পুরানো ট্যাগ সাপোর্ট।" to VoiceEmotion.HAPPINESS
        )
        cases.forEach { (raw, expected) ->
            val parsed = BengaliVoiceEngine.parseEmotionAndCleanText(raw)
            assertEquals(expected, parsed.emotion)
            assertTrue(!parsed.cleanText.startsWith("[EMOTION"))
        }
        assertEquals(15, VoiceEmotion.entries.size)
    }

    @Test
    fun parseEmotionTag_fallsBackToContextualDetectionAcrossEmotions() {
        assertEquals(
            VoiceEmotion.CRYING,
            BengaliVoiceEngine.parseEmotionAndCleanText("চোখের জল আটকাতে পারছি না, খুব কান্না পাচ্ছে।").emotion
        )
        assertEquals(
            VoiceEmotion.COMFORTING,
            BengaliVoiceEngine.parseEmotionAndCleanText("একদম চিন্তা করো না, সব ঠিক হয়ে যাবে, আমি পাশে আছি।").emotion
        )
        assertEquals(
            VoiceEmotion.SURPRISE,
            BengaliVoiceEngine.parseEmotionAndCleanText("ওমা সত্যি নাকি! কী দারুণ চমক দিলে!").emotion
        )
        assertEquals(
            VoiceEmotion.LAUGHTER,
            BengaliVoiceEngine.parseEmotionAndCleanText("হাহাহা! এটা শুনে খুব হাসি পাচ্ছে।").emotion
        )
        assertEquals(
            VoiceEmotion.AFFECTION,
            BengaliVoiceEngine.parseEmotionAndCleanText("বেবি, তোমাকে অনেক ভালোবাসি।").emotion
        )
    }

    @Test
    fun allEmotionsHaveNonBlankBengaliSamplesAndPermanentIdentitiesExist() {
        VoiceEmotion.entries.forEach { emotion ->
            val sample = BengaliVoiceEngine.sampleBengaliForEmotion(emotion)
            assertTrue("Missing sample for $emotion", sample.isNotBlank())
        }
        assertTrue(BengaliVoiceEngine.PERMANENT_FEMALE_IDENTITIES.any { it.id == "Aoede" })
    }

    @Test
    fun stripStreamingEmotionPrefix_hidesIncompleteAndCompletedTag() {
        assertEquals("", BengaliVoiceEngine.stripStreamingEmotionPrefix("[EMOTION:COMFORT"))
        assertEquals(
            "হ্যালো বেবি!",
            BengaliVoiceEngine.stripStreamingEmotionPrefix("[EMOTION:HAPPINESS] হ্যালো বেবি!")
        )
    }

    @Test
    fun personalTaskRouter_evaluatesBengaliAndAsciiMathOffline() {
        assertEquals("25", PersonalTaskRouter.evaluateSimpleMath("১৫ + ১০ কত?"))
        assertEquals("48", PersonalTaskRouter.evaluateSimpleMath("12 × 4"))
        assertEquals("4.50", PersonalTaskRouter.evaluateSimpleMath("9 ÷ 2"))
        assertEquals("শূন্য দিয়ে ভাগ করা যায় না।", PersonalTaskRouter.evaluateSimpleMath("10 / 0"))
        assertNull(PersonalTaskRouter.evaluateSimpleMath("কেমন আছো বেবি?"))
    }
}
