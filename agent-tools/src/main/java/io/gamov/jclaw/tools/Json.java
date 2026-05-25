package io.gamov.jclaw.tools;

/** Tiny JSON-string helpers for building MCP tool arguments without a Jackson dep here. */
final class Json {

    private Json() {}

    static String escape(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                default -> b.append(c);
            }
        }
        return b.toString();
    }

    static String obj(String... kv) {
        StringBuilder b = new StringBuilder("{");
        for (int i = 0; i + 1 < kv.length; i += 2) {
            if (i > 0) b.append(',');
            b.append('"').append(escape(kv[i])).append("\":\"").append(escape(kv[i + 1])).append('"');
        }
        return b.append('}').toString();
    }
}
