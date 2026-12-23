/*
 * Bracket Block - C# sample.
 * All brace and string kinds: ( ) [ ] { } < > ' ' " " """ """ ` `
 */
using System;
using System.Collections.Generic;

class Program
{
    static void Main()
    {
        var values = new[] { 1, 2, 3 };
        var numbers = new List<int> { 4, 5 };
        var message = "nested C# scopes";
        var letter = 'A';
        var triple = "\"\"\"triple\"\"\"";
        var backtick = "`backtick`";
        var raw = """
            A multiline raw string
            keeps its line breaks.
            """;
        var compared = 1 < 2 && 2 > 1;
        foreach (var value in values)
        {
            Console.WriteLine($"{message}: {value}, {letter}, {numbers[0]}, {triple}, {backtick}, {compared}, {raw}");
        }
    }
}
