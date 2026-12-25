package com.devenlucaz.doscom.ai

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.StringReader

class WordPieceTokenizerTest {

    private fun sampleTokenizer(seqLen: Int = 12): WordPieceTokenizer {
        val vocabLines = listOf(
            "[PAD]", "[UNK]", "[CLS]", "[SEP]",
            "turn", "on", "the", "flash", "##light",
            "cafe", "bat", "##tery", "hello", "world", "!"
        )
        return WordPieceTokenizer.fromReader(BufferedReader(StringReader(vocabLines.joinToString("\n"))), seqLen)
    }

    @Test
    fun splitsSubwordsPunctuationAndStripsDiacritics() {
        val tok = sampleTokenizer(seqLen = 10)
        val encoded = tok.tokenize("Turn ON Café flashlight!")

        // Expected tokens: [CLS], turn, on, cafe, flash, ##light, !, [SEP], [PAD], [PAD]
        assertArrayEquals(intArrayOf(2, 4, 5, 9, 7, 8, 14, 3, 0, 0), encoded.inputIds)
        assertArrayEquals(intArrayOf(1, 1, 1, 1, 1, 1, 1, 1, 0, 0), encoded.attentionMask)
    }

    @Test
    fun unknownWordsMapCleanlyAndTruncatesToSeqLen() {
        val tok = sampleTokenizer(seqLen = 6)
        val encoded = tok.tokenize("turn zzzzzzzzz battery world hello extra")

        // Max body tokens = 4 => [CLS], turn, [UNK], bat, ##tery, [SEP]
        assertEquals(6, encoded.inputIds.size)
        assertEquals(2, encoded.inputIds[0])
        assertEquals(4, encoded.inputIds[1])
        assertEquals(1, encoded.inputIds[2])
        assertEquals(10, encoded.inputIds[3])
        assertEquals(11, encoded.inputIds[4])
        assertEquals(3, encoded.inputIds[5])
        assertTrue(encoded.attentionMask.all { it == 1 })
    }
}
