package com.github.hamfer.bracketblock.listeners.lang

import com.github.hamfer.bracketblock.listeners.BraceListenerFactory
import com.intellij.testFramework.fixtures.BasePlatformTestCase

/**
 * Load test for the 10,000 line Java sample under test/resources/load.
 * Measures the first PSI index build and repeated caret-move lookups; the
 * cached path must stay fast and resolve the same pairs as a fresh listener.
 */
class JavaLargeFileLoadTest : BasePlatformTestCase() {

    private val sampleName = "LargeSample.java"

    private fun sampleText(): String =
        javaClass.getResourceAsStream("/load/$sampleName")
            ?.bufferedReader()?.use { it.readText() }
            ?: fail("Missing load resource /load/$sampleName") as Nothing

    fun testLargeJavaSampleHas10000LinesAndResolvesFast() {
        val text = sampleText()
        assertEquals("load sample must be exactly 10,000 lines", 10_000, text.lines().size - 1)

        myFixture.configureByText(sampleName, text)
        val editor = myFixture.editor
        val file = myFixture.file
        val listener = BraceListenerFactory.createListener(editor, file)
        assertTrue(
            "load sample should use the Java listener",
            listener.javaClass.simpleName == "JavaBraceListener"
        )

        // Pick caret positions inside nested blocks spread through the file.
        val targets = listOf(
            text.indexOf("total += values.getOrDefault(item, 1);"),
            text.indexOf("case 'A':"),
            text.indexOf("return message.length()"),
            text.lastIndexOf("total += item.length();")
        )
        targets.forEach { assertTrue("target offset should exist", it > 0) }

        // Make sure the first (index-building) lookup works and is not the lag path.
        val firstPair = listener.findClosestBracePair(targets.first())
        assertNotNull("first caret inside the large file should highlight a block", firstPair)

        // Repeated lookups on the same document must hit the cached index.
        val cachedStart = System.nanoTime()
        repeat(200) { i ->
            val offset = targets[i % targets.size]
            val pair = listener.findClosestBracePair(offset)
            assertNotNull("cached load lookup $i at $offset should resolve a pair", pair)
        }
        val cachedMs = (System.nanoTime() - cachedStart) / 1_000_000
        // Peak single lookup latency after the cache is warm.
        var worstNs = 0L
        var totalNs = 0L
        repeat(2000) { i ->
            val at = targets[i % targets.size]
            val start = System.nanoTime()
            listener.findClosestBracePair(at)
            val elapsed = System.nanoTime() - start
            totalNs += elapsed
            if (elapsed > worstNs) worstNs = elapsed
        }
        val avgMs = totalNs / 2000.0 / 1_000_000.0
        println("LARGE_JAVA_LOAD avg_lookup_ms=$avgMs worst_lookup_ms=${worstNs / 1_000_000.0}")

        // A fresh listener on the same document should resolve identical bounds for
        // the last target; this also checks cache correctness against a rebuild.
        val fresh = BraceListenerFactory.createListener(editor, file)
        val lastOffset = targets.last()
        val expected = fresh.findClosestBracePair(lastOffset)
        val cached = listener.findClosestBracePair(lastOffset)
        assertNotNull(expected)
        assertNotNull(cached)
        assertEquals(expected!!.leftBrace.text, cached!!.leftBrace.text)
        assertEquals(expected.rightBrace.text, cached.rightBrace.text)
        assertEquals(expected.leftBrace.offset, cached.leftBrace.offset)
        assertEquals(expected.rightBrace.offset, cached.rightBrace.offset)

        println("LARGE_JAVA_LOAD cached_200_lookups_ms=$cachedMs")
        assertTrue(
            "200 cached caret lookups on 10k-line file took ${cachedMs}ms; expected under 2000ms",
            cachedMs < 2000
        )
    }

    fun testEditingLargeFileRebuildsIndexCorrectly() {
        val text = sampleText()
        myFixture.configureByText(sampleName, text)
        val editor = myFixture.editor
        val file = myFixture.file
        val listener = BraceListenerFactory.createListener(editor, file)

        val marker = "total += values.getOrDefault(item, 1);"
        val offset = text.indexOf(marker)
        assertNotNull(listener.findClosestBracePair(offset + marker.length / 2))

        // Insert a new block near the caret and make sure the edited document is indexed.
        val insert = "int inserted() { return 42; }\n"
        val insertAt = text.indexOf("public class LargeSample {") + "public class LargeSample {\n".length
        com.intellij.openapi.command.WriteCommandAction.runWriteCommandAction(project) {
            editor.document.insertString(insertAt, insert)
        }

        val insertedCaret = insertAt + insert.indexOf("return 42")
        val pair = listener.findClosestBracePair(insertedCaret)
        assertNotNull("edited large file should resolve the inserted method body", pair)
        assertEquals("{", pair!!.leftBrace.text)
        assertEquals("}", pair.rightBrace.text)
    }
}
