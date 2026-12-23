/*
 * Bracket Block - Go sample.
 * All brace and string kinds: ( ) [ ] { } < > ' ' " " """ """ ` `
 */
package main

import "fmt"

func sum(values []int) int {
    total := 0
    for _, value := range values {
        total += value
    }
    return total
}

func main() {
    values := []int{1, 2, 3}
    letter := 'A'
    compared := 1 < 2 && 2 > 1
    message := `Go raw strings
may span multiple lines`
    triple := "\"\"\"triple\"\"\""
    backtick := "`backtick`"
    fmt.Printf("%s: %d %c %t %s %s\n", message, sum(values), letter, compared, triple, backtick)
}
