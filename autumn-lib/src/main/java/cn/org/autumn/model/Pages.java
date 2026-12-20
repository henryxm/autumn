package cn.org.autumn.model;

import cn.org.autumn.annotation.SearchType;
import cn.org.autumn.search.IPages;
import cn.org.autumn.search.Result;
import io.swagger.v3.oas.annotations.media.Schema;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 列表分页出参。作为 {@code Response.data}。
 *
 * <p>四个整数各司其职，字段名各用一个完整英文单词：
 * <ul>
 *   <li>{@code page}：回显请求页码，从 1 起。</li>
 *   <li>{@code size}：本页 {@code list} 的实际条数，等于 {@code list.size()}。末页不足一页时会小于请求页大小。</li>
 *   <li>{@code limit}：规范化后的请求页大小。取 {@code Page.normalize(maxSize)} 之后的 {@code Page.size}，即钳制后客户端本页最多要多少条。</li>
 *   <li>{@code total}：总行数。精确计数写真实行数；扫描填页且无法精确计数时走 {@link #scanTotal(boolean, int, int, int)}。</li>
 * </ul>
 *
 * <p>{@code size} 与 {@code limit} 不是同一个意思。例如请求 {@code size=20} 且规范化后仍为 20，本页只剩 2 条时：
 * {@code size=2}，{@code limit=20}。客户端判断是否还有下一页必须用 {@code limit}：
 * {@code page * limit < total}。不得把响应 {@code size} 当作请求页大小。{@code limit} 为 0 时，
 * 客户端才回落自己发出的请求 {@code size}。
 *
 * <p>入参信封仍用 {@link Page#getSize()}（请求要多少条），不要在请求里发明 {@code limit}。
 */
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Schema(name = "数据列表")
@SearchType("Pages")
public class Pages<T> extends DefaultEncrypt implements IPages<T>, Serializable {

    private static final long serialVersionUID = 1L;

    Result result = new Result(Pages.class);

    @Schema(name = "列表")
    List<T> list;

    /** 回显请求页码，从 1 起。 */
    @Schema(name = "页数")
    int page = 0;

    /**
     * 本页 {@code list} 的实际条数。
     * 工厂写入 {@code rows.size()}，与请求页大小无关。
     */
    @Schema(name = "本页条数")
    int size = 0;

    /**
     * 规范化后的请求页大小（钳制后）。
     * 对应入参 {@link Page#getSize()} 经 {@link Page#normalize(int)} 的结果，供客户端按
     * {@code page * limit < total} 判断下一页。
     */
    @Schema(name = "请求页大小")
    int limit = 0;

    /** 总行数。扫描填页无法精确计数时，仍有下一页则写 {@code page * limit + 1}。 */
    @Schema(name = "总数")
    int total = 0;

    /**
     * 单条包装成首页。
     * {@code page=1}，{@code size=1}，{@code limit=1}，{@code total=1}。
     */
    public static <T> Pages<T> single(T t) {
        Pages<T> pages = new Pages<>();
        if (null != t) {
            List<T> list = new ArrayList<>();
            list.add(t);
            pages.setList(list);
            pages.setPage(1);
            pages.setSize(1);
            pages.setLimit(1);
            pages.setTotal(1);
        }
        return pages;
    }

    /**
     * 整表当作一页。
     * {@code size}、{@code limit}、{@code total} 都写 {@code list.size()}，因为没有单独的请求页大小。
     */
    public static <T> Pages<T> pages(List<T> list) {
        Pages<T> pages = new Pages<>();
        if (null != list) {
            pages.setList(list);
            pages.setPage(1);
            pages.setSize(list.size());
            pages.setLimit(list.size());
            pages.setTotal(list.size());
        }
        return pages;
    }

    /**
     * 只带回显页码与总数。
     * {@code limit} 写 0：调用方未给出规范化请求页大小。客户端缺省或 0 时回落自己发出的请求 {@code size}。
     */
    public static <T> Pages<T> pages(List<T> list, int page, int total) {
        return pages(list, page, 0, total);
    }

    /**
     * 标准分页组装。
     *
     * @param list  本页行；{@code null} 当作空列表
     * @param page  请求页码，小于 1 时钳到 1
     * @param limit 规范化后的请求页大小；{@code <=0} 写 0，表示未回显
     * @param total 总行数，负数按 0
     */
    public static <T> Pages<T> pages(List<T> list, int page, int limit, int total) {
        Pages<T> pages = new Pages<>();
        List<T> rows = list == null ? new ArrayList<>() : list;
        pages.setList(rows);
        pages.setPage(Page.clampPage(page));
        pages.setSize(rows.size());
        pages.setLimit(limit > 0 ? limit : 0);
        pages.setTotal(Math.max(0, total));
        return pages;
    }

    /**
     * 扫描填页且无法精确计数时估算 {@code total}。
     * 仍有下一页：{@code total = page * limit + 1}，使 {@code page * limit < total} 成立。
     * 已到末页：写已消费条数 {@code consumed}。
     *
     * @param more     是否还能再取出至少一条有效行
     * @param page     当前页码
     * @param limit    规范化后的请求页大小
     * @param consumed 已消费条数，通常由 {@link #consumed(int, int, int)} 计算
     */
    public static int scanTotal(boolean more, int page, int limit, int consumed) {
        if (more) {
            long n = (long) Page.clampPage(page) * Page.clampSize(limit) + 1L;
            return n > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) n;
        }
        return Math.max(0, consumed);
    }

    /**
     * 已消费条数：前 {@code page-1} 页按 {@code limit} 计，加上本页实际条数。
     * 末页 {@code listSize} 可小于 {@code limit}。
     */
    public static int consumed(int page, int limit, int listSize) {
        return Math.max(0, (Page.clampPage(page) - 1) * Page.clampSize(limit) + Math.max(0, listSize));
    }

    /** {@code long} 总数收成 {@code int}；非正写 0，超出 {@code int} 上限则封顶。 */
    public static int intTotal(long total) {
        if (total <= 0L) {
            return 0;
        }
        return total > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) total;
    }
}
