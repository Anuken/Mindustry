package mindustry.logic;

import arc.struct.*;
import arc.util.*;
import mindustry.*;
import mindustry.gen.*;
import mindustry.logic.LStatements.*;

import java.util.*;

public class LParser{
    private static final String[] tokens = new String[16];
    private static final int maxJumps = 500;
    private static final StringMap opNameChanges = StringMap.of(
    "atan2", "angle",
    "dst", "len"
    );

    private static final Seq<JumpIndex> jumps = new Seq<>();
    private static final ObjectIntMap<String> jumpLocations = new ObjectIntMap<>();

    Seq<LStatement> statements = new Seq<>();
    char[] chars;
    int pos, line, tok;
    boolean privileged;
    StringBuilder legacySb;

    LParser(String text, boolean privileged){
        this.privileged = privileged;
        this.chars = text.toCharArray();

        //normalize CRLF and lone-CR line endings to LF in place; avoids extra allocations, and an extra \n is harmless
        for(int i = 0; i < chars.length; i++){
            if(chars[i] == '\r') chars[i] = '\n';
        }
    }

    void comment(){
        //read until \n or eof
        while(pos < chars.length && chars[pos++] != '\n');
    }

    void error(String message){
        throw new RuntimeException("Invalid code. " + message);
    }

    String string(){
        int from = pos;
        int utflen = 0;

        while(++pos < chars.length){
            char c = chars[pos];

            //skip over \n, \" and \\ escape sequences
            //this doesn't actually transform the sequences, as that would output invalid characters into Statement fields and break round-trip parsing
            if(c == '\\' && pos + 1 < chars.length && (chars[pos + 1] == 'n' || chars[pos + 1] == '"' || chars[pos + 1] == '\\')){
                utflen += utf16size(chars[pos + 1]);
                pos ++; //consume the escaped character too
                continue;
            }

            //uXXXX: validate 4 hex digits
            if(c == '\\' && pos + 1 < chars.length && chars[pos + 1] == 'u'){
                if(pos + 5 >= chars.length) error("Invalid \\u escape; expected 4 hex digits.");
                int value = 0;
                for(int j = pos + 2; j <= pos + 5; j++){
                    //if any of the digits is invalid, digit() returns -1 and value becomes and stays negative
                    value = value << 4 | Character.digit(chars[j], 16);
                }
                if(value < 0) error("Invalid \\u escape; expected 4 hex digits.");
                utflen += utf16size(value);
                pos += 5; //consume u and the 4 hex digits
                continue;
            }

            if(c == '\n') return legacyString(from);
            if(c == '"') break;
            utflen += utf16size(c);
        }

        if(pos >= chars.length || chars[pos] != '"') return legacyString(from);
        if(utflen > 65535) error("String value too long.");

        pos ++; //move past the closing quote
        return new String(chars, from, pos - from);
    }

    // Legacy string parsing invoked when regular parsing fails on an unclosed quote:
    // the only supported escape is `\n`, all other backslashes are escaped
    String legacyString(int from){
        if(legacySb == null) legacySb = new StringBuilder();
        int utflen = 0;
        boolean wasBackslash = false;

        legacySb.setLength(0);
        legacySb.append('"');
        pos = from;
        while(++pos < chars.length){
            char c = chars[pos];

            // Escape all backslashes except \n
            if(wasBackslash && c != 'n'){
                utflen++;
                legacySb.append('\\');
            }
            legacySb.append(c);
            wasBackslash = c == '\\';

            if(c == '\n') error("Missing closing quote \" before end of line.");
            if(c == '"') break;
            utflen += utf16size(c);
        }

        if(pos >= chars.length || chars[pos] != '"') error("Missing closing quote \" before end of file.");
        if(utflen > 65535) error("String value too long.");

        pos ++; //move past the closing quote
        return legacySb.toString();
    }

    static int utf16size(int c){
        //see ByteBufferOutput.writeUTF()
        return c != 0 && c < 0x80 ? 1 : c < 0x800 ? 2 : 3;
    }

    String token(){
        int from = pos;

        while(pos < chars.length){
            char c = chars[pos];
            if(c == '\n' || c == ' ' || c == '#' || c == '\t' || c == ';' || c == '"') break;
            pos ++;
        }

        return new String(chars, from, pos - from);
    }

    /** Apply changes after reading a list of tokens. */
    void checkRead(){
        if(tokens[0].equals("op")){
            //legacy name change
            tokens[1] = opNameChanges.get(tokens[1], tokens[1]);
        }
        if(tokens[0].equals("status")){
            if(Vars.content.statusEffect(tokens[2]) != null){
                tokens[2] = "@status-" + tokens[2];
            }
        }
    }

    /** Reads the next statement until EOL/EOF. */
    void statement(){
        boolean expectNext = false;
        tok = 0;

        while(pos < chars.length){
            char c = chars[pos];
            if(tok >= tokens.length) error("Line too long; may only contain " + tokens.length + " tokens");

            //reached end of line, bail out.
            if(c == '\n' || c == ';') break;

            if(expectNext && c != ' ' && c != '#' && c != '\t'){
                error("Expected space after string/token.");
            }

            expectNext = false;

            if(c == '#'){
                comment();
                break;
            }else if(c == '"'){
                tokens[tok ++] = string();
                expectNext = true;
            }else if(c != ' ' && c != '\t'){
                tokens[tok ++] = token();
                expectNext = true;
            }else{
                pos ++;
            }
        }

        //only process lines with at least 1 token
        if(tok > 0){
            checkRead();

            //store jump location, always ends with colon
            if(tok == 1 && tokens[0].charAt(tokens[0].length() - 1) == ':'){
                if(jumpLocations.size >= maxJumps){
                    error("Too many jump locations. Max jumps: " + maxJumps);
                }
                String label = tokens[0].substring(0, tokens[0].length() - 1);
                if(jumpLocations.containsKey(label)){
                    error("Jump label already defined: \"" + label + "\".");
                }
                jumpLocations.put(label, line);
            }else{
                boolean wasJump;
                String jumpLoc = null;
                //clean up jump position before parsing
                if(wasJump = (tokens[0].equals("jump") && tok > 1 && !Strings.canParseInt(tokens[1]))){
                    jumpLoc = tokens[1];
                    tokens[1] = "-1";
                }

                for(int i = 1; i < tok; i++){
                    if(tokens[i].equals("@configure")) tokens[i] = "@config";
                    if(tokens[i].equals("configure")) tokens[i] = "config";
                }

                LStatement st;

                try{
                    st = LogicIO.read(tokens, tok);
                }catch(Exception e){
                    //replace invalid statements
                    st = new InvalidStatement();
                }

                //discard misplaced privileged instructions
                if(!privileged && st != null && st.privileged()){
                    st = new InvalidStatement();
                }

                //store jumps that use labels
                if(st instanceof JumpStatement jump && wasJump){
                    jumps.add(new JumpIndex(jump, jumpLoc));
                }

                if(st != null){
                    statements.add(st);
                }else{
                    //attempt parsing using custom parser if a match is found; this is for mods
                    if(LAssembler.customParsers.containsKey(tokens[0])){
                        LStatement parsed;
                        try{
                            parsed = LAssembler.customParsers.get(tokens[0]).get(Arrays.copyOf(tokens, tok));
                        }catch(Exception e){
                            parsed = new InvalidStatement();
                        }

                        if(parsed == null || (!privileged && parsed.privileged())){
                            statements.add(new InvalidStatement());
                        }else{
                            statements.add(parsed);
                        }
                    }else{
                        //unparseable statement
                        statements.add(new InvalidStatement());
                    }
                }
                line ++;
            }
        }
    }

    Seq<LStatement> parse(){
        jumps.clear();
        jumpLocations.clear();

        while(pos < chars.length && line < LExecutor.maxInstructions){
            switch(chars[pos]){
                case '\n', ';', ' ' -> pos ++; //skip newlines and spaces
                default -> statement();
            }
        }

        //load destination indices
        for(var i : jumps){
            if(!jumpLocations.containsKey(i.location)){
                error("Undefined jump location: \"" + i.location + "\". Make sure the jump label exists and is typed correctly.");
            }
            i.jump.destIndex = jumpLocations.get(i.location, -1);
        }

        return statements;
    }

    static class JumpIndex{
        JumpStatement jump;
        String location;

        public JumpIndex(JumpStatement jump, String location){
            this.jump = jump;
            this.location = location;
        }
    }

}
