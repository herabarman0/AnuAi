package com.herabarman.anuai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.herabarman.anuai.ai.llm.OfflineModelManager;
import com.herabarman.anuai.automation.system.DeviceActionHelper;
import com.herabarman.anuai.voice.tts.FemaleVoiceManager;
import java.util.List;
import org.junit.Test;

public class AnuBrainHelpersTest {

    @Test
    public void normalizesBengaliDigitsCorrectly() {
        assertEquals("01712345678", DeviceActionHelper.normalizeBengaliDigits("০১৭১২৩৪৫৬৭৮"));
    }

    @Test
    public void transliteratesBengaliNameToLatin() {
        assertEquals("rhim", DeviceActionHelper.transliterateBengaliToLatin("রহিম"));
        assertEquals("hira", DeviceActionHelper.transliterateBengaliToLatin("হীরা"));
    }

    @Test
    public void cleansSpeechSymbolsWithoutManglingText() {
        String cleaned = FemaleVoiceManager.cleanForSpeech("● প্রস্তুত ✓ — https://example.com হ্যালো অণু");
        assertFalse(cleaned.contains("●"));
        assertFalse(cleaned.contains("✓"));
        assertFalse(cleaned.contains("https://"));
        assertEquals("প্রস্তুত , হ্যালো অণু", cleaned);
    }

    @Test
    public void modelCatalogContainsValidEntries() {
        List<OfflineModelManager.ModelCatalogItem> catalog = OfflineModelManager.getCatalog();
        assertTrue(catalog.size() >= 4);
        for (OfflineModelManager.ModelCatalogItem item : catalog) {
            assertFalse(item.title.trim().isEmpty());
            assertFalse(item.repoId.trim().isEmpty());
        }
    }

    @Test
    public void handlesHlwAndGreetingsWithoutHittingTinyModel() {
        String bnReply = com.herabarman.anuai.ai.llm.LocalLlmEngine
                .matchQuickConversationalReply("hlw", null, false);
        assertTrue(bnReply != null && bnReply.contains("অণু"));

        String enReply = com.herabarman.anuai.ai.llm.LocalLlmEngine
                .matchQuickConversationalReply("hlw anu!", null, true);
        assertTrue(enReply != null && enReply.contains("Anu"));

        String banglishReply = com.herabarman.anuai.ai.llm.LocalLlmEngine
                .matchQuickConversationalReply("kmn acho?", null, false);
        assertTrue(banglishReply != null && banglishReply.contains("বস"));
    }

    @Test
    public void normalizesChatShorthandAndBlocksUnrequestedCodeHallucinations() {
        assertEquals("hello how are you",
                com.herabarman.anuai.ai.llm.LocalLlmEngine.normalizeChatInput("hlw hw r u"));

        String pythonHallucination = "```python\ndef hlw():\n    print('Hello World')\n```";
        assertEquals(null,
                com.herabarman.anuai.ai.llm.LocalLlmEngine.sanitizeLlmOutput(pythonHallucination, false));

        String rawCodeHallucination = "def hlw(x):\n    return x + 1;";
        assertEquals(null,
                com.herabarman.anuai.ai.llm.LocalLlmEngine.sanitizeLlmOutput(rawCodeHallucination, false));

        String cleanProse = "Anu: Hello! I am doing great today.<|im_end|>\nUser: bye";
        assertEquals("Hello! I am doing great today.",
                com.herabarman.anuai.ai.llm.LocalLlmEngine.sanitizeLlmOutput(cleanProse, false));
    }

    @Test
    public void respondsWithBossMoodAndDeveloperHeraBarmanInfo() {
        String bnHlw = com.herabarman.anuai.ai.llm.LocalLlmEngine
                .matchQuickConversationalReply("hlw", null, false);
        assertTrue(bnHlw != null && bnHlw.contains("বস"));

        String enHlw = com.herabarman.anuai.ai.llm.LocalLlmEngine
                .matchQuickConversationalReply("hlw", null, true);
        assertTrue(enHlw != null && enHlw.contains("Boss"));

        String devReply = com.herabarman.anuai.ai.llm.LocalLlmEngine
                .matchQuickConversationalReply("তোমাকে কে বানিয়েছে?", null, false);
        assertTrue(devReply != null && devReply.contains("Hera Barman") && devReply.contains("luckyhera0"));
    }

    @Test
    public void handGestureAnalyzerDetectsSkinAndSwipes() {
        assertTrue(com.herabarman.anuai.vision.HandGestureAnalyzer.isSkinTone(205, 150, 120));
        assertFalse(com.herabarman.anuai.vision.HandGestureAnalyzer.isSkinTone(20, 30, 180));

        com.herabarman.anuai.vision.HandGestureAnalyzer analyzer = new com.herabarman.anuai.vision.HandGestureAnalyzer();
        analyzer.evaluateMotion(0.30f, 0.50f, 0.08f, 1000L);
        com.herabarman.anuai.vision.HandGestureAnalyzer.GestureEvent ev =
                analyzer.evaluateMotion(0.65f, 0.50f, 0.08f, 1250L);
        assertEquals(com.herabarman.anuai.vision.HandGestureAnalyzer.GestureEvent.SWIPE_RIGHT, ev);
    }

    @Test
    public void normalizesBossForTtsWithoutBreakingSitVerb() {
        String googleTts = FemaleVoiceManager.cleanForSpeech("হ্যাঁ বস, আমি বসে আছি।", true);
        assertEquals("হ্যাঁ Boss, আমি বসে আছি।", googleTts);

        String fallbackTts = FemaleVoiceManager.cleanForSpeech("হ্যাঁ বস, শুনছি!", false);
        assertEquals("হ্যাঁ বস্\u200C, শুনছি!", fallbackTts);
    }

    @Test
    public void recognizesStopSpeakingVoiceCommands() {
        assertTrue(com.herabarman.anuai.ai.brain.AnuBrain.isStopSpeechCommand("অণু চুপ করো"));
        assertTrue(com.herabarman.anuai.ai.brain.AnuBrain.isStopSpeechCommand("থামো"));
        assertTrue(com.herabarman.anuai.ai.brain.AnuBrain.isStopSpeechCommand("stop talking"));
        assertFalse(com.herabarman.anuai.ai.brain.AnuBrain.isStopSpeechCommand("ইউটিউব খোলো"));
    }

    @Test
    public void handlesMultiWordBengaliGreetingsNaturally() {
        String reply = com.herabarman.anuai.ai.llm.LocalLlmEngine
                .matchQuickConversationalReply("হ্যালো অণু কেমন আছো তুমি", null, false);
        assertTrue(reply != null && reply.contains("বস"));
    }

    @Test
    public void wakeWordHandlesBengaliCaseSuffixesCleanly() {
        com.herabarman.anuai.voice.wakeword.WakeWordMatcher.MatchResult res =
                com.herabarman.anuai.voice.wakeword.WakeWordMatcher.check("অণুকে ইউটিউব খুলে দে");
        assertTrue(res.woken);
        assertEquals("ইউটিউব খুলে দে", res.remainingCommand);
    }

    @Test
    public void modelCatalogSanitizesDistinctFileNames() {
        List<OfflineModelManager.ModelCatalogItem> catalog = OfflineModelManager.getCatalog();
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (OfflineModelManager.ModelCatalogItem item : catalog) {
            assertFalse(item.id.trim().isEmpty());
            assertTrue(ids.add(item.id));
        }
    }
}
