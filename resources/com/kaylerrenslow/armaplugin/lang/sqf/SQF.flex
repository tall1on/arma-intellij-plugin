package com.kaylerrenslow.armaplugin.lang.sqf;

import com.intellij.psi.tree.IElementType;
import com.intellij.psi.TokenType;
import com.kaylerrenslow.armaplugin.lang.sqf.psi.SQFTypes;
import com.kaylerrenslow.armaplugin.lang.sqf.psi.SQFParserDefinition;
import com.intellij.lexer.FlexLexer;

%{

    /**
     * SQF resolves command vs variable by name, so an identifier that is not a known
     * command but is followed by an operand (e.g. a mod command: "myModCmd _arg;")
     * must still lex as COMMAND_TOKEN. Otherwise the parser treats it as a variable
     * and error recovery swallows the rest of the file. Conversely, a variable used
     * as the prefix argument of a following command must stay a variable.
     * (Keep in sync with the generated SQFLexer.java in gen/.)
     *
     * @return true if the just-matched identifier should be treated as a command call
     */
    /**
     * @return the length of the macro call starting at {@code parenIndex} (the
     * call's '(') up to and including its matching ')', honouring nested
     * parentheses and SQF string literals ("..." and '...' with doubled-quote
     * escapes); {@code text.length()} if there is no matching ')'
     */
    private int macroCallLength(String text, int parenIndex) {
        int depth = 0;
        char quote = 0;
        for (int i = parenIndex; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote != 0) {
                if (c == quote) {
                    if (i + 1 < text.length() && text.charAt(i + 1) == quote) {
                        i++; // doubled quote is an escaped quote inside the string
                    } else {
                        quote = 0;
                    }
                }
                continue;
            }
            if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == '(') {
                depth++;
            } else if (c == ')') {
                depth--;
                if (depth == 0) {
                    return i + 1;
                }
            }
        }
        return text.length();
    }

    private boolean looksLikeCommandCall() {
        int i = skipSpaceAndComments(zzMarkedPos);
        if (i < 0) {
            return false;
        }
        char c = zzBuffer.charAt(i);
        if (isOperandStart(c)) {
            return true;
        }
        if (isIdentStart(c)) {
            String next = readIdentAt(i);
            if (SQFStatic.isCommandName(next)) {
                return false; // variable used as prefix argument of a known command
            }
            int j = skipSpaceAndComments(i + next.length());
            if (j < 0) {
                return true; // "unknownCmd someVar" at end of buffer
            }
            char c2 = zzBuffer.charAt(j);
            // "myVar unknownCmd operand" -> variable before a command;
            // "unknownCmd someVar;" -> command with a variable argument
            return !(isOperandStart(c2) || isIdentStart(c2));
        }
        return false;
    }

    private boolean isOperandStart(char c) {
        return Character.isDigit(c) || c == '"' || c == '\'' || c == '[' || c == '{' || c == '(' || c == '#' || c == '!';
    }

    private boolean isIdentStart(char c) {
        return Character.isLetter(c) || c == '_';
    }

    private String readIdentAt(int start) {
        int i = start;
        while (i < zzBuffer.length()) {
            char c = zzBuffer.charAt(i);
            if (!Character.isLetterOrDigit(c) && c != '_') {
                break;
            }
            i++;
        }
        return zzBuffer.subSequence(start, i).toString();
    }

    private int skipSpaceAndComments(int i) {
        int length = zzBuffer.length();
        while (i < length) {
            char c = zzBuffer.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
            } else if (c == '/' && i + 1 < length && zzBuffer.charAt(i + 1) == '/') {
                i += 2;
                while (i < length && zzBuffer.charAt(i) != '\n') {
                    i++;
                }
            } else if (c == '/' && i + 1 < length && zzBuffer.charAt(i + 1) == '*') {
                int end = -1;
                for (int j = i + 2; j + 1 < length; j++) {
                    if (zzBuffer.charAt(j) == '*' && zzBuffer.charAt(j + 1) == '/') {
                        end = j + 2;
                        break;
                    }
                }
                if (end < 0) {
                    return -1;
                }
                i = end;
            } else {
                return i;
            }
        }
        return -1;
    }

%}

%%

%public %class SQFLexer
%implements FlexLexer
%unicode
%function advance
%type IElementType
%eof{
    return;
%eof}


LOCAL_VAR = [_]([:jletterdigit:] | "##" [:jletterdigit:])*
GLOBAL_VAR = [:jletter:] ([:jletterdigit:] | "##" [:jletterdigit:])*

LINE_TERMINATOR = \r|\n|\r\n
INPUT_CHARACTER = [^\r\n]

WHITE_SPACE = ({LINE_TERMINATOR} | [ \t\f])+

DIGIT = [0-9]
DIGITS = {DIGIT}+

INTEGER_LITERAL = {DIGITS}
DEC_SIGNIFICAND = "." {DIGITS} | {DIGITS} "." {DIGIT}+
DEC_EXPONENT = ({DEC_SIGNIFICAND} | {INTEGER_LITERAL}) [Ee] [+-]? {DIGIT}*
DEC_LITERAL = ({DEC_SIGNIFICAND} | {DEC_EXPONENT})

HEX_LITERAL = [0] [xX] [0]* {HEX_DIGIT} {1,8}
HEX_DIGIT   = [0-9a-fA-F]

STRING_LITERAL = ("\"\""|"\""([^\"]+|\"\")+"\"") | ("''" | "'"([^']+|'')+"'")

BLOCK_COMMENT = "/*" ~"*/"
INLINE_COMMENT = "//" {INPUT_CHARACTER}*

MACRO_CHARACTER = [^\r\n] | (("\\\n" | "\\\r\n" | "\\\r") [ \t\f]*)
MACRO_TEXT = {MACRO_CHARACTER}+
MACRO = "#"([a-zA-Z_0-9$]+) {MACRO_TEXT}?

MACRO_FUNC_BODY = ([^,\r\n]+ | ([^,]* ("\\\n" | "\\\r\n" | "\\\r") [ \t\f]*))+
MACRO_FUNC = {GLOBAL_VAR} "(" {MACRO_FUNC_BODY} ("," {MACRO_FUNC_BODY})* ")"

%%

<YYINITIAL> {WHITE_SPACE} { return TokenType.WHITE_SPACE; }
<YYINITIAL> {MACRO} { return TokenType.WHITE_SPACE; }

<YYINITIAL> {BLOCK_COMMENT} { return SQFParserDefinition.BLOCK_COMMENT; }
<YYINITIAL> {INLINE_COMMENT} { return SQFParserDefinition.INLINE_COMMENT; }

<YYINITIAL> {HEX_LITERAL} { return SQFTypes.HEX_LITERAL; }
<YYINITIAL> {INTEGER_LITERAL} { return SQFTypes.INTEGER_LITERAL; }
<YYINITIAL> {DEC_LITERAL} { return SQFTypes.DEC_LITERAL; }
<YYINITIAL> {STRING_LITERAL} { return SQFTypes.STRING_LITERAL; }

<YYINITIAL> {MACRO_FUNC} {
    String yytext = yytext().toString();
    int parenIndex = yytext.indexOf('(');
    String identifier = yytext.substring(0, parenIndex);
    if(SQFStatic.isCommandName(identifier)) {
        yypushback(yytext.length() - identifier.length()); //push the (...) back into stream to re-lex
        return SQFTypes.COMMAND_TOKEN;
    } else {
        // The MACRO_FUNC pattern allows ')' inside macro arguments, so a
        // macro call followed later on the same line by another ')' (e.g.
        // inside a parenthesised condition) can over-consume tokens up to
        // that later ')', swallowing operators/braces in between and
        // breaking the enclosing parse (reported as e.g.
        // "No syntax for 'VARIABLE else'"). Truncate the token at the ')'
        // matching the call's '(' and push the rest back to be re-lexed.
        int callLength = macroCallLength(yytext, parenIndex);
        if (callLength < yytext.length()) {
            yypushback(yytext.length() - callLength);
        }
        return SQFTypes.MACRO_FUNC;
    }
}
<YYINITIAL> {LOCAL_VAR} { return SQFTypes.LOCAL_VAR; }
<YYINITIAL> {GLOBAL_VAR} {
    if(SQFStatic.isCommandName(yytext().toString())){
        return SQFTypes.COMMAND_TOKEN;
    }
    if(looksLikeCommandCall()){
        return SQFTypes.COMMAND_TOKEN;
    }
    return SQFTypes.GLOBAL_VAR;
}

<YYINITIAL> "==" { return SQFTypes.EQEQ; }
<YYINITIAL> "!=" { return SQFTypes.NE; }
<YYINITIAL> ">>" { return SQFTypes.GTGT; }
<YYINITIAL> "<=" { return SQFTypes.LE; }
<YYINITIAL> ">=" { return SQFTypes.GE; }
<YYINITIAL> "&&" { return SQFTypes.AMPAMP; }
<YYINITIAL> "||" { return SQFTypes.BARBAR; }

<YYINITIAL> "*" { return SQFTypes.ASTERISK; }
<YYINITIAL> "=" { return SQFTypes.EQ; }
<YYINITIAL> "%" { return SQFTypes.PERC; }
<YYINITIAL> "+" { return SQFTypes.PLUS; }
<YYINITIAL> "-" { return SQFTypes.MINUS; }
<YYINITIAL> "/" { return SQFTypes.FSLASH; }
<YYINITIAL> "^" { return SQFTypes.CARET; }

<YYINITIAL> "<" { return SQFTypes.LT; }
<YYINITIAL> ">" { return SQFTypes.GT; }

<YYINITIAL> "!" { return SQFTypes.EXCL; }

<YYINITIAL> "("   { return SQFTypes.LPAREN; }
<YYINITIAL> ")"   { return SQFTypes.RPAREN; }
<YYINITIAL> "{"   { return SQFTypes.L_CURLY_BRACE; }
<YYINITIAL> "}"   { return SQFTypes.R_CURLY_BRACE; }
<YYINITIAL> "["   { return SQFTypes.L_SQ_BRACKET; }
<YYINITIAL> "]"   { return SQFTypes.R_SQ_BRACKET; }
<YYINITIAL> ","   { return SQFTypes.COMMA; }
<YYINITIAL> ";"   { return SQFTypes.SEMICOLON; }

<YYINITIAL> "?" { return SQFTypes.QUEST; }
<YYINITIAL> ":" { return SQFTypes.COLON; }

<YYINITIAL> . { return TokenType.BAD_CHARACTER; }