package cn.org.autumn.model;

import java.util.ArrayList;
import java.util.List;

/**
 * 分页填页助手。Host 提供行数据；本类型按页切片、探测 {@code size+1}、扫描有效行，并写入 {@link Pages}。
 *
 * <p>方法参数 {@code pageSize} 表示规范化后的请求页大小，写入响应 {@link Pages#getLimit()}。
 * {@link Loader#load(int, int)} 的 {@code limit} 是本次 SQL/扫描批量条数，与响应字段 {@code Pages.limit} 不是同一层含义：
 * 批量通常取 {@code pageSize+1} 或更大，用来判断是否还有下一页或跳过无效行。
 */
public final class PageFill {

    private PageFill() {
    }

    /** SQL {@code LIMIT}：规范化页大小再加 1，多取 1 条判断是否还有下一页。 */
    public static int fetchSize(int pageSize) {
        return Page.clampSize(pageSize) + 1;
    }

    public static <T> List<T> slice(List<T> source, int page, int pageSize) {
        List<T> rows = source == null ? List.of() : source;
        int p = Page.clampPage(page);
        int s = Page.clampSize(pageSize);
        int from = (p - 1) * s;
        if (from >= rows.size()) {
            return new ArrayList<>();
        }
        int to = Math.min(rows.size(), from + s);
        return new ArrayList<>(rows.subList(from, to));
    }

    /**
     * 内存整表切片。{@code total} 为源列表长度；{@code Pages.limit} 写钳制后的 {@code pageSize}。
     */
    public static <T> Pages<T> ofSlice(List<T> source, int page, int pageSize) {
        List<T> rows = source == null ? List.of() : source;
        return Pages.pages(slice(rows, page, pageSize), page, Page.clampSize(pageSize), rows.size());
    }

    /**
     * 对已取出的 {@code size+1} 探测结果截成一页，并用 {@link Pages#scanTotal} 写 {@code total}。
     * 响应 {@code limit} 为钳制后的请求页大小。
     */
    public static <T> Pages<T> ofProbe(List<T> fetched, int page, int pageSize) {
        int s = Page.clampSize(pageSize);
        List<T> rows = fetched == null ? new ArrayList<>() : new ArrayList<>(fetched);
        boolean more = rows.size() > s;
        if (more) {
            rows = new ArrayList<>(rows.subList(0, s));
        }
        int total = Pages.scanTotal(more, page, s, Pages.consumed(page, s, rows.size()));
        return Pages.pages(rows, page, s, total);
    }

    @FunctionalInterface
    public interface Loader<T> {
        List<T> load(int limit, int offset);
    }

    @FunctionalInterface
    public interface Mapper<S, T> {
        T map(S row);
    }

    /**
     * 从可能含无效行的 SQL/扫描源填满一页。
     * {@code mapper} 返回 {@code null} 则跳过该行。用有效行 {@code size+1} 探测写 {@code total}。
     * 响应 {@code limit} 为 {@code envelope.normalize(maxSize)} 之后的请求页大小。
     */
    public static <S, T> Pages<T> scanValid(Page<?> envelope, int maxSize, Loader<S> loader, Mapper<S, T> mapper) {
        Page<?> pageEnv = envelope == null ? new Page<>() : envelope;
        pageEnv.normalize(maxSize);
        int page = pageEnv.getPage();
        int size = pageEnv.getSize();
        int skip = (page - 1) * size;
        int batch = size + 1;
        int sqlOffset = 0;
        int validSeen = 0;
        List<T> collected = new ArrayList<>();
        boolean more = false;
        while (collected.size() < size && !more) {
            List<S> rows = loader.load(batch, sqlOffset);
            if (rows == null || rows.isEmpty()) {
                break;
            }
            for (S row : rows) {
                T item = mapper.map(row);
                if (item == null) {
                    continue;
                }
                if (validSeen < skip) {
                    validSeen++;
                    continue;
                }
                if (collected.size() >= size) {
                    more = true;
                    break;
                }
                collected.add(item);
            }
            sqlOffset += rows.size();
            if (rows.size() < batch) {
                break;
            }
        }
        if (!more && collected.size() >= size) {
            more = peekValid(loader, mapper, batch, sqlOffset);
        }
        int total = Pages.scanTotal(more, page, size, Pages.consumed(page, size, collected.size()));
        return Pages.pages(collected, page, size, total);
    }

    private static <S, T> boolean peekValid(Loader<S> loader, Mapper<S, T> mapper, int batch, int sqlOffset) {
        int offset = sqlOffset;
        while (true) {
            List<S> rows = loader.load(batch, offset);
            if (rows == null || rows.isEmpty()) {
                return false;
            }
            for (S row : rows) {
                if (mapper.map(row) != null) {
                    return true;
                }
            }
            offset += rows.size();
            if (rows.size() < batch) {
                return false;
            }
        }
    }
}
