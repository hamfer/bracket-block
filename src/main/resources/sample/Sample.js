/*
 * Bracket Block - JavaScript sample.
 *
 * Every brace and string kind appears here:
 *   parentheses ( )        LPAREN / RPAREN
 *   square brackets [ ]    LBRACKET / RBRACKET
 *   curly braces { }       LBRACE / RBRACE
 *   angle brackets < >     LT / GT
 *   single quotes ' '      STRING
 *   double quotes " "      STRING
 *   backticks ` `          TEMPLATE_STRING
 *   triple quotes """ """  JavaScript has no triple-quote literal
 */
const items = [1, 2, 3];

function sum(values) {
    let total = 0;
    for (const value of values) {
        total += value;
    }
    return total;
}

console.log(sum(items));

// angle brackets < > - comparisons
const smaller = 1 < 2;
const larger = 2 > 1;

// single quotes ' ' - string literal
const single = 'single quoted';

// double quotes " " - string literal
const double = "double quoted";

// backticks ` ` - template literal, may span lines
const template = `total is ${sum(items)}
and it may span lines`;

// nested block for scope highlighting
if (items.length > 0) {
    items.forEach((item) => {
        console.log(item, smaller, larger, single, double);
    });
}
