package cn.org.autumn.table.annotation;

import cn.org.autumn.table.annotation.sql.CharacterSet;
import cn.org.autumn.table.annotation.sql.Collation;
import cn.org.autumn.table.data.DataType;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Inherited
public @interface Column{

	/**
	 * 字段名
     *
	 * @return 字段名
	 */
	public String value() default "";

	/**
	 * 字段类型
	 * 
	 * @return 字段类型
	 */
	public String type() default DataType.VARCHAR;

	/**
	 * 字段长度，默认 255（表示「未显式指定」时常用占位）。
	 * <p>对基本类型 / 包装类型字段，建表时由 {@link cn.org.autumn.table.data.ColumnLengthCorrection}
	 * 与 {@link cn.org.autumn.table.data.ColumnInfo} 按 MySQL 规范自动收敛（如 int→11、bigint→20），
	 * 可不写本属性；若写了超出合理范围的值也会被校正。
	 *
	 * @return 字段长度，默认是255
	 */
	public int length() default 255;

	/**
	 * 小数点长度，默认是-1
	 * 
	 * @return 小数点长度，默认是-1
	 */
	public int decimalLength() default -1;

	/**
	 * 是否为可以为null，true是可以，false是不可以，默认为true
	 * 
	 * @return 是否为可以为null，true是可以，false是不可以，默认为true
	 */
	public boolean isNull() default true;

	/**
	 * 是否是主键，默认false
	 * 
	 * @return 是否是主键，默认false
	 */
	public boolean isKey() default false;

	/**
	 * 是否自动递增，默认false 只有主键才能使用
	 * 
	 * @return 是否自动递增，默认false 只有主键才能使用
	 */
	public boolean isAutoIncrement() default false;

	/**
	 * 默认值，默认为 {@code NULL}（DDL 不输出 DEFAULT）。
	 * <p>MySQL 字面量 DEFAULT：数值/tinyint 不带引号；{@code CURRENT_TIMESTAMP} 等时间函数裸写；
	 * 字符串加引号（VARCHAR 空串为 {@code DEFAULT ''}）。
	 * <p>TEXT/BLOB/JSON/GEOMETRY 等及 {@code AUTO_INCREMENT} 不能带字面量 DEFAULT；若仍赋值（含空串
	 * {@code ""}），{@link cn.org.autumn.table.data.ColumnDefaultRules} 会忽略并 WARN。
	 * MySQL 8.0.13+ 括号表达式（如 {@code (JSON_OBJECT())}、{@code ('')}）会保留。
	 * 数值/日期类型上的空串默认值同样清理。
	 *
	 * @return 默认值，默认为null
	 */
	public String defaultValue() default "NULL";
	
	/**
	 * 是否是唯一，默认 false。
	 * <p>与同字段上的 {@link cn.org.autumn.table.annotation.Index} 同时存在时，以本属性为准：{@code isUnique=true}
	 * 时字段级 {@code @Index} 会被 {@link cn.org.autumn.table.data.TableInfo} 忽略，并打日志提示删除冗余 {@code @Index}。
	 * <p>默认唯一列会落成 {@code NOT NULL}；可选别名等「可空唯一」场景须同时 {@link #uniqueAllowNull()}{@code = true}
	 *（MySQL 多行 {@code NULL} 不冲突；勿用空串占位）。
	 *
	 * @return 是否是唯一，默认false
	 */
	public boolean isUnique() default false;

	/**
	 * 可空唯一：仅当 {@link #isUnique()} 为 true 时生效。
	 * <p>为 true 时列允许 {@code NULL}（多行 NULL 不撞 UNIQUE）；为 false（默认）时唯一列强制 {@code NOT NULL}（兼容历史业务主键）。
	 *
	 * @return 是否允许唯一列为空，默认 false
	 */
	public boolean uniqueAllowNull() default false;

	/**
	 * 字段注释（会写入库表 COMMENT 与生成实体注解）。
	 * <p>与框架多语言/列表表头约定：若需「短标题 + 详细说明」，使用英文冒号分隔——
	 * {@code BaseService#getLanguageItemsInternal()} 等对 {@code comment} 含 {@code :} 时仅取<strong>第一个冒号之前</strong>作为展示用短标题，
	 * 冒号之后为详述（不进入该短标题位）。建议冒号前 1～4 个汉字（或等价短词）作表头，冒号后写完整业务说明。
	 *
	 * @return 字段注释
	 */
	public String comment() default "";

	/**
	 * 列字符集；{@link CharacterSet#INHERIT} 表示继承表默认，不在列上生成 {@code CHARACTER SET}。
	 */
	CharacterSet charset() default CharacterSet.INHERIT;

	/**
	 * 列排序规则；{@link Collation#INHERIT} 表示继承表默认，不在列上生成 {@code COLLATE}。
	 */
	Collation collation() default Collation.INHERIT;
}
