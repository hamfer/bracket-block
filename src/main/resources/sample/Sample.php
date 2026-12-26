<?php
/*
 * All brace and string kinds: ( ) [ ] { } < > ' ' " " """ """ ` `
 */
$parentheses = (1 + 2);
$square_brackets = [1, 2, 3];
$curly_braces = ['key' => 'value'];
$angle_brackets = 1 < 2 && 2 > 1;
$single_quotes = 'single';
$double_quotes = "double";
$triple_quotes = '"""triple"""';
$backticks = `echo backtick`;

$items = ['first', "second"];

function renderItems(array $items): string {
    if (count($items) === 0) {
        return "<p>empty</p>";
    }
    $html = "<ul>";
    foreach ($items as $item) {
        $html .= "<li>{$item}</li>";
    }
    return $html . "</ul>";
}

echo renderItems($items);
?>
