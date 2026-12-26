/*
 * Bracket Block - C++ sample.
 * All brace and string kinds: ( ) [ ] { } < > ' ' " " """ """ ` `
 */
#include <iostream>
#include <string>
#include <vector>

template <typename T>
T firstOr(const std::vector<T>& values, T fallback) {
    if (!values.empty()) {
        return values[0];
    }
    return fallback;
}

int main() {
    std::vector<std::string> names = {"Ada", "Linus"};
    std::string triple = "\"\"\"triple\"\"\"";
    const char *backtick = "`backtick`";
    std::cout << firstOr(names, std::string("unknown")) << '\n' << triple << backtick;
}
