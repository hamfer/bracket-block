/*
 * Bracket Block - Groovy sample.
 * All brace and string kinds: ( ) [ ] { } < > ' ' " " """ """ ` `
 */
class Sample {
    static void main(String[] args) {
        def values = [1, 2, 3]
        def parentheses = (1 + 2)
        def square_brackets = [1, 2, 3]
        def curly_braces = ['key': 'value']
        def angle_brackets = 1 < 2 && 2 > 1
        def single = 'single'
        def doubleQuoted = "double"
        def tripleSingle = '''triple single'''
        def tripleDouble = """triple double
multiline"""
        def backtickText = "`backtick`"
        values.each { value ->
            println("${single}: ${value} ${doubleQuoted} ${tripleSingle} ${tripleDouble} ${backtickText}")
        }
    }
}
