package cn.org.autumn.modules.sys.dao.sql;

import cn.org.autumn.database.runtime.RuntimeSql;

/**
 * {@link cn.org.autumn.modules.sys.dao.SysConfigDao} 可移植 SQL。
 */
public class SysConfigDaoSql extends RuntimeSql {

    public String queryByKey() {
        return "SELECT * FROM " + quote("sys_config") + " WHERE " + quote("param_key") + " = #{paramKey}";
    }

    public String hasKey() {
        return "SELECT COUNT(*) FROM " + quote("sys_config") + " WHERE " + quote("param_key") + " = #{paramKey}";
    }

    public String updateValueByKey() {
        return "UPDATE " + quote("sys_config") + " SET " + quote("param_value") + " = #{paramValue} WHERE " + quote("param_key") + " = #{paramKey}";
    }

    /**
     * 仅更新元数据，不改 {@code param_value}，避免启动 put 在解密失败时把密文再写一遍。
     */
    public String updateMetadataByKey() {
        return "UPDATE " + quote("sys_config") + " SET "
                + quote("remark") + " = #{remark}, "
                + quote("category") + " = #{category}, "
                + quote("type") + " = #{type}, "
                + quote("options") + " = #{options}, "
                + quote("readonly") + " = #{readonly}, "
                + quote("name") + " = #{name}, "
                + quote("description") + " = #{description} "
                + "WHERE " + quote("param_key") + " = #{paramKey}";
    }
}
