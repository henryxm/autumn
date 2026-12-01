package cn.org.autumn.modules.sys.entity;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class JsonConfigRefreshResult implements Serializable {
    private static final long serialVersionUID = 1L;

    private String paramKey;
    private String className;
    private boolean changed;
    private List<String> addedFields = new ArrayList<>();
    private List<String> fixes = new ArrayList<>();
    private String message;
    /** 仅预览补全时回传合并后的明文 JSON；写库刷新不填，避免批量响应带出全部配置。 */
    private String json;
}
