import arc.graphics.*;
import mindustry.logic.*;
import mindustry.logic.LogicHistory.*;
import mindustry.logic.instructions.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.*;
import org.junit.jupiter.params.provider.*;

import java.util.stream.*;

import static org.junit.jupiter.api.Assertions.*;

public class LogicTests{

    @BeforeAll
    static void init(){
        ApplicationTests.launchApplication();
    }

    /** Assembles and loads a small mlog program, mirroring the LogicBlock usage pattern. */
    static LogicExecutor load(String code){
        LogicExecutor exec = new LogicExecutor();
        exec.privileged = true;
        exec.load(LogicAssembler.assemble(code, true));
        return exec;
    }

    /** Runs a single `set result <value>` line and returns the decoded value assigned to `from`. */
    static Object setFromValue(String code){
        LogicExecutor exec = load(code);
        assertTrue(exec.instructions.length > 0, "expected at least one instruction to be parsed from: " + code);
        assertTrue(exec.instructions[0] instanceof SetI, "expected a set instruction from: " + code);
        return ((SetI)exec.instructions[0]).from.objval;
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("stringEscapeCases")
    void parsesStringEscapes(String name, String code, String expected){
        assertEquals(expected, setFromValue(code));
    }

    static Stream<Arguments> stringEscapeCases(){
        return Stream.of(
        Arguments.of(
        "plain string has no escapes",
        "set result \"asdf\"",
        "asdf"
        ),
        Arguments.of(
        "\\n decodes to a real newline character",
        "set result \"line1\\nline2\"",
        "line1\nline2"
        ),
        Arguments.of(
        "\\\" decodes to a literal quote without ending the string",
        "set result \"the entity said \\\"hi\\\"\"",
        "the entity said \"hi\""
        ),
        Arguments.of(
        "\\\\ decodes to a single literal backslash",
        "set result \"a\\\\b\"",
        "a\\b"
        ),
        Arguments.of(
        "an escaped backslash immediately followed by a literal n must NOT collapse into a newline",
        "set result \"a\\\\nb\"",
        "a\\nb"
        ),
        Arguments.of(
        "unrecognized escape sequences pass through as a literal backslash + character",
        "set result \"tab\\ttab\"",
        "tab\\ttab"
        ),
        Arguments.of(
        "\\n, \\\" and \\\\ combined in a single string",
        "set result \"start\\nmid\\\"quoted\\\"\\\\end\"",
        "start\nmid\"quoted\"\\end"
        ),
        Arguments.of(
        "empty quoted string",
        "set result \"\"",
        ""
        ),
        Arguments.of(
        "escaped backslash sitting right before the closing quote",
        "set result \"end\\\\\"",
        "end\\"
        ),
        Arguments.of(
        "\\u0041 decodes to the corresponding unicode character",
        "set result \"\\u0041\"",
        "A"
        ),
        Arguments.of(
        "\\uf8ff decodes to the corresponding unicode character",
        "set result \"\\uf8ff\\uf8ff\"",
        ""
        ),
        Arguments.of(
        "\\u escapes combined with other escapes in one string",
        "set result \"\\u0041\\n\\u0042\\\\end\"",
        "A\nB\\end"
        )
        );
    }

    @Test
    void plainNumberIsNotTreatedAsAString(){
        LogicExecutor exec = load("set result 5");
        SetI set = (SetI)exec.instructions[0];
        assertFalse(set.from.isobj, "a bare number should not be stored as an object value");
        assertEquals(5.0, set.from.numval);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("sanitizeCases")
    void sanitizesInput(String name, String input, String expected){
        assertEquals(expected, LogicStatement.sanitize(input));
    }

    static Stream<Arguments> sanitizeCases(){
        return Stream.of(
        Arguments.of("a bare single quote character is invalid", "\"", "invalid"),
        Arguments.of("a bare single semicolon is invalid", ";", "invalid"),
        Arguments.of("a bare single space is invalid", " ", "invalid"),
        Arguments.of("a single ordinary character passes through unchanged", "a", "a"),
        Arguments.of("empty input gets converted to null", "", "null"),
        Arguments.of("a plain already-quoted value is untouched", "\"hello\"", "\"hello\""),
        Arguments.of("a unescaped quote at the end gets doubled", "\"hello\\\"", "\"hello\\\\\""),
        Arguments.of(
        "a bare, unescaped quote embedded inside a quoted value gets escaped",
        "\"a\"b\"",
        "\"a\\\"b\""
        ),
        Arguments.of(
        "a literal backslash inside a quoted value gets escaped so it can't form an accidental escape",
        "\"C:\\Users\"",
        "\"C:\\\\Users\""
        ),
        Arguments.of(
        "a real embedded newline inside a quoted value is turned into the \\n escape sequence",
        "\"line1\nline2\"",
        "\"line1\\nline2\""
        ),
        Arguments.of(
        "bare quote + literal backslash + real newline combined inside one quoted value",
        "\"a\\b\"c\nd\"",
        "\"a\\\\b\\\"c\\nd\""
        ),
        Arguments.of(
        "unquoted values get semicolons/spaces/quotes replaced instead of escaped",
        "hello world;test\"quote",
        "hello_worldstest'quote"
        ),
        Arguments.of("a raw newline in an unquoted value gets neutralized like a space", "a\nb\nc", "a_b_c"),
        Arguments.of("a raw tab in an unquoted value gets neutralized like a space", "a\tb", "a_b"),
        Arguments.of("a raw '#' in an unquoted value gets neutralized so it can't start a comment", "a#b", "a_b"),
        Arguments.of("a lone newline character is invalid on its own, same as a lone space", "\n", "invalid"),
        Arguments.of("a lone tab character is invalid on its own, same as a lone space", "\t", "invalid"),
        Arguments.of("a lone '#' character is invalid on its own, same as a lone space", "#", "invalid"),
        Arguments.of(
        "a well-formed \\uXXXX escape inside a quoted value passes through untouched",
        "\"\\u0041\"",
        "\"\\u0041\""
        ),
        Arguments.of(
        "\\uXXXX combined with other escapes inside a quoted value",
        "\"\\u0041\\n\\u0042\\\\end\"",
        "\"\\u0041\\n\\u0042\\\\end\""
        ),
        Arguments.of(
        "a malformed \\u escape with too few digits still escapes the backslash instead of throwing",
        "\"\\u12\"",
        "\"\\\\u12\""
        ),
        Arguments.of(
        "a malformed \\u escape with non-hex digits still escapes the backslash instead of throwing",
        "\"\\u12zz\"",
        "\"\\\\u12zz\""
        ),
        Arguments.of(
        "a \\u escape truncated by the closing quote still escapes the backslash instead of throwing",
        "\"a\\u123\"",
        "\"a\\\\u123\""
        )
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("sanitizeRoundTripCases")
    void sanitizedQuotedValuesRoundTripThroughTheParser(String name, String userInput, String expectedDecoded){
        String sanitized = LogicStatement.sanitize(userInput);
        //sanity check: sanitize should have kept this as a quoted string value
        assertTrue(sanitized.length() >= 2 && sanitized.charAt(0) == '"' && sanitized.charAt(sanitized.length() - 1) == '"', "expected a quoted value, got: " + sanitized);

        Object decoded = setFromValue("set result " + sanitized);
        assertEquals(expectedDecoded, decoded);

        //make sure read/write roundtrips it
        var statements = LogicAssembler.read("set result " + sanitized + "\n", true);
        assertEquals("set result " + sanitized + "\n", LogicAssembler.write(statements));
    }

    static Stream<Arguments> sanitizeRoundTripCases(){
        return Stream.of(
        Arguments.of("plain quoted value", "\"hello\"", "hello"),
        Arguments.of("bare embedded quote round-trips to a literal quote", "\"a\"b\"", "a\"b"),
        Arguments.of("literal backslash round-trips to a single backslash", "\"C:\\Users\"", "C:\\Users"),
        Arguments.of("real embedded newline round-trips to a real newline", "\"line1\nline2\"", "line1\nline2"),
        Arguments.of("newline typed as escape turns into real backslash", "\"a\\nb\\nc\"", "a\nb\nc"),

        //check intentional escapes
        Arguments.of(
        "bare quote + backslash + newline combined round-trip correctly together",
        "\"a\\b\"c\nd\"",
        "a\\b\"c\nd"
        ),
        Arguments.of(
        "typing \\n by hand in a single-line field decodes to a real newline, not literal backslash+n",
        "\"a\\nb\\nc\"",
        "a\nb\nc"
        ),
        Arguments.of(
        "typing \\\" by hand decodes to a literal embedded quote, not literal backslash+quote",
        "\"say \\\"hi\\\"\"",
        "say \"hi\""
        ),
        //this case is a little unintuitive (two backslashes = one backslash, but so is one with nothing after it?)
        //I don't have any better ideas for handling this
        Arguments.of(
        "typing \\\\ by hand (two backslashes) decodes to a single literal backslash",
        "\"a\\\\b\"",
        "a\\b"
        ),
        Arguments.of(
        "a lone backslash NOT forming a recognized escape still round-trips as itself, unaffected by the fix",
        "\"C:\\Users\"",
        "C:\\Users"
        ),
        Arguments.of(
        "a trailing lone backslash right before the closing quote still round-trips as itself",
        "\"end\\\"",
        "end\\"
        )
        );
    }

    /** Values that must resolve to a numeric constant (isobj == false) or an object constant. */
    static Stream<Arguments> parseValCases(){
        return Stream.of(
        // name, symbol, expected (Double => numeric, anything else => object)
        Arguments.of("parse null", "null", null),

        //decimal
        Arguments.of("decimal: zero", "0", 0.0),
        Arguments.of("decimal: positive integer", "42", 42.0),
        Arguments.of("decimal: negative integer", "-42", -42.0),
        Arguments.of("decimal: explicit plus sign", "+42", 42.0),
        Arguments.of("decimal: fraction", "3.14", 3.14),
        Arguments.of("decimal: negative fraction", "-3.14", -3.14),
        Arguments.of("decimal: leading dot", ".5", 0.5),
        Arguments.of("decimal: large integer", "123456789012", 123456789012.0),
        Arguments.of("decimal: scientific", "1e3", 1000.0),
        Arguments.of("decimal: scientific negative exponent", "1.5e-2", 0.015),

        //hex
        Arguments.of("hex: zero", "0x0", 0.0),
        Arguments.of("hex: uppercase digits", "0xFF", 255.0),
        Arguments.of("hex: lowercase digits", "0xff", 255.0),
        Arguments.of("hex: mixed case", "0xDeadBeef", 3735928559.0),
        Arguments.of("hex: explicit plus", "+0xFF", 255.0),
        Arguments.of("hex: negative", "-0xFF", -255.0),
        Arguments.of("hex: many leading zeros aren't overflow", "0x0000000000000000000000FF", 255.0),
        Arguments.of("hex: only zeros", "0x" + "0".repeat(100), 0.0),
        Arguments.of("hex: Long.MAX_VALUE", "0x7FFFFFFFFFFFFFFF", (double)Long.MAX_VALUE),
        Arguments.of("hex: Long.MIN_VALUE (0x8000...)", "0x8000000000000000", (double)Long.MIN_VALUE),
        Arguments.of("hex: unsigned long max wraps to -1", "0xFFFFFFFFFFFFFFFF", -1.0),
        Arguments.of("hex: unsigned long max - 1 wraps to -2", "0xFFFFFFFFFFFFFFFE", -2.0),
        Arguments.of("hex: negated -1 wrap gives 1", "-0xFFFFFFFFFFFFFFFF", 1.0),
        Arguments.of("hex: negative Long.MAX_VALUE", "-0x7FFFFFFFFFFFFFFF", -(double)Long.MAX_VALUE),

        //binary
        Arguments.of("bin: zero", "0b0", 0.0),
        Arguments.of("bin: one", "0b1", 1.0),
        Arguments.of("bin: ten", "0b1010", 10.0),
        Arguments.of("bin: explicit plus", "+0b1010", 10.0),
        Arguments.of("bin: negative", "-0b1010", -10.0),
        Arguments.of("bin: many leading zeros aren't overflow", "0b" + "0".repeat(70) + "1", 1.0),
        Arguments.of("bin: 63 ones is Long.MAX_VALUE", "0b0" + "1".repeat(63), (double)Long.MAX_VALUE),
        Arguments.of("bin: 1 followed by 63 zeros is Long.MIN_VALUE", "0b1" + "0".repeat(63), (double)Long.MIN_VALUE),
        Arguments.of("bin: 64 ones wraps to -1", "0b" + "1".repeat(64), -1.0)
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("parseValCases")
    void parseVarValues(String name, String symbol, Object expected){
        LogicAssembler asm = new LogicAssembler();
        LogicVar v = asm.var(symbol);
        if(expected instanceof Double d){
            assertFalse(v.isobj, "should be numeric: " + symbol);
            assertEquals(d, v.numval, 0.00001f);
        }else{
            assertTrue(v.isobj);
            assertEquals(expected, v.objval);
        }
    }

    /** Colors are packed into the bits of a (tiny, denormal) double, so they need an exact comparison. */
    static Stream<Arguments> parseColorCases(){
        return Stream.of(
        Arguments.of("color: rgb white", "%ffffff", Color.toDoubleBits(255, 255, 255, 255)),
        Arguments.of("color: rgba", "%ff000080", Color.toDoubleBits(255, 0, 0, 128)),
        Arguments.of("color: named", "%[red]", Colors.get("red").toDoubleBits())
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("parseColorCases")
    void parseColorValues(String name, String symbol, double expected){
        LogicAssembler asm = new LogicAssembler();
        LogicVar v = asm.var(symbol);
        assertFalse(v.isobj);
        assertEquals(expected, v.numval, 0.0);
    }

    /** Anything here must NOT be parsed as a number (i.e. it becomes a plain variable name). */
    static Stream<String> invalidNumberCases(){
        return Stream.of(
        //fail-fast: first char can't start a number
        "",
        "abc",
        "e10",
        "NaN",
        "Infinity",

        //prefix with no digits
        "0x", "0b", "+0x", "-0b",

        //invalid digits
        "0xG", "0x12G4", "0b2", "0b102", "0x-1", "0x1.5",

        //overflow: more than 64 significant bits
        "0x1" + "0".repeat(16),        //17 hex digits
        "-0x1" + "0".repeat(16),
        "0x" + "F".repeat(17),
        "0b1" + "0".repeat(64),        //65 binary digits
        "0b" + "1".repeat(65),

        //malformed colors
        "%fff",
        "%[nosuchcolor]"
        );
    }

    @ParameterizedTest(name = "invalid: [{0}]")
    @MethodSource("invalidNumberCases")
    void parseInvalidNumbers(String symbol){
        LogicAssembler asm = new LogicAssembler();
        LogicVar v = asm.var(symbol);
        assertTrue(v.isobj, "should not parse as a number: " + symbol);
        assertNull(v.objval);
    }

    //unterminated / malformed string literals: these must fail loudly, never silently misparse

    @ParameterizedTest(name = "{0}")
    @MethodSource("unterminatedStringCases")
    void unterminatedStringsThrow(String name, String code){
        assertThrows(RuntimeException.class, () -> load(code), "expected a parse error from: " + code);
    }

    static Stream<Arguments> unterminatedStringCases(){
        return Stream.of(
        Arguments.of(
        "a trailing escaped quote is content, not a terminator, so the string is left unterminated",
        "set result \"asd\\\""
        ),
        Arguments.of(
        "a dangling backslash at the absolute end of input has nothing to escape",
        "set result \"asd\\"
        ),
        Arguments.of(
        "an escaped-quote-then-semicolon does not let the semicolon act as a statement separator inside the string",
        "set result \"asd\\\"; set bar 5"
        ),
        Arguments.of(
        "a string missing its closing quote entirely",
        "set result \"asd"
        ),
        Arguments.of(
        "a string that never closes before the line ends, with trailing content after it",
        "set result \"asd\nset bar 5"
        ),
        Arguments.of(
        "a \\u escape with non-hex digits is rejected",
        "set result \"\\u12zz\""
        ),
        Arguments.of(
        "a \\u escape with non-hex digits is rejected",
        "set result \"\\u1h23\""
        ),
        Arguments.of(
        "a \\u escape with non-hex digits is rejected",
        "set result \"\\uhh23\""
        ),
        Arguments.of(
        "a \\u escape truncated by the closing quote is rejected",
        "set result \"\\u12\""
        )
        );
    }

    @Test
    void varWithProperlyQuotedEmptyString(){
        LogicAssembler asm = new LogicAssembler();
        LogicVar v = asm.var("\"\"");
        assertTrue(v.isobj);
        assertEquals("", v.objval);
    }

    @Test
    void quoteInVariableNameThrows(){
        //quotes mid-variable should not be allowed
        assertThrows(RuntimeException.class, () -> load("set result abc\"def"));
    }

    @Test
    void quoteAtEndOfVariableNameThrows(){
        //ditto
        assertThrows(RuntimeException.class, () -> load("set result abcdef\""));
    }

    @Test
    void crlfAfterUnquotedTokenDoesNotCorruptTheToken(){
        LogicExecutor exec = load("set a bar\r\nset b bar\n");
        SetI first = (SetI)exec.instructions[0];
        SetI second = (SetI)exec.instructions[1];
        assertSame(first.from, second.from, "a CRLF-terminated reference to 'bar' must resolve to the same variable as an LF-terminated one");
    }

    @Test
    void crlfAfterQuotedStringParsesCleanly(){
        assertEquals("bar", setFromValue("set result \"bar\"\r\n"));
    }

    @Test
    void loneCarriageReturnActsAsALineEnding(){
        //old-style Mac ('\r'-only) line endings are normalized the same way as CRLF.
        LogicExecutor exec = load("set result 1\rset result2 2\r");
        assertEquals(2, exec.instructions.length, "expected two separate statements, split on the lone '\\r'");
    }

    @Test
    void crlfLabelsResolveToTheSameJumpLocationAsLfLabels(){
        assertDoesNotThrow(() -> load("loop:\r\njump loop always\r\n"));
    }

    @Test
    void historyRecordsBackups(){
        LogicHistory.backups.clear();

        String p1s0 = "set a 1\nset b 2\nend\n";
        String p1s1 = "set a 1\nset b 99\nend\n";
        String p1s2 = "set a 1\nset b 99\nprint b\nend\n";
        String p2s0 = "print \"hi\"\n";
        String p2s1 = "print \"bye\"\n";

        LogicHistory.record(101, p1s0, p1s1);
        LogicHistory.record(202, p2s0, p2s1);
        LogicHistory.record(101, p1s1, p1s2);

        assertEquals(3, LogicHistory.backups.size);
        Backup diff = LogicHistory.backups.first();
        assertEquals(101, diff.buildId);
        assertEquals(1, diff.startLine);
        assertEquals("set b 2\n", diff.removed);
        assertEquals("set b 99\n", diff.added);

        assertTrue(LogicHistory.canUndo(101));
        assertFalse(LogicHistory.canRedo(101));

        String cur1 = LogicHistory.undo(101, p1s2);
        assertEquals(p1s1, cur1);
        assertTrue(LogicHistory.canUndo(101));
        assertTrue(LogicHistory.canRedo(101));

        cur1 = LogicHistory.undo(101, cur1);
        assertEquals(p1s0, cur1);
        assertFalse(LogicHistory.canUndo(101));

        assertTrue(LogicHistory.canUndo(202));
        assertEquals(p2s0, LogicHistory.undo(202, p2s1));
        assertEquals(p2s1, LogicHistory.redo(202, p2s0));

        cur1 = LogicHistory.redo(101, cur1);
        assertEquals(p1s1, cur1);
        String p1sBranch = "set a 42\nset b 99\nend\n";
        LogicHistory.record(101, cur1, p1sBranch);
        assertFalse(LogicHistory.canRedo(101));
        assertEquals(p1s1, LogicHistory.undo(101, p1sBranch));
    }

    @Test
    void historyCapsTotalBackups(){
        LogicHistory.backups.clear();

        String prev1 = "";
        for(int i = 1; i <= 30; i++){
            String next = "set x " + i + "\n";
            LogicHistory.record(1, prev1, next);
            prev1 = next;
        }

        String prev2 = "";
        for(int i = 1; i <= 30; i++){
            String next = "set y " + i + "\n";
            LogicHistory.record(2, prev2, next);
            prev2 = next;
        }

        assertEquals(LogicHistory.maxBackups, LogicHistory.backups.size);
        assertEquals(50, LogicHistory.backups.size);

        int undoCount1 = 0;
        String cur1 = prev1;
        while(LogicHistory.canUndo(1)){
            cur1 = LogicHistory.undo(1, cur1);
            assertNotNull(cur1);
            undoCount1++;
        }
        assertEquals(20, undoCount1);
        assertEquals("set x 10\n", cur1);
        assertEquals(30, LogicHistory.backups.count(b -> b.buildId == 2));
    }

    @Test
    void historyHandlesMismatch(){
        LogicHistory.backups.clear();
        LogicHistory.record(7, "set a 1\n", "set a 2\n");
        assertNull(LogicHistory.undo(7, "they are different\n"));
        assertFalse(LogicHistory.canUndo(7));
    }
}
