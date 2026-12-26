/*
 * Bracket Block - C sample.
 * All brace and string kinds: ( ) [ ] { } < > ' ' " " """ """ ` `
 */
#include <stdio.h>

static int sum(const int values[], int length) {
    int total = 0;
    for (int i = 0; i < length; ++i) {
        total += values[i];
    }
    return total;
}

int main(void) {
    int values[] = {1, 2, 3};
    char marker = 'A';
    const char *message = "nested C blocks";
    const char *triple = "\"\"\"triple\"\"\"";
    const char *backtick = "`backtick`";
    printf("%s: %d (%c) %s %s\n", message, sum(values, 3), marker, triple, backtick);
    return 0;
}
