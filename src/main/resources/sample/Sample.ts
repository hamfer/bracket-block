/*
 * Bracket Block - TypeScript sample.
 *
 * Every brace and string kind appears here:
 *   parentheses ( )        LPAREN / RPAREN
 *   square brackets [ ]    LBRACKET / RBRACKET
 *   curly braces { }       LBRACE / RBRACE
 *   angle brackets < >     LT / GT
 *   single quotes ' '      STRING
 *   double quotes " "      STRING
 *   backticks ` `          TEMPLATE_STRING
 *   triple quotes """ """  TypeScript has no triple-quote literal
 */
interface Pair<K, V> {
    key: K;
    value: V;
}

function identity<T>(value: T): T {
    return value;
}

const numbers: number[] = [1, 2, 3];

const pair: Pair<string, number> = { key: 'one', value: 1 };

const single = 'single quoted';
const double = "double quoted";
const template = `value is ${pair.value}
and may span lines`;

function sum(values: number[]): number {
    let total = 0;
    for (const value of values) {
        total += value;
    }
    return total;
}

function smallerThan(a: number, b: number): boolean {
    return a < b && b > a;
}

console.log(identity(sum(numbers)), smallerThan(1, 2), single, double);
