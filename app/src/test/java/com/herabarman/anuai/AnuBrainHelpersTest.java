package com.herabarman.anuai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.herabarman.anuai.ai.brain.AnuBrain;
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

    @Test
    public void callIntentIgnoresPastTenseQuestionsAndInvalidTargets() {
        AnuBrain.ParsedIntent past = AnuBrain.analyzeIntent("আমি আগে রহিমকে কল করেছিলাম");
        assertEquals(AnuBrain.IntentType.CHAT, past.type);

        AnuBrain.ParsedIntent question = AnuBrain.analyzeIntent("তুমি কি কল করতে পারো?");
        assertEquals(AnuBrain.IntentType.CHAT, question.type);

        AnuBrain.ParsedIntent negated = AnuBrain.analyzeIntent("রহিমকে কল করো না");
        assertEquals(AnuBrain.IntentType.CHAT, negated.type);

        AnuBrain.ParsedIntent selfPronoun = AnuBrain.analyzeIntent("আমাকে কল করো");
        assertEquals(AnuBrain.IntentType.CALL_CONTACT, selfPronoun.type);
        assertEquals("", selfPronoun.target);

        AnuBrain.ParsedIntent valid = AnuBrain.analyzeIntent("রহিমকে একটু কল দাও");
        assertEquals(AnuBrain.IntentType.CALL_CONTACT, valid.type);
        assertEquals("রহিম", valid.target);
    }

    @Test
    public void youtubeIntentSeparatesOpenChatClickAndSearch() {
        AnuBrain.ParsedIntent openOnly = AnuBrain.analyzeIntent("ইউটিউব খুলে দাও");
        assertEquals(AnuBrain.IntentType.OPEN_APP, openOnly.type);
        assertEquals("youtube", openOnly.target);

        AnuBrain.ParsedIntent aboutQuestion = AnuBrain.analyzeIntent("ইউটিউব নিয়ে কিছু বলো");
        assertEquals(AnuBrain.IntentType.CHAT, aboutQuestion.type);

        AnuBrain.ParsedIntent singQuestion = AnuBrain.analyzeIntent("তুমি কি গান গাইতে পারো?");
        assertEquals(AnuBrain.IntentType.CHAT, singQuestion.type);

        AnuBrain.ParsedIntent clickFirst = AnuBrain.analyzeIntent("ইউটিউবে প্রথম ভিডিওটা ক্লিক করো");
        assertEquals(AnuBrain.IntentType.CLICK_SCREEN, clickFirst.type);
        assertEquals("প্রথম", clickFirst.target);

        AnuBrain.ParsedIntent playSong = AnuBrain.analyzeIntent("অরিজিৎ সিং এর গান শোনাও");
        assertEquals(AnuBrain.IntentType.PLAY_MEDIA, playSong.type);
        assertTrue(playSong.target.contains("অরিজিৎ সিং"));
    }

    @Test
    public void facebookScrollAndWordBoundariesWorkAccurately() {
        AnuBrain.ParsedIntent fbScroll = AnuBrain.analyzeIntent("ফেসবুকে নিচে স্ক্রল করো");
        assertEquals(AnuBrain.IntentType.SCROLL_OR_SWIPE, fbScroll.type);
        assertTrue(fbScroll.flag);

        AnuBrain.ParsedIntent instagramOpen = AnuBrain.analyzeIntent("open instagram");
        assertEquals(AnuBrain.IntentType.OPEN_APP, instagramOpen.type);
        assertEquals("instagram", instagramOpen.target);

        AnuBrain.ParsedIntent backgroundChat = AnuBrain.analyzeIntent("ব্যাকগ্রাউন্ড কালার কেমন");
        assertEquals(AnuBrain.IntentType.CHAT, backgroundChat.type);

        assertTrue(AnuBrain.isDirectDeviceControlCommand("নিচে স্ক্রল করো"));
        assertTrue(AnuBrain.isDirectDeviceControlCommand("ব্যাক করো"));
        assertFalse(AnuBrain.isDirectDeviceControlCommand("আজকের আবহাওয়া কেমন"));
    }
}
