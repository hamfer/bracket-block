// Bracket Block - Scala sample.
// All brace and string kinds: ( ) [ ] { } < > ' ' " " """ """ ` `
object Sample {
  def describe(name: String, values: List[Int]): String = {
    val first = values.headOption.getOrElse(0)
    val letter = 'A'
    val single = 'single'
    val double = "double"
    val tripleQuotes = "\"\"\"triple\"\"\""
    val compared = 1 < 2 && 2 > 1
    val `backtick` = "backtick identifier"
    s"$name: $first $letter $single $double $tripleQuotes $compared ${`backtick`}"
  }

  val raw = """This Scala string
can span more than one line."""
}
