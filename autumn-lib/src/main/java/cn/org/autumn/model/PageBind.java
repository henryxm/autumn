package cn.org.autumn.model;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.servlet.http.HttpServletRequest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 从 POST body 或 GET query 绑定 {@link Page} / {@link UPage} / {@link Request}。
 * 信封 {@code page}/{@code size}/{@code user} 留在 Autumn 类型顶层；业务字段在 {@code data}。
 * 入参 {@code size} 是请求页大小。规范化后写入响应 {@link Pages#getLimit()}；响应 {@code Pages.size} 是本页条数。
 */
public final class PageBind {

    private static final ObjectMapper MAPPER = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private PageBind() {
    }

    public static <T> Page<T> page(Page<T> body, HttpServletRequest req, Class<T> type) {
        Page<T> out = body == null ? new Page<>() : body;
        applyQueryPage(out, req);
        if (out.getData() == null) {
            JsonNode node = jsonNodeFromQuery(req);
            if (node != null && !node.isNull() && !node.isMissingNode()) {
                out.setData(MAPPER.convertValue(node, type));
            }
        }
        return out;
    }

    public static <T> UPage<T> upage(UPage<T> body, HttpServletRequest req, Class<T> type) {
        UPage<T> out = body == null ? new UPage<>() : body;
        applyQueryPage(out, req);
        applyQueryUser(out, req);
        if (out.getData() == null) {
            JsonNode node = jsonNodeFromQuery(req);
            if (node != null && !node.isNull() && !node.isMissingNode()) {
                out.setData(MAPPER.convertValue(node, type));
            }
        }
        return out;
    }

    public static <T> T bean(Request<T> body, HttpServletRequest req, Class<T> type) {
        if (body != null && body.getData() != null) {
            return body.getData();
        }
        JsonNode node = jsonNodeFromQuery(req);
        if (node == null || node.isNull() || node.isMissingNode()) {
            return null;
        }
        return MAPPER.convertValue(node, type);
    }

    private static void applyQueryPage(Page<?> envelope, HttpServletRequest req) {
        if (req == null || envelope == null) {
            return;
        }
        String page = req.getParameter("page");
        if (page != null && !page.isBlank()) {
            envelope.setPage(parseInt(page, envelope.getPage()));
        }
        String size = req.getParameter("size");
        if (size != null && !size.isBlank()) {
            envelope.setSize(parseInt(size, envelope.getSize()));
        }
    }

    private static void applyQueryUser(UPage<?> envelope, HttpServletRequest req) {
        if (req == null || envelope == null) {
            return;
        }
        String user = req.getParameter("user");
        if (user != null && !user.isBlank() && (envelope.getUser() == null || envelope.getUser().isBlank())) {
            envelope.setUser(user.trim());
        }
    }

    private static int parseInt(String raw, int fallback) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (Exception ignored) {
            return fallback;
        }
    }

    public static JsonNode jsonNodeFromQuery(HttpServletRequest req) {
        if (req == null) {
            return null;
        }
        return jsonNodeFromParams(req.getParameterMap());
    }

    public static JsonNode jsonNodeFromParams(Map<String, String[]> params) {
        if (params == null || params.isEmpty()) {
            return null;
        }
        String[] dataVals = params.get("data");
        if (dataVals != null) {
            for (String raw : dataVals) {
                JsonNode parsed = parseJsonObject(raw);
                if (parsed != null) {
                    return parsed;
                }
            }
        }
        ObjectNode root = MAPPER.createObjectNode();
        boolean any = false;
        for (Map.Entry<String, String[]> entry : params.entrySet()) {
            String key = entry.getKey();
            if (key == null) {
                continue;
            }
            List<String> path = envelopePath(key);
            if (path == null || path.isEmpty()) {
                continue;
            }
            String[] values = entry.getValue();
            if (values == null || values.length == 0) {
                continue;
            }
            for (String value : values) {
                putPath(root, path, value);
                any = true;
            }
        }
        return any ? root : null;
    }

    static List<String> envelopePath(String key) {
        if (key.startsWith("data.")) {
            String rest = key.substring("data.".length());
            if (rest.isEmpty()) {
                return null;
            }
            List<String> path = new ArrayList<>();
            for (String part : rest.split("\\.")) {
                if (!part.isEmpty()) {
                    path.add(part);
                }
            }
            return path.isEmpty() ? null : path;
        }
        if (!key.startsWith("data[")) {
            return null;
        }
        List<String> path = new ArrayList<>();
        int i = "data".length();
        while (i < key.length()) {
            if (key.charAt(i) != '[') {
                return null;
            }
            int end = key.indexOf(']', i + 1);
            if (end < 0) {
                return null;
            }
            path.add(key.substring(i + 1, end));
            i = end + 1;
        }
        return path.isEmpty() ? null : path;
    }

    private static JsonNode parseJsonObject(String raw) {
        if (raw == null) {
            return null;
        }
        String text = raw.trim();
        if (text.isEmpty() || text.charAt(0) != '{') {
            return null;
        }
        try {
            JsonNode node = MAPPER.readTree(text);
            if (node != null && node.isObject()) {
                return node;
            }
        } catch (Exception ignored) {
            return null;
        }
        return null;
    }

    private static void putPath(ObjectNode root, List<String> path, String value) {
        JsonNode cursor = root;
        for (int i = 0; i < path.size(); i++) {
            String seg = path.get(i);
            boolean last = i == path.size() - 1;
            String next = last ? null : path.get(i + 1);
            boolean nextIndex = next != null && (next.isEmpty() || isIndex(next));
            if (cursor instanceof ObjectNode obj) {
                if (seg.isEmpty()) {
                    return;
                }
                if (last) {
                    if (obj.get(seg) instanceof ArrayNode arr) {
                        arr.add(scalar(value));
                    } else {
                        obj.set(seg, scalar(value));
                    }
                    return;
                }
                JsonNode child = obj.get(seg);
                if (child == null || child.isNull() || (!child.isObject() && !child.isArray())) {
                    child = nextIndex ? MAPPER.createArrayNode() : MAPPER.createObjectNode();
                    obj.set(seg, child);
                }
                cursor = child;
            } else if (cursor instanceof ArrayNode arr) {
                if (seg.isEmpty()) {
                    if (last) {
                        arr.add(scalar(value));
                        return;
                    }
                    JsonNode child = nextIndex ? MAPPER.createArrayNode() : MAPPER.createObjectNode();
                    arr.add(child);
                    cursor = child;
                    continue;
                }
                if (!isIndex(seg)) {
                    return;
                }
                int idx = Integer.parseInt(seg);
                while (arr.size() <= idx) {
                    arr.addNull();
                }
                if (last) {
                    arr.set(idx, scalar(value));
                    return;
                }
                JsonNode child = arr.get(idx);
                if (child == null || child.isNull() || (!child.isObject() && !child.isArray())) {
                    child = nextIndex ? MAPPER.createArrayNode() : MAPPER.createObjectNode();
                    arr.set(idx, child);
                }
                cursor = child;
            } else {
                return;
            }
        }
    }

    private static JsonNode scalar(String value) {
        if (value == null) {
            return MAPPER.nullNode();
        }
        String text = value.trim();
        if ("true".equalsIgnoreCase(text) || "false".equalsIgnoreCase(text)) {
            return MAPPER.getNodeFactory().booleanNode(Boolean.parseBoolean(text));
        }
        if (isInteger(text)) {
            try {
                long n = Long.parseLong(text);
                if (n >= Integer.MIN_VALUE && n <= Integer.MAX_VALUE) {
                    return MAPPER.getNodeFactory().numberNode((int) n);
                }
                return MAPPER.getNodeFactory().numberNode(n);
            } catch (NumberFormatException ignored) {
                return MAPPER.getNodeFactory().textNode(value);
            }
        }
        return MAPPER.getNodeFactory().textNode(value);
    }

    private static boolean isIndex(String seg) {
        if (seg == null || seg.isEmpty()) {
            return false;
        }
        for (int i = 0; i < seg.length(); i++) {
            if (!Character.isDigit(seg.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean isInteger(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        int i = 0;
        if (text.charAt(0) == '-' || text.charAt(0) == '+') {
            if (text.length() == 1) {
                return false;
            }
            i = 1;
        }
        for (; i < text.length(); i++) {
            if (!Character.isDigit(text.charAt(i))) {
                return false;
            }
        }
        return true;
    }
}
