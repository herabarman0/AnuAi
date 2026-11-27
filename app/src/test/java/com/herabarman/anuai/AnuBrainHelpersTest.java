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
}
