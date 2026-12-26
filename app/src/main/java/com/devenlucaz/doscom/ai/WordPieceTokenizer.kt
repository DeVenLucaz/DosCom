// Required Notice: Copyright (c) 2026 Pruthvi Patole (DeVenLucaz) — DosCom AI Core (https://github.com/DeVenLucaz/DosCom)
// Licensed under the PolyForm Noncommercial License 1.0.0 (see LICENSE-AI-CORE.md).
package com.devenlucaz.doscom.ai

import java.io.BufferedReader
import java.io.File
import java.io.InputStream
import java.text.Normalizer

/**
 * Pure-Kotlin BERT WordPiece tokenizer matching HuggingFace `bert-base-uncased`
 * / `sentence-transformers/all-MiniLM-L6-v2` vocabulary (`vocab.txt`).
 *
 * Produces fixed-length `INT32` `inputIds` and `attentionMask` arrays padded to [seqLen].
 */
class WordPieceTokenizer(
    private val vocab: Map<String, Int>,
    val seqLen: Int = DEFAULT_SEQ_LEN
) {

    data class TokenizedInput(
        val inputIds: IntArray,
        val attentionMask: IntArray
    )

    companion object {
        const val DEFAULT_SEQ_LEN = 32
        private const val MAX_WORD_CHARS = 100

        fun fromFile(file: File, seqLen: Int = DEFAULT_SEQ_LEN): WordPieceTokenizer {
            file.bufferedReader(Charsets.UTF_8).use { reader ->
                return fromReader(reader, seqLen)
            }
        }

        fun fromStream(stream: InputStream, seqLen: Int = DEFAULT_SEQ_LEN): WordPieceTokenizer {
            stream.bufferedReader(Charsets.UTF_8).use { reader ->
                return fromReader(reader, seqLen)
            }
        }

        fun fromReader(reader: BufferedReader, seqLen: Int = DEFAULT_SEQ_LEN): WordPieceTokenizer {
            val map = LinkedHashMap<String, Int>(32768)
            var index = 0
            reader.forEachLine { line ->
                val token = line.trimEnd('\r', '\n')
                if (token.isNotEmpty() || index == 0) {
                    map[token] = index
                }
                index++
            }
            return WordPieceTokenizer(map, seqLen)
        }
    }

    private val padId: Int = vocab["[PAD]"] ?: 0
    private val unkId: Int = vocab["[UNK]"] ?: 100
    private val clsId: Int = vocab["[CLS]"] ?: 101
    private val sepId: Int = vocab["[SEP]"] ?: 102

    fun vocabSize(): Int = vocab.size

    fun tokenize(text: String): TokenizedInput {
        val wordIds = ArrayList<Int>(seqLen)
        for (word in basicTokenize(text)) {
            if (word.length > MAX_WORD_CHARS) {
                wordIds.add(unkId)
                continue
            }
            var start = 0
            var isBad = false
            val subIds = ArrayList<Int>(4)
            while (start < word.length) {
                var end = word.length
                var found: Int? = null
                while (start < end) {
                    val piece = if (start == 0) {
                        word.substring(start, end)
                    } else {
                        "##" + word.substring(start, end)
                    }
                    val hit = vocab[piece]
                    if (hit != null) {
                        found = hit
                        break
                    }
                    end--
                }
                if (found == null) {
                    isBad = true
                    break
                }
                subIds.add(found)
                start = end
            }
            if (isBad) {
                wordIds.add(unkId)
            } else {
                wordIds.addAll(subIds)
            }
        }

        val maxBodyTokens = (seqLen - 2).coerceAtLeast(1)
        val count = minOf(wordIds.size, maxBodyTokens)
        val inputIds = IntArray(seqLen) { padId }
        val attentionMask = IntArray(seqLen) { 0 }

        inputIds[0] = clsId
        attentionMask[0] = 1
        for (i in 0 until count) {
            inputIds[i + 1] = wordIds[i]
            attentionMask[i + 1] = 1
        }
        inputIds[count + 1] = sepId
        attentionMask[count + 1] = 1

        return TokenizedInput(inputIds = inputIds, attentionMask = attentionMask)
    }

    internal fun basicTokenize(text: String): List<String> {
        val lower = text.lowercase()
        val sb = StringBuilder(lower.length + 16)
        for (i in lower.indices) {
            val ch = lower[i]
            val cp = ch.code
            if (cp == 0 || cp == 0xFFFD) continue
            val type = Character.getType(ch)
            if (type == Character.CONTROL.toInt() || type == Character.FORMAT.toInt()) {
                if (ch == '\t' || ch == '\n' || ch == '\r') sb.append(' ')
                continue
            }
            if (type == Character.SPACE_SEPARATOR.toInt()) {
                sb.append(' ')
                continue
            }
            val decomposed = Normalizer.normalize(ch.toString(), Normalizer.Form.NFD)
            for (j in decomposed.indices) {
                val d = decomposed[j]
                if (Character.getType(d) == Character.NON_SPACING_MARK.toInt()) continue
                if (isCjk(d) || isPunctuation(d)) {
                    sb.append(' ').append(d).append(' ')
                } else {
                    sb.append(d)
                }
            }
        }
        val result = ArrayList<String>(16)
        var tokenStart = -1
        for (i in 0..sb.length) {
            val isSpace = i == sb.length || sb[i] == ' '
            if (isSpace) {
                if (tokenStart >= 0) {
                    result.add(sb.substring(tokenStart, i))
                    tokenStart = -1
                }
            } else if (tokenStart < 0) {
                tokenStart = i
            }
        }
        return result
    }

    private fun isCjk(ch: Char): Boolean {
        val cp = ch.code
        return (cp in 0x4E00..0x9FFF) ||
            (cp in 0x3400..0x4DBF) ||
            (cp in 0xF900..0xFAFF)
    }

    private fun isPunctuation(ch: Char): Boolean {
        val cp = ch.code
        if (cp in 33..47 || cp in 58..64 || cp in 91..96 || cp in 123..126) return true
        return when (Character.getType(ch)) {
            Character.CONNECTOR_PUNCTUATION.toInt(),
            Character.DASH_PUNCTUATION.toInt(),
            Character.START_PUNCTUATION.toInt(),
            Character.END_PUNCTUATION.toInt(),
            Character.INITIAL_QUOTE_PUNCTUATION.toInt(),
            Character.FINAL_QUOTE_PUNCTUATION.toInt(),
            Character.OTHER_PUNCTUATION.toInt() -> true
            else -> false
        }
    }
}
