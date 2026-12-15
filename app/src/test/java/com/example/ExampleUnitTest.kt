package com.example

import com.example.voice.BengaliVoiceEngine
import com.example.voice.VoiceEmotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun parseEmotionTag_extractsAll11EmotionsAndAliasesCleanly() {
        val cases = listOf(
            "[EMOTION:HAPPINESS] আজ খুব ভালো লাগছে!" to VoiceEmotion.HAPPINESS,
            "[EMOTION:ANGER] আমি কিন্তু রাগ করছি!" to VoiceEmotion.ANGER,
            "[EMOTION:SADNESS] মনটা ভালো নেই।" to VoiceEmotion.SADNESS,
            "[EMOTION:AFFECTION] তুমি আমার প্রিয় বন্ধু।" to VoiceEmotion.AFFECTION,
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
            VoiceEmotion.PLAYFULNESS,
            BengaliVoiceEngine.parseEmotionAndCleanText("হিহি, আজ বেশ মজার দুষ্টুমি হলো!").emotion
        )
        assertEquals(
            VoiceEmotion.AFFECTION,
            BengaliVoiceEngine.parseEmotionAndCleanText("জ্যোৎস্না রাতের মিষ্টি একটা গল্প শুনাই তোমাকে।").emotion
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
            "হ্যালো বন্ধু!",
            BengaliVoiceEngine.stripStreamingEmotionPrefix("[EMOTION:HAPPINESS] হ্যালো বন্ধু!")
        )
    }
}
