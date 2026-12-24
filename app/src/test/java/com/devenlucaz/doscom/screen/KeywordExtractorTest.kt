package com.devenlucaz.doscom.screen

import org.junit.Assert.assertEquals
import org.junit.Test

class KeywordExtractorTest {

    @Test
    fun stripsLocatePhrasesAndPunctuationCleanly() {
        assertEquals("youtube", KeywordExtractor.extractKeywords("find youtube").second)
        assertEquals("search", KeywordExtractor.extractKeywords("where is the search button?").second)
        assertEquals("chrome", KeywordExtractor.extractKeywords("locate my chrome app!").second)
        assertEquals("play store", KeywordExtractor.extractKeywords("show me play store").second)
        assertEquals("", KeywordExtractor.extractKeywords("find").second)
        assertEquals("", KeywordExtractor.extractKeywords("where is it?").second)
    }
}
