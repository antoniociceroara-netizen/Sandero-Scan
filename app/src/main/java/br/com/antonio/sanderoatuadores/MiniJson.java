package br.com.antonio.sanderoatuadores;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Parser JSON minimo e estrito (sem biblioteca externa), suficiente para
 * a definicao ECU em JSON do DDT4All importada pelo usuario.
 *
 * Retorna Map/List/String/Double/Boolean/null. Limites de tamanho ja sao
 * aplicados na importacao; aqui ha limite de profundidade e recusa de
 * lixo apos o documento, para arquivo malformado nao virar comando.
 * Classe pura, testavel na JVM (org.json do Android nao existe na JVM).
 */
public final class MiniJson {
    private static final int MAX_DEPTH = 64;

    private final String text;
    private int pos;

    private MiniJson(String text) { this.text = text; }

    public static Object parse(String text) throws IOException {
        if (text == null) throw new IOException("JSON vazio.");
        MiniJson p = new MiniJson(text);
        p.skipWhitespace();
        Object value = p.parseValue(0);
        p.skipWhitespace();
        if (p.pos != p.text.length()) {
            throw new IOException("JSON com conteudo extra apos o documento"
                    + " (posicao " + p.pos + ").");
        }
        return value;
    }

    private Object parseValue(int depth) throws IOException {
        if (depth > MAX_DEPTH) throw error("profundidade excessiva");
        if (pos >= text.length()) throw error("fim inesperado");
        char c = text.charAt(pos);
        switch (c) {
            case '{': return parseObject(depth);
            case '[': return parseArray(depth);
            case '"': return parseString();
            case 't': expectLiteral("true"); return Boolean.TRUE;
            case 'f': expectLiteral("false"); return Boolean.FALSE;
            case 'n': expectLiteral("null"); return null;
            default: return parseNumber();
        }
    }

    private Map<String, Object> parseObject(int depth) throws IOException {
        Map<String, Object> out = new LinkedHashMap<>();
        pos++; // {
        skipWhitespace();
        if (consume('}')) return out;
        while (true) {
            skipWhitespace();
            if (pos >= text.length() || text.charAt(pos) != '"') {
                throw error("chave de objeto esperada");
            }
            String key = parseString();
            skipWhitespace();
            if (!consume(':')) throw error("':' esperado apos chave");
            skipWhitespace();
            out.put(key, parseValue(depth + 1));
            skipWhitespace();
            if (consume('}')) return out;
            if (!consume(',')) throw error("',' ou '}' esperado");
        }
    }

    private List<Object> parseArray(int depth) throws IOException {
        List<Object> out = new ArrayList<>();
        pos++; // [
        skipWhitespace();
        if (consume(']')) return out;
        while (true) {
            skipWhitespace();
            out.add(parseValue(depth + 1));
            skipWhitespace();
            if (consume(']')) return out;
            if (!consume(',')) throw error("',' ou ']' esperado");
        }
    }

    private String parseString() throws IOException {
        pos++; // aspas iniciais
        StringBuilder sb = new StringBuilder();
        while (true) {
            if (pos >= text.length()) throw error("string nao terminada");
            char c = text.charAt(pos++);
            if (c == '"') return sb.toString();
            if (c < 0x20) throw error("controle nao escapado em string");
            if (c != '\\') { sb.append(c); continue; }
            if (pos >= text.length()) throw error("escape incompleto");
            char e = text.charAt(pos++);
            switch (e) {
                case '"': sb.append('"'); break;
                case '\\': sb.append('\\'); break;
                case '/': sb.append('/'); break;
                case 'b': sb.append('\b'); break;
                case 'f': sb.append('\f'); break;
                case 'n': sb.append('\n'); break;
                case 'r': sb.append('\r'); break;
                case 't': sb.append('\t'); break;
                case 'u': sb.append((char) parseHex4()); break;
                default: throw error("escape invalido \\" + e);
            }
        }
    }

    private int parseHex4() throws IOException {
        if (pos + 4 > text.length()) throw error("\\u incompleto");
        int v = 0;
        for (int i = 0; i < 4; i++) {
            int d = Character.digit(text.charAt(pos++), 16);
            if (d < 0) throw error("\\u com digito invalido");
            v = (v << 4) | d;
        }
        return v;
    }

    private Double parseNumber() throws IOException {
        int start = pos;
        if (pos < text.length() && text.charAt(pos) == '-') pos++;
        while (pos < text.length()) {
            char c = text.charAt(pos);
            if ((c >= '0' && c <= '9') || c == '.' || c == 'e' || c == 'E'
                    || c == '+' || c == '-') {
                pos++;
            } else break;
        }
        if (start == pos) throw error("valor invalido");
        try {
            return Double.valueOf(text.substring(start, pos));
        } catch (NumberFormatException e) {
            throw error("numero invalido");
        }
    }

    private void expectLiteral(String literal) throws IOException {
        if (!text.startsWith(literal, pos)) throw error("literal invalido");
        pos += literal.length();
    }

    private boolean consume(char c) {
        if (pos < text.length() && text.charAt(pos) == c) { pos++; return true; }
        return false;
    }

    private void skipWhitespace() {
        while (pos < text.length()) {
            char c = text.charAt(pos);
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r') pos++;
            else break;
        }
    }

    private IOException error(String what) {
        return new IOException("JSON invalido: " + what
                + " (posicao " + pos + ").");
    }

    // ---- Acesso tipado com padrao seguro ----

    @SuppressWarnings("unchecked")
    public static Map<String, Object> asMap(Object o) {
        return o instanceof Map ? (Map<String, Object>) o : null;
    }

    @SuppressWarnings("unchecked")
    public static List<Object> asList(Object o) {
        return o instanceof List ? (List<Object>) o : null;
    }

    public static String asString(Object o) {
        return o instanceof String ? (String) o : "";
    }

    public static boolean asBoolean(Object o) {
        return o instanceof Boolean && (Boolean) o;
    }

    /** Inteiro de numero JSON ou de string numerica; -1 se nao der. */
    public static int asInt(Object o) {
        if (o instanceof Number) return ((Number) o).intValue();
        if (o instanceof String) {
            try { return Integer.parseInt(((String) o).trim()); }
            catch (NumberFormatException e) { return -1; }
        }
        return -1;
    }
}
