import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** JSON output for the Telegram client and scenario runner. */
public final class Json {

    private Json() {
    }

    /** Простой билдер JSON-объекта: builder().put("a", 1).put("b", "x").build() */
    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private final Map<String, Object> fields = new LinkedHashMap<>();

        public Builder put(String key, Object value) {
            fields.put(key, value);
            return this;
        }

        public String build() {
            StringBuilder sb = new StringBuilder();
            sb.append('{');
            boolean first = true;
            for (Map.Entry<String, Object> e : fields.entrySet()) {
                if (!first) {
                    sb.append(',');
                }
                first = false;
                sb.append(quote(e.getKey())).append(':').append(valueToJson(e.getValue()));
            }
            sb.append('}');
            return sb.toString();
        }
    }

    @SuppressWarnings("unchecked")
    private static String valueToJson(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof String) {
            return quote((String) value);
        }
        if (value instanceof Number || value instanceof Boolean) {
            return String.valueOf(value);
        }
        if (value instanceof List) {
            StringBuilder sb = new StringBuilder("[");
            List<Object> list = (List<Object>) value;
            for (int i = 0; i < list.size(); i++) {
                if (i > 0) {
                    sb.append(',');
                }
                sb.append(valueToJson(list.get(i)));
            }
            sb.append(']');
            return sb.toString();
        }
        if (value instanceof Map) {
            StringBuilder sb = new StringBuilder("{");
            Map<String, Object> map = (Map<String, Object>) value;
            boolean first = true;
            for (Map.Entry<String, Object> e : map.entrySet()) {
                if (!first) {
                    sb.append(',');
                }
                first = false;
                sb.append(quote(e.getKey())).append(':').append(valueToJson(e.getValue()));
            }
            sb.append('}');
            return sb.toString();
        }
        // fallback: считаем как строку
        return quote(value.toString());
    }

    private static String quote(String s) {
        StringBuilder sb = new StringBuilder();
        sb.append('"');
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"':
                    sb.append("\\\"");
                    break;
                case '\\':
                    sb.append("\\\\");
                    break;
                case '\n':
                    sb.append("\\n");
                    break;
                case '\r':
                    sb.append("\\r");
                    break;
                case '\t':
                    sb.append("\\t");
                    break;
                default:
                    if (c < 32) sb.append(String.format("\\u%04x", (int)c));
                    else sb.append(c);
            }
        }
        sb.append('"');
        return sb.toString();
    }

}
