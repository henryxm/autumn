package cn.org.autumn.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 列表分页出参，并附带列表外业务载荷 {@code data}。
 * 分页四字段语义与 {@link Pages} 相同：{@code size} 为本页条数，{@code limit} 为规范化后的请求页大小。
 */
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Schema(name = "数据列表扩展")
public class EPages<T, D> extends Pages<T> {

    @Schema(name = "扩展数据")
    private D data;

    /**
     * 由 {@link Pages#pages(List, int, int, int)} 组装列表信封，再写入 {@code data}。
     *
     * @param limit 规范化后的请求页大小，写入 {@link Pages#getLimit()}
     */
    public static <T, D> EPages<T, D> of(List<T> list, int page, int limit, int total, D data) {
        Pages<T> base = Pages.pages(list, page, limit, total);
        EPages<T, D> out = new EPages<>();
        out.setList(base.getList());
        out.setPage(base.getPage());
        out.setSize(base.getSize());
        out.setLimit(base.getLimit());
        out.setTotal(base.getTotal());
        out.setData(data);
        return out;
    }
}
