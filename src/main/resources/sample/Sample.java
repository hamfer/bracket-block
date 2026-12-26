/*
 * Bracket Block - Java sample.
 *
 * Every brace and string kind appears here:
 *   parentheses ( )        LPARENTH / RPARENTH
 *   square brackets [ ]    LBRACKET / RBRACKET
 *   curly braces { }       LBRACE / RBRACE
 *   angle brackets < >     LT / GT
 *   single quotes ' '      CHAR_LITERAL
 *   double quotes " "      STRING_LITERAL
 *   triple quotes """ """  TEXT_BLOCK_LITERAL
 *   backticks ` `          Java has no backtick literal
 */
package sample;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class Sample<T extends Comparable<T>> {

    private final List<String> items = new ArrayList<>();

    public static void main(String[] args) {
        int[] numbers = new int[] { 1, 2, 3 };
        System.out.println(numbers[0]);
    }

    // angle brackets < > in generics
    public <K, V> Map<K, V> pair(K key, V value) {
        return Map.of(key, value);
    }

    // single quotes ' ' - char literal
    private final char letter = 'A';

    // double quotes " " - string literal
    private final String greeting = "hello";

    // triple quotes """ """ - text block, may span lines
    private final String poem = """
            first line
            second line
            """;

    // nested block for scope highlighting
    public int sum(int[] values) {
        int total = 0;
        for (int value : values) {
            total += value;
        }
        return total;
    }
}
