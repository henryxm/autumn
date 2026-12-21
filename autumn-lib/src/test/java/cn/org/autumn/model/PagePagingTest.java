package cn.org.autumn.model;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PagePagingTest {

    @Test
    void normalizeClampsPageAndSize() {
        Page<String> page = new Page<>();
        page.setPage(0);
        page.setSize(0);
        page.normalize(50);
        assertEquals(1, page.getPage());
        assertEquals(20, page.getSize());
        page.setSize(100);
        page.normalize(50);
        assertEquals(50, page.getSize());
        assertEquals(0, page.offset());
        page.setPage(2);
        assertEquals(50, page.offset());
    }

    @Test
    void offsetUsesClampedDefaults() {
        Page<String> page = new Page<>();
        page.setPage(0);
        page.setSize(0);
        assertEquals(0, page.offset());
    }

    @Test
    void pagesEchoLimitAndScanTotal() {
        List<String> rows = List.of("a", "b");
        Pages<String> pages = Pages.pages(rows, 1, 20, 40);
        assertEquals(1, pages.getPage());
        assertEquals(2, pages.getSize());
        assertEquals(20, pages.getLimit());
        assertEquals(40, pages.getTotal());
        assertEquals(21, Pages.scanTotal(true, 1, 20, 20));
        assertEquals(21, Pages.scanTotal(false, 2, 20, 21));
    }

    @Test
    void epagesFactoryCopiesEnvelope() {
        EPages<String, String> pages = EPages.of(List.of("a"), 2, 20, 21, "title");
        assertEquals("title", pages.getData());
        assertEquals(2, pages.getPage());
        assertEquals(20, pages.getLimit());
        assertEquals(1, pages.getSize());
    }

    @Test
    void pageFillSliceAndProbe() {
        List<Integer> source = new ArrayList<>();
        for (int i = 1; i <= 40; i++) {
            source.add(i);
        }
        Pages<Integer> second = PageFill.ofSlice(source, 2, 20);
        assertEquals(20, second.getList().size());
        assertEquals(21, second.getList().get(0));
        assertFalse(2 * second.getLimit() < second.getTotal());

        List<Integer> fetched = source.subList(0, 21);
        Pages<Integer> first = PageFill.ofProbe(fetched, 1, 20);
        assertEquals(20, first.getList().size());
        assertTrue(1 * first.getLimit() < first.getTotal());
    }

    @Test
    void scanValidSkipsNulls() {
        List<String> rows = new ArrayList<>();
        rows.add("");
        for (int i = 1; i <= 21; i++) {
            rows.add("n" + i);
        }
        Page<String> env = new Page<>();
        env.setPage(1);
        env.setSize(20);
        Pages<String> first = PageFill.scanValid(env, 20, (limit, offset) -> slice(rows, limit, offset), s -> s == null || s.isEmpty() ? null : s);
        assertEquals(20, first.getList().size());
        assertTrue(1 * 20 < first.getTotal());
        env.setPage(2);
        Pages<String> second = PageFill.scanValid(env, 20, (limit, offset) -> slice(rows, limit, offset), s -> s == null || s.isEmpty() ? null : s);
        assertEquals(1, second.getList().size());
        assertEquals("n21", second.getList().get(0));
        assertFalse(2 * 20 < second.getTotal());
    }

    @Test
    void pageBindGetQuery() {
        HttpServletRequest req = (HttpServletRequest) Proxy.newProxyInstance(
                HttpServletRequest.class.getClassLoader(),
                new Class<?>[] {HttpServletRequest.class},
                (proxy, method, args) -> {
                    if ("getParameter".equals(method.getName()) && args != null && args.length == 1) {
                        String key = String.valueOf(args[0]);
                        if ("page".equals(key)) {
                            return "2";
                        }
                        if ("size".equals(key)) {
                            return "5";
                        }
                        return null;
                    }
                    if ("getParameterMap".equals(method.getName())) {
                        Map<String, String[]> params = new HashMap<>();
                        params.put("data[version]", new String[] {"1.0"});
                        return params;
                    }
                    Class<?> type = method.getReturnType();
                    if (type == boolean.class) {
                        return false;
                    }
                    if (type == int.class) {
                        return 0;
                    }
                    return null;
                });
        Page<QueryData> envelope = PageBind.page(null, req, QueryData.class);
        assertEquals(2, envelope.getPage());
        assertEquals(5, envelope.getSize());
        assertEquals("1.0", envelope.getData().version);
        JsonNode node = PageBind.jsonNodeFromQuery(req);
        assertEquals("1.0", node.get("version").asText());
    }

    public static class QueryData {
        public String version;
    }

    private static List<String> slice(List<String> all, int limit, int offset) {
        if (offset >= all.size()) {
            return List.of();
        }
        return all.subList(offset, Math.min(all.size(), offset + limit));
    }
}
