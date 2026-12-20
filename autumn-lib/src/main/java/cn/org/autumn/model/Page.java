package cn.org.autumn.model;

import cn.org.autumn.search.IPage;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 列表分页入参信封。{@code page}/{@code size} 在顶层，业务条件在 {@code data}。
 *
 * <p>{@code size} 是客户端请求的页大小（要多少条）。规范化后由 Host 写入响应 {@link Pages#getLimit()}。
 * 响应 {@link Pages#getSize()} 是本页实际条数，不要与本字段混用。
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Page<T> extends Request<T> implements IPage<T> {

    public static final int DEFAULT_PAGE = 1;
    public static final int DEFAULT_SIZE = 20;

    /** 页码，从 1 起。 */
    @Schema(name = "页数")
    private int page = DEFAULT_PAGE;

    /**
     * 请求页大小。默认 20。
     * {@link #normalize(int)} 会把 {@code <=0} 写成 20，并按业务上限钳制。
     * 规范化结果回显到响应 {@code Pages.limit}。
     */
    @Schema(name = "请求页大小")
    private int size = DEFAULT_SIZE;

    public Page(T data) {
        super(data);
    }

    /**
     * 原地钳制 {@code page}/{@code size}。
     * {@code maxSize <= 0} 表示不设上限。规范化后的 {@code size} 应写入响应 {@code Pages.limit}。
     */
    public Page<T> normalize() {
        return normalize(0);
    }

    /**
     * 原地钳制 {@code page}/{@code size}。
     * {@code page < 1} → 1；{@code size <= 0} → 20；超过 {@code maxSize} 则封顶。
     * 规范化后的 {@code size} 应写入响应 {@code Pages.limit}。
     */
    public Page<T> normalize(int maxSize) {
        this.page = clampPage(this.page);
        this.size = clampSize(this.size, maxSize);
        return this;
    }

    public int offset() {
        return (clampPage(page) - 1) * clampSize(size, 0);
    }

    public int page() {
        return page;
    }

    public int size() {
        return size;
    }

    public static int clampPage(int raw) {
        return raw < 1 ? DEFAULT_PAGE : raw;
    }

    public static int clampSize(int raw) {
        return clampSize(raw, 0);
    }

    public static int clampSize(int raw, int maxSize) {
        int size = raw <= 0 ? DEFAULT_SIZE : raw;
        if (maxSize > 0 && size > maxSize) {
            return maxSize;
        }
        return size;
    }
}
