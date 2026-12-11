package cn.org.autumn.table.data;

import cn.org.autumn.table.annotation.Column;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** isUnique 默认可空性：默认 NOT NULL；uniqueAllowNull 保留可空唯一。 */
public class ColumnInfoUniqueAllowNullTest {

    static class Sample {
        @Column(comment = "业务主键", length = 32, isUnique = true)
        private String uuid;

        @Column(comment = "可选别名", length = 64, isUnique = true, uniqueAllowNull = true)
        private String aliasId;
    }

    @Test
    void uniqueDefaultsNotNull() throws Exception {
        ColumnInfo info = new ColumnInfo(Sample.class.getDeclaredField("uuid"));
        assertTrue(info.isUnique());
        assertFalse(info.isNull());
    }

    @Test
    void uniqueAllowNullKeepsNullable() throws Exception {
        ColumnInfo info = new ColumnInfo(Sample.class.getDeclaredField("aliasId"));
        assertTrue(info.isUnique());
        assertTrue(info.isNull());
    }
}
