package com.example

import com.example.voice.WakeWordMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WakeWordMatcherTest {

    @Test
    fun `matches exact wake word alone`() {
        val result = WakeWordMatcher.matchWakePhrase(listOf("Myra"))
        assertNotNull(result)
        assertEquals("Myra", result?.matchedWakeWord)
        assertEquals("", result?.trailingCommand)
    }

    @Test
    fun `extracts trailing command in Banglish or English`() {
        val result = WakeWordMatcher.matchWakePhrase(
            listOf("Hey Myra WhatsApp khulo toh")
        )
        assertNotNull(result)
        assertEquals("WhatsApp khulo toh", result?.trailingCommand)
    }

    @Test
    fun `matches phonetic variant in secondary hypothesis`() {
        val result = WakeWordMatcher.matchWakePhrase(
            listOf("my raw call mom", "Mayra call mom")
        )
        assertNotNull(result)
        assertEquals("Mayra", result?.matchedWakeWord)
        assertEquals("call mom", result?.trailingCommand)
    }

    @Test
    fun `matches Bengali and Devanagari wake variants`() {
        val bengali = WakeWordMatcher.matchWakePhrase(listOf("মায়রা কি করছো"))
        assertNotNull(bengali)
        assertEquals("কি করছো", bengali?.trailingCommand)

        val devanagari = WakeWordMatcher.matchWakePhrase(listOf("मायरा गाना चलाओ"))
        assertNotNull(devanagari)
        assertEquals("गाना चलाओ", devanagari?.trailingCommand)
    }

    @Test
    fun `ignores unrelated speech without wake word`() {
        val result = WakeWordMatcher.matchWakePhrase(
            listOf("Good morning how is the weather today")
        )
        assertNull(result)
    }
}
