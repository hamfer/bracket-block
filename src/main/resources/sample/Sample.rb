# Bracket Block - Ruby sample.
# All brace and string kinds: ( ) [ ] { } < > ' ' " " """ """ ` `
class Item
  attr_reader :name, :values

  def initialize(name, values)
    @name = name
    @values = values
  end

  def describe
    return 'empty' if @values.empty?
    "#{@name}: #{@values[0]}"
  end
end

item = Item.new("sample", [1, 2, 3])
parentheses = (1 + 2)
square_brackets = [1, 2, 3]
curly_braces = { key: 'value' }
angle_brackets = 1 < 2 && 2 > 1
single = 'single'
double = "double"
triple = "\"\"\"triple\"\"\""
backticks = `echo backtick`
heredoc = <<~TEXT
  """triple"""
  multiline heredoc text
TEXT
puts item.describe, parentheses, square_brackets, curly_braces, angle_brackets,
     single, double, triple, backticks, heredoc
