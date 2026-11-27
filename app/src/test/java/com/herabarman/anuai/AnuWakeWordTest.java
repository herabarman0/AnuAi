package com.herabarman.anuai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.herabarman.anuai.voice.wakeword.WakeWordMatcher;
import org.junit.Test;

public class AnuWakeWordTest {

    @Test
    public void matchesEnglishWakeWordsAndExtractsCommand() {
        WakeWordMatcher.MatchResult res1 = WakeWordMatcher.check("Anu open youtube");
        assertTrue(res1.woken);
        assertEquals("anu", res1.matchedName);
        assertEquals("open youtube", res1.remainingCommand);

        WakeWordMatcher.MatchResult res2 = WakeWordMatcher.check("Anamika, wifi on");
        assertTrue(res2.woken);
        assertEquals("anamika", res2.matchedName);
        assertEquals("wifi on", res2.remainingCommand);

        WakeWordMatcher.MatchResult res3 = WakeWordMatcher.check("Maya");
        assertTrue(res3.woken);
        assertEquals("maya", res3.matchedName);
        assertEquals("", res3.remainingCommand);
    }

    @Test
    public void matchesBengaliWakeWords() {
        WakeWordMatcher.MatchResult res = WakeWordMatcher.check("অনামিকা ওয়াইফাই চালু করো");
        assertTrue(res.woken);
        assertEquals("অনামিকা", res.matchedName);
        assertEquals("ওয়াইফাই চালু করো", res.remainingCommand);
    }

    @Test
    public void ignoresUnrelatedSpeech() {
        WakeWordMatcher.MatchResult res = WakeWordMatcher.check("hello world");
        assertFalse(res.woken);
    }
}
