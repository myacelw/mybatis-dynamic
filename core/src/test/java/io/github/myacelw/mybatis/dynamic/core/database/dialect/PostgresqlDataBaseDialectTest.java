package io.github.myacelw.mybatis.dynamic.core.database.dialect;

import io.github.myacelw.mybatis.dynamic.core.metadata.table.Column;
import io.github.myacelw.mybatis.dynamic.core.metadata.table.Table;
import io.github.myacelw.mybatis.dynamic.core.metadata.vo.Sql;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class PostgresqlDataBaseDialectTest {

    private final PostgresqlDataBaseDialect dialect = new PostgresqlDataBaseDialect();

    @Test
    public void testAlterColumnTypeWithoutRename() {
        Table table = new Table("TEST_TABLE", "public");
        Column newColumn = column("NAME", "VARCHAR", 128, null);
        Column oldColumn = column("NAME", "VARCHAR", 64, null);

        List<Sql> sqlList = dialect.getAlterColumnTypeSql(table, newColumn, oldColumn);

        assertEquals(1, sqlList.size());
        assertEquals("ALTER TABLE public.TEST_TABLE ALTER COLUMN NAME TYPE VARCHAR(128) USING NAME::VARCHAR(128)",
                sqlList.get(0).getSql());
    }

    @Test
    public void testAlterColumnDefaultWithoutRename() {
        Table table = new Table("TEST_TABLE", "public");
        Column newColumn = column("NAME", "VARCHAR", 64, "'x'");
        Column oldColumn = column("NAME", "VARCHAR", 64, null);

        List<Sql> sqlList = dialect.getAlterColumnTypeSql(table, newColumn, oldColumn);

        assertEquals(1, sqlList.size());
        assertEquals("ALTER TABLE public.TEST_TABLE ALTER COLUMN NAME SET DEFAULT 'x'",
                sqlList.get(0).getSql());
    }

    @Test
    public void testAlterColumnRenameAndTypeAndDefault() {
        Table table = new Table("TEST_TABLE", "public");
        Column newColumn = column("NEW_NAME", "VARCHAR", 128, "'x'");
        Column oldColumn = column("OLD_NAME", "VARCHAR", 64, null);

        List<Sql> sqlList = dialect.getAlterColumnTypeSql(table, newColumn, oldColumn);

        assertEquals(1, sqlList.size());
        assertEquals("ALTER TABLE public.TEST_TABLE RENAME COLUMN OLD_NAME TO NEW_NAME,"
                        + " ALTER COLUMN NEW_NAME TYPE VARCHAR(128) USING NEW_NAME::VARCHAR(128),"
                        + " ALTER COLUMN NEW_NAME SET DEFAULT 'x'",
                sqlList.get(0).getSql());
    }

    private Column column(String columnName, String dataType, Integer length, String defaultValue) {
        Column column = new Column();
        column.setColumnName(columnName);
        column.setDataType(dataType);
        column.setCharacterMaximumLength(length);
        column.setDefaultValue(defaultValue);
        return column;
    }
}
