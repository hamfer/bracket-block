package com.github.hamfer.bracketblock.listeners.lang

internal val DefaultLanguageSpec = languageSpec(
    languageId = "default",
    displayName = "Default (Unsupported Languages)",
    languageIds = emptySet(),
    pairs = mapOf(
        "parentheses" to listOf("LPARENTH" to "RPARENTH", "LPAR" to "RPAR", "LPAREN" to "RPAREN", "LEFT_PAREN" to "RIGHT_PAREN", "L_PARENTH" to "R_PARENTH"),
        "square_brackets" to listOf("L_BRACKET" to "R_BRACKET", "LBRACKET" to "RBRACKET", "LSQBRACKET" to "RSQBRACKET", "LEFT_SQ_BRACKET" to "RIGHT_SQ_BRACKET", "L_SQBRACKET" to "R_SQBRACKET"),
        "curly_braces" to listOf("LBRACE" to "RBRACE", "LCURLY" to "RCURLY", "LEFT_BRACE" to "RIGHT_BRACE", "L_BRACE" to "R_BRACE"),
        "angle_brackets" to listOf("L_BROCKET" to "R_BROCKET", "LT" to "GT", "LESS" to "GREATER", "LEFT_ANGLE" to "RIGHT_ANGLE", "LANGLE" to "RANGLE"),
        "single_quotes" to listOf("CHAR_LITERAL" to "CHAR_LITERAL", "SINGLE_QUOTE" to "SINGLE_QUOTE"),
        "double_quotes" to listOf("STRING_LITERAL" to "STRING_LITERAL", "DOUBLE_QUOTE" to "DOUBLE_QUOTE")
    ),
    commentMarkers = listOf("--" to "", "//" to "", "/*" to "*/")
)
