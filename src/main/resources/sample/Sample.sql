-- All brace and string kinds: ( ) [ ] { } < > ' ' " " """ """ ` `
CREATE TABLE items (
    id INTEGER PRIMARY KEY,
    name VARCHAR(80) NOT NULL,
    active BOOLEAN DEFAULT TRUE
);

INSERT INTO items (id, name, active)
VALUES (1, 'first item', TRUE), (2, "second item", FALSE);

SELECT (1 + 2) AS parentheses,
       [square_brackets],
       {curly_braces},
       `backtick`,
       'single quoted',
       "double quoted",
       '"""triple"""' AS triple_quotes
FROM items
WHERE active = TRUE AND name <> 'missing' AND 1 < 2 AND 2 > 1
ORDER BY name;
