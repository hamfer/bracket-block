/*
 * Bracket Block - Kotlin sample.
 *
 * Every brace and string kind appears here:
 *   parentheses ( )        LPAR / RPAR
 *   square brackets [ ]    LBRACKET / RBRACKET
 *   curly braces { }       LBRACE / RBRACE
 *   angle brackets < >     LT / GT
 *   single quotes ' '      CHARACTER_LITERAL
 *   double quotes " "      STRING_TEMPLATE / REGULAR_STRING_PART
 *   triple quotes """ """  MULTILINE_STRING
 *   backticks ` `          backtick identifiers
 */
package sample

class Sample<T : Comparable<T>> {

    private val items = mutableListOf<String>()
    private val `backtick` = 1

    fun main(args: Array<String>) {
        val numbers = intArrayOf(1, 2, 3)
        println(numbers[0])

        // angle brackets < > in generics
        val pairs: Map<String, Int> = mapOf("one" to 1)

        // single quotes ' ' - character literal
        val letter = 'A'

        // double quotes " " - string literal and string template
        val greeting = "hello"
        val templated = "greeting = $greeting, items = ${items.size}"

        // triple quotes """ """ - raw string, may span lines
        val poem = """
            first line
            second line
        """.trimIndent()

        // backtick identifier
        val backtickValue = `backtick`

        // nested block for scope highlighting
        for (value in numbers) {
            if (value > 0) {
                println(value + backtickValue)
            }
        }
    }
}
