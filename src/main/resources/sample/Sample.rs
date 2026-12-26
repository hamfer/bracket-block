/*
 * Bracket Block - Rust sample.
 * All brace and string kinds: ( ) [ ] { } < > ' ' " " """ """ ` `
 */
fn first_or<T: Default>(values: &[T]) -> T {
    values.first().map(|v| T::default()).unwrap_or_default()
}

fn sum(values: &[i32]) -> i32 {
    let total = values.iter().fold(0, |sum, value| sum + value);
    total
}

fn main() {
    let values = vec![1, 2, 3];
    let letter = 'A';
    let message = r#"Rust raw string with { braces }"#;
    let triple = r##"""
        raw multiline text
        remains one literal
        """##;
    let triple_quotes = "\"\"\"triple\"\"\"";
    let compared = 1 < 2 && 2 > 1;
    let backtick = "`backtick`";
    println!("{}: {} {:?} {:?} {} {} {}", message, sum(&values), letter, triple, triple_quotes, compared, backtick);
}
