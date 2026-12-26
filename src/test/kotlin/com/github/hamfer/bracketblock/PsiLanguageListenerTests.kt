package com.github.hamfer.bracketblock

import com.github.hamfer.bracketblock.listeners.BraceListenerFactory
import com.github.hamfer.bracketblock.listeners.lang.XmlBraceListener
import com.github.hamfer.bracketblock.settings.PreviewSample
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class PsiLanguageListenerTests : BasePlatformTestCase() {

    fun testXmlBodyIsResolvedFromItsPsiElement() {
        val text = "<root><child>body text</child></root>"
        myFixture.configureByText("sample.xml", text)
        val listener = BraceListenerFactory.createListener(myFixture.editor, myFixture.file)
        assertTrue("XML should select its language-specific listener", listener is XmlBraceListener)

        val pair = listener.findClosestBracePair(text.indexOf("body text") + 2)

        assertNotNull("XML body should be detected through the XML PSI tree", pair)
        assertEquals("<child>", pair!!.leftBrace.text)
        assertEquals("</child>", pair.rightBrace.text)
        assertEquals(text.indexOf("<child>"), pair.leftBrace.offset)
        assertEquals(text.indexOf("</child>") + "</child>".length, pair.rightBrace.offset)
    }

    fun testJavaStringLiteralIsFoundFromPsiElement() {
        val text = """class Sample { String value = "hello"; }"""
        myFixture.configureByText(com.intellij.ide.highlighter.JavaFileType.INSTANCE, text)
        val listener = com.github.hamfer.bracketblock.listeners.lang.JavaBraceListener(myFixture.editor, myFixture.file)

        val pair = listener.findClosestBracePair(text.indexOf("hello") + 2)

        assertNotNull("Java string literal PSI should resolve the quoted scope", pair)
        assertEquals("\"", pair!!.leftBrace.text)
        assertEquals(text.indexOf('"'), pair.leftBrace.offset)
        assertEquals(text.lastIndexOf('"') + 1, pair.rightBrace.offset)
    }

    fun testBraceAndQuoteInsideCommentAreNotHighlighted() {
        val text = """// comment line ( braced } and "quoted" text
/* block comment [ bracket ] and 'single' text */
class Sample {
    void run() {
        String real = "value";
    }
}
"""
        myFixture.configureByText(com.intellij.ide.highlighter.JavaFileType.INSTANCE, text)
        val listener = com.github.hamfer.bracketblock.listeners.lang.JavaBraceListener(myFixture.editor, myFixture.file)

        assertNull(
            "brace inside a line comment must not be highlighted",
            listener.findClosestBracePair(text.indexOf("} and") + 1)
        )
        assertNull(
            "quote inside a line comment must not be highlighted",
            listener.findClosestBracePair(text.indexOf("\"quoted\"") + 4)
        )
        assertNull(
            "quote inside a block comment must not be highlighted",
            listener.findClosestBracePair(text.indexOf("'single'") + 3)
        )
        assertNull(
            "bracket inside a block comment must not be highlighted",
            listener.findClosestBracePair(text.indexOf("[ bracket") + 3)
        )
        val real = listener.findClosestBracePair(text.indexOf("value") + 2)
        assertNotNull("real string outside comments should still highlight", real)
        assertEquals("\"", real!!.leftBrace.text)
    }

    fun testAllRequestedLanguagesHaveSamplesAndListeners() {
        val expected = setOf(
            "HTML", "Vue", "XML", "JSON", "Yaml", "TOML", "Python", "React", "PHP", "SQL", "C", "C++",
            "C#", "Rust", "Ruby", "Scala", "CSS", "Go", "Groovy", "Markdown"
        )
        assertTrue(expected.all { language -> PreviewSample.ALL.any { it.displayName == language } })
        assertTrue(expected.all { language ->
            BraceListenerFactory.allSymbolSettings.any { it.displayName == language }
        })
        expected.forEach { language ->
            val sample = PreviewSample.ALL.first { it.displayName == language }
            assertTrue(
                "${sample.fileName} should be packaged",
                javaClass.getResourceAsStream("/sample/${sample.fileName}")?.use { true } == true
            )
        }
    }

    fun testEverySampleShowsAllBraceAndStringKinds() {
        val kinds = listOf("(", ")", "[", "]", "{", "}", "<", ">", "'", "\"", "\"\"\"", "`")
        PreviewSample.ALL.forEach { sample ->
            val text = javaClass.getResourceAsStream("/sample/${sample.fileName}")
                ?.bufferedReader()?.use { it.readText() } ?: return@forEach
            kinds.forEach { kind ->
                val found = if (kind == "\"\"\"") {
                    text.contains("\"\"\"") || text.contains("\\\"\\\"\\\"")
                } else {
                    text.contains(kind)
                }
                assertTrue("${sample.fileName} should include '$kind'", found)
            }
        }
    }
}
