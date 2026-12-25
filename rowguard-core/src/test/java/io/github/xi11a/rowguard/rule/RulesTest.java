package io.github.xi11a.rowguard.rule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.xi11a.rowguard.engine.IncrementalConfig;
import io.github.xi11a.rowguard.model.ColumnMapping;
import io.github.xi11a.rowguard.model.EntityMapping;
import io.github.xi11a.rowguard.model.EnumMapping;
import io.github.xi11a.rowguard.model.EnumStyle;
import io.github.xi11a.rowguard.model.ForeignKeyTarget;
import io.github.xi11a.rowguard.model.InheritanceKind;
import io.github.xi11a.rowguard.model.JavaKind;
import io.github.xi11a.rowguard.model.JsonShape;
import io.github.xi11a.rowguard.model.Severity;
import io.github.xi11a.rowguard.sql.SchemaIntrospector.ColumnMetadata;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RulesTest {

  private final EntityMapping sampleEntity =
      new EntityMapping(
          "Sample",
          "example.Sample",
          "public",
          "samples",
          List.of("tenant_id", "id"),
          InheritanceKind.NONE,
          List.of());

  @Test
  void rg001BuildsParameterizedTextArrayProbeWithTextCast() {
    Rule rg001 = new UnknownEnumStringRule();
    assertThat(rg001.id()).isEqualTo("RG001");
    assertThat(rg001.severity()).isEqualTo(Severity.ERROR);

    ColumnMapping col =
        new ColumnMapping(
            "status",
            "status",
            JavaKind.ENUM,
            "demo.hr.EmploymentStatus",
            false,
            true,
            null,
            false,
            new EnumMapping(EnumStyle.STRING, List.of("ACTIVE", "TERMINATED"), true),
            false,
            false);

    assertThat(rg001.appliesTo(col, RuleContext.defaults())).isTrue();
    assertThat(rg001.checkTypeCompatibility(col, new ColumnMetadata("status", "integer", "int4")))
        .contains("numeric");
    assertThat(
            rg001.checkTypeCompatibility(
                col, new ColumnMetadata("status", "USER-DEFINED", "emp_status")))
        .isNull();

    Probe probe =
        rg001.buildProbe(sampleEntity, col, "public", "samples", "status", RuleContext.defaults());
    assertThat(probe.countSql())
        .isEqualTo(
            "SELECT COUNT(*) FROM \"public\".\"samples\" "
                + "WHERE \"status\" IS NOT NULL AND \"status\"::text <> ALL (?)");
    assertThat(probe.sampleSql())
        .isEqualTo(
            "SELECT \"tenant_id\", \"id\", \"status\"::text AS observed_value "
                + "FROM \"public\".\"samples\" "
                + "WHERE \"status\" IS NOT NULL AND \"status\"::text <> ALL (?) "
                + "ORDER BY \"tenant_id\", \"id\" LIMIT ?");
    assertThat(probe.predicateParams())
        .containsExactly(SqlParam.textArray(List.of("ACTIVE", "TERMINATED")));
  }

  @Test
  void rg002BuildsOrdinalRangeProbeAndChecksNumericType() {
    Rule rg002 = new EnumOrdinalOutOfRangeRule();
    assertThat(rg002.id()).isEqualTo("RG002");
    assertThat(rg002.severity()).isEqualTo(Severity.ERROR);

    ColumnMapping col =
        new ColumnMapping(
            "type",
            "type",
            JavaKind.ENUM,
            "demo.hr.LeaveType",
            false,
            true,
            null,
            false,
            new EnumMapping(EnumStyle.ORDINAL, List.of("ANNUAL", "SICK", "UNPAID"), false),
            false,
            false);

    assertThat(rg002.appliesTo(col, RuleContext.defaults())).isTrue();
    assertThat(
            rg002.checkTypeCompatibility(
                col, new ColumnMetadata("type", "character varying", "varchar")))
        .contains("non-numeric");
    assertThat(rg002.checkTypeCompatibility(col, new ColumnMetadata("type", "smallint", "int2")))
        .isNull();

    Probe probe =
        rg002.buildProbe(sampleEntity, col, "public", "samples", "type", RuleContext.defaults());
    assertThat(probe.countSql())
        .isEqualTo(
            "SELECT COUNT(*) FROM \"public\".\"samples\" "
                + "WHERE \"type\" IS NOT NULL AND (\"type\" < 0 OR \"type\" >= ?)");
    assertThat(probe.predicateParams()).containsExactly(SqlParam.ofInt(3));
  }

  @Test
  void rg003AndRg004DeduplicatePrimitivesAndSkipSingleTableSubclasses() {
    Rule rg003 = new NullInPrimitiveRule();
    Rule rg004 = new NullInNonNullableRule();
    assertThat(rg003.id()).isEqualTo("RG003");
    assertThat(rg003.severity()).isEqualTo(Severity.ERROR);
    assertThat(rg004.id()).isEqualTo("RG004");
    assertThat(rg004.severity()).isEqualTo(Severity.WARNING);

    ColumnMapping primitiveNonNull =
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
    ColumnMapping nonNullString =
        new ColumnMapping(
            "reason",
            "reason",
            JavaKind.STRING,
            "java.lang.String",
            false,
            false,
            null,
            false,
            null,
            false,
            false);
    ColumnMapping nonNullManyToOne =
        new ColumnMapping(
            "department",
            "department_id",
            JavaKind.OTHER,
            "demo.hr.Department",
            false,
            false,
            null,
            false,
            null,
            false,
            false);
    ColumnMapping subclassNonNull =
        new ColumnMapping(
            "payloadTons",
            "payload_tons",
            JavaKind.WRAPPER,
            "java.lang.Double",
            false,
            false,
            null,
            false,
            null,
            false,
            true);
    ColumnMapping convertedNonNull =
        new ColumnMapping(
            "flag",
            "flag",
            JavaKind.WRAPPER,
            "java.lang.Boolean",
            false,
            false,
            null,
            false,
            null,
            true,
            false);
    ColumnMapping nullableWrapper =
        new ColumnMapping(
            "count",
            "count",
            JavaKind.WRAPPER,
            "java.lang.Integer",
            false,
            true,
            null,
            false,
            null,
            false,
            false);

    RuleContext ctx = RuleContext.defaults();

    // Primitive triggers RG003 ONLY (de-duplicated from RG004)
    assertThat(rg003.appliesTo(primitiveNonNull, ctx)).isTrue();
    assertThat(rg004.appliesTo(primitiveNonNull, ctx)).isFalse();

    // Non-primitive non-nullable triggers RG004 ONLY
    assertThat(rg003.appliesTo(nonNullString, ctx)).isFalse();
    assertThat(rg004.appliesTo(nonNullString, ctx)).isTrue();
    assertThat(rg004.appliesTo(nonNullManyToOne, ctx)).isTrue();

    // Subclass in SINGLE_TABLE, converter, and nullable columns are skipped by RG004
    assertThat(rg004.appliesTo(subclassNonNull, ctx)).isFalse();
    assertThat(rg004.appliesTo(convertedNonNull, ctx)).isFalse();
    assertThat(rg004.appliesTo(nullableWrapper, ctx)).isFalse();

    Probe rg004Probe =
        rg004.buildProbe(sampleEntity, nonNullString, "public", "samples", "reason", ctx);
    assertThat(rg004Probe.observeColumnValue()).isFalse();
    assertThat(rg004Probe.countSql())
        .isEqualTo("SELECT COUNT(*) FROM \"public\".\"samples\" WHERE \"reason\" IS NULL");
  }

  @Test
  void rg005ChecksExplicitLengthOnlyUnlessAssumeDefaultLengthIsEnabled() {
    Rule rg005 = new StringExceedsLengthRule();
    assertThat(rg005.id()).isEqualTo("RG005");
    assertThat(rg005.severity()).isEqualTo(Severity.WARNING);

    ColumnMapping explicitBio =
        new ColumnMapping(
            "bio",
            "bio",
            JavaKind.STRING,
            "java.lang.String",
            false,
            true,
            200,
            true,
            null,
            false,
            false);

    ColumnMapping noLengthNotes =
        new ColumnMapping(
            "notes",
            "notes",
            JavaKind.STRING,
            "java.lang.String",
            false,
            true,
            null,
            false,
            null,
            false,
            false);

    ColumnMapping convertedString =
        new ColumnMapping(
            "tag",
            "tag",
            JavaKind.STRING,
            "java.lang.String",
            false,
            true,
            20,
            true,
            null,
            true,
            false);

    RuleContext defaultCtx = RuleContext.defaults();
    assertThat(rg005.appliesTo(explicitBio, defaultCtx)).isTrue();
    assertThat(rg005.appliesTo(noLengthNotes, defaultCtx)).isFalse();
    assertThat(rg005.appliesTo(convertedString, defaultCtx)).isFalse();

    Probe explicitProbe =
        rg005.buildProbe(sampleEntity, explicitBio, "public", "samples", "bio", defaultCtx);
    assertThat(explicitProbe.countSql())
        .isEqualTo("SELECT COUNT(*) FROM \"public\".\"samples\" WHERE char_length(\"bio\") > ?");
    assertThat(explicitProbe.sampleSql())
        .isEqualTo(
            "SELECT \"tenant_id\", \"id\", left(\"bio\", 80) AS observed_value "
                + "FROM \"public\".\"samples\" WHERE char_length(\"bio\") > ? "
                + "ORDER BY \"tenant_id\", \"id\" LIMIT ?");
    assertThat(explicitProbe.predicateParams()).containsExactly(SqlParam.ofInt(200));

    RuleContext assumeDefaultCtx = new RuleContext(true, 100, false);
    assertThat(rg005.appliesTo(noLengthNotes, assumeDefaultCtx)).isTrue();
    Probe defaultLengthProbe =
        rg005.buildProbe(
            sampleEntity, noLengthNotes, "public", "samples", "notes", assumeDefaultCtx);
    assertThat(defaultLengthProbe.predicateParams()).containsExactly(SqlParam.ofInt(255));
  }

  @Test
  void rg006BuildsBigDecimalBoundProbeAndRejectsNonNumericOrConvertedColumns() {
    Rule rg006 = new NumericOverflowRule();
    assertThat(rg006.id()).isEqualTo("RG006");
    assertThat(rg006.severity()).isEqualTo(Severity.ERROR);

    ColumnMapping shortCol =
        new ColumnMapping(
            "retries",
            "retries",
            JavaKind.PRIMITIVE,
            "short",
            true,
            false,
            null,
            false,
            null,
            false,
            false);
    ColumnMapping stringCol =
        new ColumnMapping(
            "label",
            "label",
            JavaKind.STRING,
            String.class.getName(),
            false,
            true,
            null,
            false,
            null,
            false,
            false);
    ColumnMapping convertedInt =
        new ColumnMapping(
            "code",
            "code",
            JavaKind.WRAPPER,
            Integer.class.getName(),
            false,
            true,
            null,
            false,
            null,
            true,
            false);

    assertThat(rg006.appliesTo(shortCol, RuleContext.defaults())).isTrue();
    assertThat(rg006.appliesTo(stringCol, RuleContext.defaults())).isFalse();
    assertThat(rg006.appliesTo(convertedInt, RuleContext.defaults())).isFalse();
    assertThat(
            rg006.checkTypeCompatibility(
                shortCol, new ColumnMetadata("retries", "character varying", "varchar")))
        .contains("non-numeric");
    assertThat(
            rg006.checkTypeCompatibility(shortCol, new ColumnMetadata("retries", "bigint", "int8")))
        .isNull();

    Probe probe =
        rg006.buildProbe(
            sampleEntity, shortCol, "public", "samples", "retries", RuleContext.defaults());
    assertThat(probe.countSql())
        .isEqualTo(
            "SELECT COUNT(*) FROM \"public\".\"samples\" "
                + "WHERE \"retries\" IS NOT NULL AND (\"retries\" < ? OR \"retries\" > ?)");
    assertThat(probe.predicateParams())
        .containsExactly(
            SqlParam.ofBigDecimal(java.math.BigDecimal.valueOf(Short.MIN_VALUE)),
            SqlParam.ofBigDecimal(java.math.BigDecimal.valueOf(Short.MAX_VALUE)));
  }

  @Test
  void rg007BuildsUuidRegexProbeAndChecksNumericMismatch() {
    Rule rg007 = new InvalidUuidRule();
    assertThat(rg007.id()).isEqualTo("RG007");
    assertThat(rg007.severity()).isEqualTo(Severity.ERROR);

    ColumnMapping uuidCol =
        new ColumnMapping(
            "externalId",
            "external_id",
            JavaKind.OTHER,
            java.util.UUID.class.getName(),
            false,
            true,
            null,
            false,
            null,
            false,
            false);

    assertThat(rg007.appliesTo(uuidCol, RuleContext.defaults())).isTrue();
    assertThat(
            rg007.checkTypeCompatibility(
                uuidCol, new ColumnMetadata("external_id", "integer", "int4")))
        .contains("numeric");
    assertThat(
            rg007.checkTypeCompatibility(
                uuidCol, new ColumnMetadata("external_id", "character varying", "varchar")))
        .isNull();

    Probe probe =
        rg007.buildProbe(
            sampleEntity, uuidCol, "public", "samples", "external_id", RuleContext.defaults());
    assertThat(probe.countSql())
        .isEqualTo(
            "SELECT COUNT(*) FROM \"public\".\"samples\" "
                + "WHERE \"external_id\" IS NOT NULL AND \"external_id\"::text !~* ?");
    assertThat(probe.predicateParams())
        .containsExactly(SqlParam.ofString(InvalidUuidRule.CANONICAL_UUID_REGEX));
  }

  @Test
  void rg008BuildsTemporalValidityProbeAndRejectsNumericColumns() {
    Rule rg008 = new InvalidTemporalFormatRule();
    assertThat(rg008.id()).isEqualTo("RG008");
    assertThat(rg008.severity()).isEqualTo(Severity.ERROR);

    ColumnMapping localDateCol =
        new ColumnMapping(
            "scheduledOn",
            "scheduled_on",
            JavaKind.OTHER,
            java.time.LocalDate.class.getName(),
            false,
            true,
            null,
            false,
            null,
            false,
            false);

    assertThat(rg008.appliesTo(localDateCol, RuleContext.defaults())).isTrue();
    assertThat(
            rg008.checkTypeCompatibility(
                localDateCol, new ColumnMetadata("scheduled_on", "bigint", "int8")))
        .contains("numeric");
    assertThat(
            rg008.checkTypeCompatibility(
                localDateCol, new ColumnMetadata("scheduled_on", "character varying", "varchar")))
        .isNull();

    Probe probe =
        rg008.buildProbe(
            sampleEntity,
            localDateCol,
            "public",
            "samples",
            "scheduled_on",
            RuleContext.defaults());
    assertThat(probe.countSql())
        .isEqualTo(
            "SELECT COUNT(*) FROM \"public\".\"samples\" "
                + "WHERE \"scheduled_on\" IS NOT NULL AND NOT pg_input_is_valid(\"scheduled_on\"::text, ?)");
    assertThat(probe.predicateParams()).containsExactly(SqlParam.ofString("date"));
  }

  @Test
  void rg009BuildsSafeJsonSyntaxAndShapeProbes() {
    Rule rg009 = new InvalidJsonShapeRule();
    assertThat(rg009.id()).isEqualTo("RG009");
    assertThat(rg009.severity()).isEqualTo(Severity.ERROR);

    ColumnMapping anyJsonCol =
        new ColumnMapping(
            "rawJson",
            "raw_json",
            JavaKind.STRING,
            String.class.getName(),
            false,
            true,
            null,
            false,
            null,
            false,
            false,
            JsonShape.ANY);
    ColumnMapping objectJsonCol =
        new ColumnMapping(
            "payload",
            "payload",
            JavaKind.OTHER,
            java.util.Map.class.getName(),
            false,
            true,
            null,
            false,
            null,
            false,
            false,
            JsonShape.OBJECT);
    ColumnMapping arrayJsonCol =
        new ColumnMapping(
            "tags",
            "tags",
            JavaKind.OTHER,
            List.class.getName(),
            false,
            true,
            null,
            false,
            null,
            false,
            false,
            JsonShape.ARRAY);

    assertThat(rg009.appliesTo(anyJsonCol, RuleContext.defaults())).isTrue();
    assertThat(rg009.appliesTo(objectJsonCol, RuleContext.defaults())).isTrue();
    assertThat(rg009.appliesTo(arrayJsonCol, RuleContext.defaults())).isTrue();
    assertThat(
            rg009.checkTypeCompatibility(
                objectJsonCol, new ColumnMetadata("payload", "integer", "int4")))
        .contains("numeric");

    Probe anyProbe =
        rg009.buildProbe(
            sampleEntity, anyJsonCol, "public", "samples", "raw_json", RuleContext.defaults());
    assertThat(anyProbe.countSql())
        .isEqualTo(
            "SELECT COUNT(*) FROM \"public\".\"samples\" "
                + "WHERE \"raw_json\" IS NOT NULL AND NOT pg_input_is_valid(\"raw_json\"::text, ?)");
    assertThat(anyProbe.predicateParams()).containsExactly(SqlParam.ofString("jsonb"));

    Probe objProbe =
        rg009.buildProbe(
            sampleEntity, objectJsonCol, "public", "samples", "payload", RuleContext.defaults());
    assertThat(objProbe.countSql())
        .isEqualTo(
            "SELECT COUNT(*) FROM \"public\".\"samples\" "
                + "WHERE \"payload\" IS NOT NULL AND CASE WHEN pg_input_is_valid(\"payload\"::text, ?) "
                + "THEN jsonb_typeof(\"payload\"::jsonb) <> ? ELSE true END");
    assertThat(objProbe.predicateParams())
        .containsExactly(SqlParam.ofString("jsonb"), SqlParam.ofString("object"));

    Probe arrProbe =
        rg009.buildProbe(
            sampleEntity, arrayJsonCol, "public", "samples", "tags", RuleContext.defaults());
    assertThat(arrProbe.predicateParams())
        .containsExactly(SqlParam.ofString("jsonb"), SqlParam.ofString("array"));
  }

  @Test
  void rg010GeneratesVerifiedNotExistsProbeAndChecksCompatibility() {
    OrphanForeignKeyRule rg010 = new OrphanForeignKeyRule();
    assertThat(rg010.id()).isEqualTo("RG010");
    assertThat(rg010.severity()).isEqualTo(Severity.ERROR);
    assertThat(rg010.optIn()).isTrue();

    ColumnMapping plainCol =
        new ColumnMapping(
            "name",
            "name",
            JavaKind.STRING,
            String.class.getName(),
            false,
            true,
            null,
            false,
            null,
            false,
            false);
    assertThat(rg010.appliesTo(plainCol, RuleContext.defaults())).isFalse();

    ColumnMapping fkCol =
        new ColumnMapping(
            "manager",
            "manager_id",
            JavaKind.OTHER,
            "example.Sample",
            false,
            true,
            null,
            false,
            null,
            false,
            false,
            JsonShape.NONE,
            new ForeignKeyTarget("example.Sample", "public", "samples", "id"));
    assertThat(rg010.appliesTo(fkCol, RuleContext.defaults())).isTrue();

    assertThat(
            rg010.checkTargetCompatibility(
                fkCol,
                new ColumnMetadata("manager_id", "bigint", "int8"),
                new ColumnMetadata("id", "integer", "int4")))
        .isNull();
    assertThat(
            rg010.checkTargetCompatibility(
                fkCol,
                new ColumnMetadata("manager_id", "uuid", "uuid"),
                new ColumnMetadata("id", "character varying", "varchar")))
        .contains("not type-compatible");

    Probe probe =
        rg010.buildProbe(
            sampleEntity, fkCol, "public", "samples", "manager_id", RuleContext.defaults());
    assertThat(probe.countSql())
        .isEqualTo(
            "SELECT COUNT(*) FROM \"public\".\"samples\" "
                + "WHERE \"public\".\"samples\".\"manager_id\" IS NOT NULL "
                + "AND NOT EXISTS (SELECT 1 FROM \"public\".\"samples\" AS rg_ref "
                + "WHERE rg_ref.\"id\" = \"public\".\"samples\".\"manager_id\")");
    assertThat(probe.sampleSql())
        .contains("\"public\".\"samples\".\"manager_id\"::text AS observed_value")
        .contains("ORDER BY \"tenant_id\", \"id\" LIMIT ?");
    assertThat(probe.predicateParams()).isEmpty();
    assertThat(rg010.formatMessage(sampleEntity, fkCol, "99"))
        .contains("99")
        .contains("samples.id");
    assertThat(rg010.suggestedSql("public", "samples", "manager_id", fkCol, "99"))
        .contains("NOT EXISTS");
    assertThat(rg010.hint(sampleEntity, fkCol)).contains("FOREIGN KEY");
  }

  @Test
  void rulesRegistryContainsAllTenRulesDefaultsAndResolvesIds() {
    assertThat(Rules.all())
        .extracting(Rule::id)
        .containsExactly(
            "RG001", "RG002", "RG003", "RG004", "RG005", "RG006", "RG007", "RG008", "RG009",
            "RG010");
    assertThat(Rules.defaults())
        .extracting(Rule::id)
        .containsExactly(
            "RG001", "RG002", "RG003", "RG004", "RG005", "RG006", "RG007", "RG008", "RG009");
    assertThat(Rules.byIds(List.of("rg001", "RG008", "RG010")))
        .extracting(Rule::id)
        .containsExactly("RG001", "RG008", "RG010");
    assertThatThrownBy(() -> Rules.byIds(List.of("RG999")))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void probeWithWatermarkWrapsPredicateSafelyAndIncrementalConfigResolvesOverrides() {
    NullInPrimitiveRule rg003 = new NullInPrimitiveRule();
    ColumnMapping col =
        new ColumnMapping(
            "active",
            "active",
            JavaKind.PRIMITIVE,
            "boolean",
            true,
            false,
            null,
            false,
            null,
            false,
            false);
    Probe base =
        rg003.buildProbe(sampleEntity, col, "public", "samples", "active", RuleContext.defaults());
    Instant cutoff = Instant.parse("2026-12-15T10:30:00Z");
    Probe filtered = base.withWatermark("public", "samples", "updated_at", cutoff);

    assertThat(filtered.countSql())
        .isEqualTo(
            "SELECT COUNT(*) FROM \"public\".\"samples\" "
                + "WHERE (\"active\" IS NULL) AND \"public\".\"samples\".\"updated_at\" >= ?");
    assertThat(filtered.sampleSql())
        .contains(
            "WHERE (\"active\" IS NULL) AND \"public\".\"samples\".\"updated_at\" >= ? ORDER BY \"tenant_id\", \"id\" LIMIT ?");
    assertThat(filtered.predicateParams()).containsExactly(SqlParam.ofTimestamp(cutoff));

    assertThat(
            new ColumnMetadata("updated_at", "timestamp with time zone", "timestamptz")
                .isTemporalWatermark())
        .isTrue();
    assertThat(new ColumnMetadata("name", "character varying", "varchar").isTemporalWatermark())
        .isFalse();

    IncrementalConfig cfg =
        new IncrementalConfig(
            cutoff, "updated_at", Map.of("samples", "modified_at", "example.Sample", "ts"));
    assertThat(cfg.enabled()).isTrue();
    assertThat(cfg.resolveWatermarkColumn(sampleEntity, "public")).isEqualTo("ts");
  }
}
