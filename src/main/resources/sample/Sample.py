"""Python sample with a multiline docstring.
The triple-quoted string itself can span lines.
"""

from dataclasses import dataclass


@dataclass
class Item:
    name: str
    values: list[int]


PARENTHESES = (1 + 2)
SQUARE_BRACKETS = [1, 2, 3]
CURLY_BRACES = {"key": "value"}
ANGLE_BRACKETS = 1 < 2 and 2 > 1
SINGLE_QUOTES = 'single'
DOUBLE_QUOTES = "double"
TRIPLE_QUOTES = """triple quoted
multiline string"""
BACKTICKS = "`backtick`"


def describe(item: Item) -> str:
    if item.values and item.values[0] < 10 and item.values[0] > -1:
        return f"{item.name}: {item.values[0]}"
    return 'empty'


item = Item("example", [1, 2, 3])
print(describe(item), PARENTHESES, SQUARE_BRACKETS, CURLY_BRACES, ANGLE_BRACKETS,
      SINGLE_QUOTES, DOUBLE_QUOTES, TRIPLE_QUOTES, BACKTICKS)
