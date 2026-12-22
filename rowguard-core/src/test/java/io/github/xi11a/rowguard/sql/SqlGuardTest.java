package io.github.xi11a.rowguard.sql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.xi11a.rowguard.model.ColumnMapping;
import io.github.xi11a.rowguard.model.EntityMapping;
import io.github.xi11a.rowguard.model.EnumMapping;
import io.github.xi11a.rowguard.model.EnumStyle;
import io.github.xi11a.rowguard.model.InheritanceKind;
import io.github.xi11a.rowguard.model.JavaKind;
import io.github.xi11a.rowguard.rule.Probe;
import io.github.xi11a.rowguard.rule.Rule;
import io.github.xi11a.rowguard.rule.RuleContext;
import io.github.xi11a.rowguard.rule.Rules;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SqlGuardTest {

  @ParameterizedTest
  @ValueSource(
      strings = {
        "SELECT COUNT(*) FROM \"public\".\"employees\" WHERE \"status\" IS NOT NULL",
        "  select id, updated_at from public.employees where deleted = 'DROP TABLE' ;  ",
        "-- leading comment\nSELECT 1",
        "/* block /* nested */ comment */ SELECT \"id\" FROM \"public\".\"t\""
      })
  void acceptsValidSelectStatements(String sql) {
    assertThat(SqlGuard.check(sql)).isEqualTo(sql);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "",
        "   ",
        "-- comment only",
        "INSERT INTO employees VALUES (1)",
        "UPDATE employees SET grade = 1",
        "DELETE FROM employees",
        "DROP TABLE employees",
        "ALTER TABLE employees ADD COLUMN x INT",
        "TRUNCATE TABLE employees",
        "CREATE TABLE foo (id INT)",
        "COMMIT",
        "SET TRANSACTION READ ONLY",
        "SELECT 1; DROP TABLE employees",
        "SELECT * INTO temp_copy FROM employees",
        "SELECT 1 FOR UPDATE",
        "SELECT 'unterminated"
      })
  void rejectsNonSelectOrUnsafeStatements(String sql) {
    assertThatThrownBy(() -> SqlGuard.check(sql)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void allM2RuleProbesAlwaysProduceValidSelectStatements() {
    EntityMapping entity =
        new EntityMapping(
            "Employee",
            "demo.hr.Employee",
            "public",
            "employees",
            List.of("id"),
            InheritanceKind.NONE,
            List.of());

    ColumnMapping stringEnum =
        new ColumnMapping(
            "status",
            "status",
            JavaKind.ENUM,
            "demo.hr.EmploymentStatus",
            false,
            true,
            null,
            false,
            new EnumMapping(EnumStyle.STRING, List.of("ACTIVE", "ON_LEAVE"), false),
            false,
            false);

    ColumnMapping ordinalEnum =
        new ColumnMapping(
            "type",
            "type",
            JavaKind.ENUM,
            "demo.hr.LeaveType",
            false,
            true,
            null,
            false,
            new EnumMapping(EnumStyle.ORDINAL, List.of("ANNUAL", "SICK"), false),
            false,
            false);

    ColumnMapping primitiveCol =
        new ColumnMapping(
            "grade",
            "grade",
            JavaKind.PRIMITIVE,
            "int",
            true,
            false,
            null,
            false,
            null,
            false,
            false);

    ColumnMapping boundedNonNullString =
        new ColumnMapping(
            "bio",
            "bio",
            JavaKind.STRING,
            "java.lang.String",
            false,
            false,
            200,
            true,
            null,
            false,
            false);

    RuleContext ctx = RuleContext.defaults();
    for (ColumnMapping col : List.of(stringEnum, ordinalEnum, primitiveCol, boundedNonNullString)) {
      for (Rule rule : Rules.all()) {
        if (rule.appliesTo(col, ctx)) {
          Probe probe = rule.buildProbe(entity, col, "public", entity.table(), col.column(), ctx);
          assertThat(SqlGuard.check(probe.countSql())).isEqualTo(probe.countSql());
          assertThat(SqlGuard.check(probe.sampleSql())).isEqualTo(probe.sampleSql());
          assertThat(probe.countSql().trim().toUpperCase()).startsWith("SELECT ");
          assertThat(probe.sampleSql().trim().toUpperCase()).startsWith("SELECT ");
        }
      }
    }
  }
}
