package io.github.xi11a.rowguard.mapping;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.xi11a.rowguard.mapping.fixtures.MappingFixtures;
import io.github.xi11a.rowguard.mapping.fixtures.MappingFixtures.Account;
import io.github.xi11a.rowguard.mapping.fixtures.MappingFixtures.AuditRecord;
import io.github.xi11a.rowguard.mapping.fixtures.MappingFixtures.AutoTagConverter;
import io.github.xi11a.rowguard.mapping.fixtures.MappingFixtures.Car;
import io.github.xi11a.rowguard.mapping.fixtures.MappingFixtures.ChildEntity;
import io.github.xi11a.rowguard.mapping.fixtures.MappingFixtures.Color;
import io.github.xi11a.rowguard.mapping.fixtures.MappingFixtures.CompositeFkChild;
import io.github.xi11a.rowguard.mapping.fixtures.MappingFixtures.ConverterEntity;
import io.github.xi11a.rowguard.mapping.fixtures.MappingFixtures.CustomerWithEmbeddables;
import io.github.xi11a.rowguard.mapping.fixtures.MappingFixtures.EmbeddedIdEntity;
import io.github.xi11a.rowguard.mapping.fixtures.MappingFixtures.EnumAndPrimitiveEntity;
import io.github.xi11a.rowguard.mapping.fixtures.MappingFixtures.IdClassEntity;
import io.github.xi11a.rowguard.mapping.fixtures.MappingFixtures.JsonEntity;
import io.github.xi11a.rowguard.mapping.fixtures.MappingFixtures.ParentEntity;
import io.github.xi11a.rowguard.mapping.fixtures.MappingFixtures.ParentProfile;
import io.github.xi11a.rowguard.mapping.fixtures.MappingFixtures.ReferencedTargetEntity;
import io.github.xi11a.rowguard.mapping.fixtures.MappingFixtures.SavingsAccount;
import io.github.xi11a.rowguard.mapping.fixtures.MappingFixtures.SelfRefAndNonPkChild;
import io.github.xi11a.rowguard.mapping.fixtures.MappingFixtures.TablePerClassBase;
import io.github.xi11a.rowguard.mapping.fixtures.MappingFixtures.TablePerClassChild;
import io.github.xi11a.rowguard.mapping.fixtures.MappingFixtures.Truck;
import io.github.xi11a.rowguard.mapping.fixtures.MappingFixtures.Vehicle;
import io.github.xi11a.rowguard.model.ColumnMapping;
import io.github.xi11a.rowguard.model.EntityMapping;
import io.github.xi11a.rowguard.model.EnumStyle;
import io.github.xi11a.rowguard.model.ForeignKeyTarget;
import io.github.xi11a.rowguard.model.InheritanceKind;
import io.github.xi11a.rowguard.model.JavaKind;
import io.github.xi11a.rowguard.model.JsonShape;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class HibernateMappingExtractorTest {

  private final MappingExtractor extractor = new HibernateMappingExtractor();

  @Test
  void extractsEnumsPrimitivesNullabilityAndLengthsOffline() {
    ExtractionResult result = extractor.extract(List.of(EnumAndPrimitiveEntity.class));

    assertThat(result.notices()).isEmpty();
    assertThat(result.entities()).hasSize(1);
    EntityMapping entity = result.entities().get(0);
    assertThat(entity.table()).isEqualTo("enum_and_primitive_samples");
    assertThat(entity.schema()).isEqualTo("public");
    assertThat(entity.idColumns()).containsExactly("id");
    assertThat(entity.inheritance()).isEqualTo(InheritanceKind.NONE);

    Map<String, ColumnMapping> cols = byPath(entity);

    ColumnMapping stringColor = cols.get("stringColor");
    assertThat(stringColor.column()).isEqualTo("string_color");
    assertThat(stringColor.javaKind()).isEqualTo(JavaKind.ENUM);
    assertThat(stringColor.javaType()).isEqualTo(Color.class.getName());
    assertThat(stringColor.javaPrimitive()).isFalse();
    assertThat(stringColor.declaredNullable()).isFalse();
    assertThat(stringColor.enumMapping()).isNotNull();
    assertThat(stringColor.enumMapping().style()).isEqualTo(EnumStyle.STRING);
    assertThat(stringColor.enumMapping().constants()).containsExactly("RED", "GREEN", "BLUE");
    assertThat(stringColor.enumMapping().nativeDbEnum()).isFalse();

    ColumnMapping ordinalPriority = cols.get("ordinalPriority");
    assertThat(ordinalPriority.column()).isEqualTo("ordinal_priority");
    assertThat(ordinalPriority.javaKind()).isEqualTo(JavaKind.ENUM);
    assertThat(ordinalPriority.enumMapping().style()).isEqualTo(EnumStyle.ORDINAL);
    assertThat(ordinalPriority.enumMapping().constants()).containsExactly("LOW", "MEDIUM", "HIGH");
    assertThat(ordinalPriority.enumMapping().nativeDbEnum()).isFalse();

    ColumnMapping defaultOrdinal = cols.get("defaultOrdinalColor");
    assertThat(defaultOrdinal.enumMapping().style()).isEqualTo(EnumStyle.ORDINAL);

    ColumnMapping nativeEnum = cols.get("nativePgEnumColor");
    assertThat(nativeEnum.enumMapping().style()).isEqualTo(EnumStyle.STRING);
    assertThat(nativeEnum.enumMapping().nativeDbEnum()).isTrue();

    ColumnMapping primitiveCount = cols.get("primitiveCount");
    assertThat(primitiveCount.javaKind()).isEqualTo(JavaKind.PRIMITIVE);
    assertThat(primitiveCount.javaPrimitive()).isTrue();
    assertThat(primitiveCount.declaredNullable()).isFalse();

    ColumnMapping primitiveFlag = cols.get("primitiveFlag");
    assertThat(primitiveFlag.javaKind()).isEqualTo(JavaKind.PRIMITIVE);
    assertThat(primitiveFlag.javaPrimitive()).isTrue();

    ColumnMapping wrapperCount = cols.get("wrapperCount");
    assertThat(wrapperCount.javaKind()).isEqualTo(JavaKind.WRAPPER);
    assertThat(wrapperCount.javaPrimitive()).isFalse();
    assertThat(wrapperCount.declaredNullable()).isTrue();

    ColumnMapping wrapperFlag = cols.get("wrapperFlag");
    assertThat(wrapperFlag.javaKind()).isEqualTo(JavaKind.WRAPPER);
    assertThat(wrapperFlag.javaPrimitive()).isFalse();
    assertThat(wrapperFlag.declaredNullable()).isTrue();

    ColumnMapping basicNonNull = cols.get("basicNonNull");
    assertThat(basicNonNull.javaKind()).isEqualTo(JavaKind.STRING);
    assertThat(basicNonNull.declaredNullable()).isFalse();

    ColumnMapping boundedText = cols.get("boundedText");
    assertThat(boundedText.javaKind()).isEqualTo(JavaKind.STRING);
    assertThat(boundedText.lengthExplicit()).isTrue();
    assertThat(boundedText.declaredLength()).isEqualTo(42);
    assertThat(boundedText.declaredNullable()).isTrue();

    ColumnMapping explicit255Text = cols.get("explicit255Text");
    assertThat(explicit255Text.lengthExplicit()).isTrue();
    assertThat(explicit255Text.declaredLength()).isEqualTo(255);

    for (String nonExplicit :
        List.of("basicNonNull", "lobText", "longJdbcText", "textDefColumn", "unboundedText")) {
      ColumnMapping cm = cols.get(nonExplicit);
      assertThat(cm.javaKind()).isEqualTo(JavaKind.STRING);
      assertThat(cm.lengthExplicit())
          .as(nonExplicit + " should not have explicit length")
          .isFalse();
      assertThat(cm.declaredLength()).as(nonExplicit + " declaredLength should be null").isNull();
    }
  }

  @Test
  void flattensEmbeddablesAndAttributeOverrides() {
    ExtractionResult result =
        extractor.extract(
            List.of(CustomerWithEmbeddables.class, MappingFixtures.PostalAddress.class));

    EntityMapping entity = result.entities().get(0);
    Map<String, ColumnMapping> cols = byPath(entity);

    assertThat(cols)
        .containsKeys(
            "address.street", "address.zip", "billingAddress.street", "billingAddress.zip");

    assertThat(cols.get("address.street").column()).isEqualTo("street");
    assertThat(cols.get("address.street").lengthExplicit()).isTrue();
    assertThat(cols.get("address.street").declaredLength()).isEqualTo(120);
    assertThat(cols.get("address.street").declaredNullable()).isFalse();

    assertThat(cols.get("address.zip").column()).isEqualTo("postal_code");
    assertThat(cols.get("address.zip").lengthExplicit()).isTrue();
    assertThat(cols.get("address.zip").declaredLength()).isEqualTo(10);

    assertThat(cols.get("billingAddress.street").column()).isEqualTo("billing_street");
    assertThat(cols.get("billingAddress.street").lengthExplicit()).isTrue();
    assertThat(cols.get("billingAddress.street").declaredLength()).isEqualTo(80);
    assertThat(cols.get("billingAddress.zip").column()).isEqualTo("billing_zip");
    assertThat(cols.get("billingAddress.zip").lengthExplicit()).isFalse();
    assertThat(cols.get("billingAddress.zip").declaredLength()).isNull();
  }

  @Test
  void includesMappedSuperclassAttributesOnConcreteEntity() {
    ExtractionResult result =
        extractor.extract(List.of(AuditRecord.class, MappingFixtures.AuditableBase.class));

    EntityMapping entity = result.entities().get(0);
    Map<String, ColumnMapping> cols = byPath(entity);

    assertThat(cols).containsKeys("createdAt", "createdBy", "payload");
    assertThat(cols.get("createdAt").column()).isEqualTo("created_at");
    assertThat(cols.get("createdAt").declaredNullable()).isFalse();
    assertThat(cols.get("createdBy").column()).isEqualTo("created_by");
    assertThat(cols.get("createdBy").declaredLength()).isEqualTo(64);
  }

  @Test
  void flagsSingleTableSubclassColumnsOnly() {
    ExtractionResult result = extractor.extract(List.of(Vehicle.class, Car.class, Truck.class));

    assertThat(result.entities()).hasSize(1);
    EntityMapping entity = result.entities().get(0);
    assertThat(entity.table()).isEqualTo("vehicles");
    assertThat(entity.inheritance()).isEqualTo(InheritanceKind.SINGLE_TABLE);

    Map<String, ColumnMapping> cols = byPath(entity);
    assertThat(cols.get("vin").partOfSubclassInSingleTable()).isFalse();
    assertThat(cols.get("vin").declaredNullable()).isFalse();

    assertThat(cols.get("seats").partOfSubclassInSingleTable()).isTrue();
    assertThat(cols.get("paintColor").partOfSubclassInSingleTable()).isTrue();
    assertThat(cols.get("paintColor").enumMapping().style()).isEqualTo(EnumStyle.STRING);
    assertThat(cols.get("payloadTons").partOfSubclassInSingleTable()).isTrue();
  }

  @Test
  void extractsJoinedInheritancePerTable() {
    ExtractionResult result = extractor.extract(List.of(Account.class, SavingsAccount.class));

    assertThat(result.entities()).hasSize(2);
    Map<String, EntityMapping> byTable =
        result.entities().stream()
            .collect(Collectors.toMap(EntityMapping::table, Function.identity()));

    EntityMapping root = byTable.get("accounts");
    assertThat(root.inheritance()).isEqualTo(InheritanceKind.JOINED);
    assertThat(root.idColumns()).containsExactly("id");
    assertThat(byPath(root)).containsOnlyKeys("ownerName");

    EntityMapping sub = byTable.get("savings_accounts");
    assertThat(sub.inheritance()).isEqualTo(InheritanceKind.JOINED);
    assertThat(sub.idColumns()).containsExactly("id");
    assertThat(byPath(sub)).containsOnlyKeys("interestRate");
    assertThat(byPath(sub).get("interestRate").partOfSubclassInSingleTable()).isFalse();
  }

  @Test
  void emitsSkippedNoticeForTablePerClassInheritance() {
    ExtractionResult result =
        extractor.extract(List.of(TablePerClassBase.class, TablePerClassChild.class));

    assertThat(result.entities()).isEmpty();
    assertThat(result.notices())
        .isNotEmpty()
        .allSatisfy(n -> {
          assertThat(n.level()).isEqualTo("SKIPPED");
          assertThat(n.code()).isEqualTo("UNSUPPORTED_INHERITANCE");
        });
  }

  @Test
  void extractsCompositeIdsForEmbeddedIdAndIdClass() {
    ExtractionResult embeddedResult =
        extractor.extract(List.of(EmbeddedIdEntity.class, MappingFixtures.TenantKey.class));
    EntityMapping embedded = embeddedResult.entities().get(0);
    assertThat(embedded.idColumns()).containsExactlyInAnyOrder("tenant_id", "item_code");
    assertThat(byPath(embedded)).containsOnlyKeys("title");

    ExtractionResult idClassResult = extractor.extract(List.of(IdClassEntity.class));
    EntityMapping idClass = idClassResult.entities().get(0);
    assertThat(idClass.idColumns()).containsExactlyInAnyOrder("order_id", "line_no");
    assertThat(byPath(idClass)).containsOnlyKeys("quantity");
  }

  @Test
  void ignoresTransientFormulaAndCollectionsWhileKeepingOwningToOneNullability() {
    ExtractionResult result =
        extractor.extract(List.of(ParentEntity.class, ChildEntity.class, ParentProfile.class));

    Map<String, EntityMapping> byTable =
        result.entities().stream()
            .collect(Collectors.toMap(EntityMapping::table, Function.identity()));

    EntityMapping parent = byTable.get("parents");
    assertThat(byPath(parent)).containsOnlyKeys("name");

    EntityMapping child = byTable.get("children");
    Map<String, ColumnMapping> childCols = byPath(child);
    assertThat(childCols).containsOnlyKeys("parent", "optionalParent");
    assertThat(childCols.get("parent").column()).isEqualTo("parent_id");
    assertThat(childCols.get("parent").javaKind()).isEqualTo(JavaKind.OTHER);
    assertThat(childCols.get("parent").declaredNullable()).isFalse();
    assertThat(childCols.get("optionalParent").column()).isEqualTo("optional_parent_id");
    assertThat(childCols.get("optionalParent").declaredNullable()).isTrue();

    EntityMapping profile = byTable.get("parent_profiles");
    assertThat(byPath(profile).get("parent").declaredNullable()).isFalse();
  }

  @Test
  void detectsExplicitAndAutoAppliedConverters() {
    ExtractionResult result =
        extractor.extract(List.of(ConverterEntity.class, AutoTagConverter.class));

    EntityMapping entity = result.entities().get(0);
    Map<String, ColumnMapping> cols = byPath(entity);

    assertThat(cols.get("activeFlag").hasConverter()).isTrue();
    assertThat(cols.get("autoConvertedTag").hasConverter()).isTrue();
    assertThat(cols.get("plainField").hasConverter()).isFalse();
  }

  @Test
  void supportsSpringAndJpaNamingStrategies() {
    ExtractionResult spring =
        extractor.extract(
            List.of(EnumAndPrimitiveEntity.class),
            new MappingExtractionOptions(NamingStrategyOption.spring(), "custom_schema", Map.of()));
    EntityMapping springEntity = spring.entities().get(0);
    assertThat(springEntity.schema()).isEqualTo("custom_schema");
    assertThat(byPath(springEntity).get("primitiveCount").column()).isEqualTo("primitive_count");

    ExtractionResult jpa =
        extractor.extract(
            List.of(EnumAndPrimitiveEntity.class),
            new MappingExtractionOptions(NamingStrategyOption.jpa(), "public", Map.of()));
    EntityMapping jpaEntity = jpa.entities().get(0);
    assertThat(byPath(jpaEntity).get("primitiveCount").column()).isEqualTo("primitiveCount");
  }

  @Test
  void extractsJsonShapeFromJdbcTypeCodeJsonFields() {
    ExtractionResult result = extractor.extract(List.of(JsonEntity.class));
    assertThat(result.entities()).hasSize(1);
    Map<String, ColumnMapping> cols = byPath(result.entities().get(0));

    assertThat(cols.get("objectPayload").jsonShape()).isEqualTo(JsonShape.OBJECT);
    assertThat(cols.get("arrayTags").jsonShape()).isEqualTo(JsonShape.ARRAY);
    assertThat(cols.get("rawJson").jsonShape()).isEqualTo(JsonShape.ANY);
    assertThat(cols.get("plainText").jsonShape()).isEqualTo(JsonShape.NONE);
  }

  @Test
  void extractsAllDemoHrEntitiesAccurately() throws Exception {
    Path demoClasses = resolveDemoClassesDir();
    assertThat(Files.isDirectory(demoClasses))
        .as("rowguard-demo compiled classes directory should exist at %s", demoClasses)
        .isTrue();

    EntityScanner scanner = new EntityScanner();
    try (EntityScanner.ScannedClasses scanned =
        scanner.scanPaths(List.of(demoClasses), List.of())) {
      assertThat(scanned.classes())
          .extracting(Class::getName)
          .containsExactlyInAnyOrder(
              "demo.hr.Department", "demo.hr.Employee", "demo.hr.LeaveRequest");

      ExtractionResult result = extractor.extract(scanned.classes());
      assertThat(result.notices()).isEmpty();
      assertThat(result.entities()).hasSize(3);

      Map<String, EntityMapping> byTable =
          result.entities().stream()
              .collect(Collectors.toMap(EntityMapping::table, Function.identity()));

      EntityMapping departments = byTable.get("departments");
      assertThat(departments.idColumns()).containsExactly("id");
      assertThat(byPath(departments)).containsOnlyKeys("code", "name");
      assertThat(byPath(departments).get("code").declaredNullable()).isFalse();
      assertThat(byPath(departments).get("code").declaredLength()).isEqualTo(32);

      EntityMapping employees = byTable.get("employees");
      assertThat(employees.idColumns()).containsExactly("id");
      Map<String, ColumnMapping> empCols = byPath(employees);
      assertThat(empCols)
          .containsOnlyKeys(
              "fullName", "email", "status", "grade", "bio", "notes", "hireDate", "department");
      assertThat(empCols.get("fullName").column()).isEqualTo("full_name");
      assertThat(empCols.get("fullName").lengthExplicit()).isFalse();
      assertThat(empCols.get("fullName").declaredLength()).isNull();
      assertThat(empCols.get("status").javaKind()).isEqualTo(JavaKind.ENUM);
      assertThat(empCols.get("status").enumMapping().style()).isEqualTo(EnumStyle.STRING);
      assertThat(empCols.get("status").enumMapping().constants())
          .containsExactly("ACTIVE", "ON_LEAVE", "TERMINATED");
      assertThat(empCols.get("grade").javaKind()).isEqualTo(JavaKind.PRIMITIVE);
      assertThat(empCols.get("grade").javaPrimitive()).isTrue();
      assertThat(empCols.get("bio").javaKind()).isEqualTo(JavaKind.STRING);
      assertThat(empCols.get("bio").lengthExplicit()).isTrue();
      assertThat(empCols.get("bio").declaredLength()).isEqualTo(200);
      assertThat(empCols.get("notes").javaKind()).isEqualTo(JavaKind.STRING);
      assertThat(empCols.get("notes").lengthExplicit()).isFalse();
      assertThat(empCols.get("notes").declaredLength()).isNull();
      assertThat(empCols.get("hireDate").column()).isEqualTo("hire_date");
      assertThat(empCols.get("hireDate").javaKind()).isEqualTo(JavaKind.OTHER);
      assertThat(empCols.get("department").column()).isEqualTo("department_id");
      assertThat(empCols.get("department").javaKind()).isEqualTo(JavaKind.OTHER);

      EntityMapping leaveRequests = byTable.get("leave_requests");
      assertThat(leaveRequests.idColumns()).containsExactly("id");
      Map<String, ColumnMapping> lrCols = byPath(leaveRequests);
      assertThat(lrCols).containsOnlyKeys("employee", "type", "days", "approved", "reason");
      assertThat(lrCols.get("employee").column()).isEqualTo("employee_id");
      assertThat(lrCols.get("type").javaKind()).isEqualTo(JavaKind.ENUM);
      assertThat(lrCols.get("type").enumMapping().style()).isEqualTo(EnumStyle.ORDINAL);
      assertThat(lrCols.get("type").enumMapping().constants())
          .containsExactly("ANNUAL", "SICK", "UNPAID");
      assertThat(lrCols.get("days").javaKind()).isEqualTo(JavaKind.PRIMITIVE);
      assertThat(lrCols.get("days").javaPrimitive()).isTrue();
      assertThat(lrCols.get("approved").javaKind()).isEqualTo(JavaKind.PRIMITIVE);
      assertThat(lrCols.get("approved").javaPrimitive()).isTrue();
      assertThat(lrCols.get("reason").javaKind()).isEqualTo(JavaKind.STRING);
      assertThat(lrCols.get("reason").declaredNullable()).isFalse();
      assertThat(lrCols.get("reason").lengthExplicit()).isFalse();
      assertThat(lrCols.get("reason").declaredLength()).isNull();
    }
  }

  @Test
  void extractsForeignKeyTargetsForToOneAndSkipsCompositeFk() {
    ExtractionResult result =
        extractor.extract(
            List.of(
                ParentEntity.class,
                ChildEntity.class,
                ParentProfile.class,
                ReferencedTargetEntity.class,
                SelfRefAndNonPkChild.class,
                EmbeddedIdEntity.class,
                CompositeFkChild.class),
            MappingExtractionOptions.defaults());

    Map<String, EntityMapping> byTable =
        result.entities().stream()
            .collect(Collectors.toMap(EntityMapping::table, Function.identity()));

    Map<String, ColumnMapping> childCols = byPath(byTable.get("children"));
    assertThat(childCols.get("parent").foreignKeyTarget())
        .isEqualTo(new ForeignKeyTarget(ParentEntity.class.getName(), "public", "parents", "id"));

    Map<String, ColumnMapping> profileCols = byPath(byTable.get("parent_profiles"));
    assertThat(profileCols.get("parent").foreignKeyTarget())
        .isEqualTo(new ForeignKeyTarget(ParentEntity.class.getName(), "public", "parents", "id"));

    Map<String, ColumnMapping> selfRefCols = byPath(byTable.get("fk_children"));
    assertThat(selfRefCols.get("manager").foreignKeyTarget())
        .isEqualTo(
            new ForeignKeyTarget(
                SelfRefAndNonPkChild.class.getName(), "public", "fk_children", "id"));
    assertThat(selfRefCols.get("targetByCode").foreignKeyTarget())
        .isEqualTo(
            new ForeignKeyTarget(
                ReferencedTargetEntity.class.getName(), "public", "ref_targets", "ext_code"));

    List<ColumnMapping> compositeFkCols =
        byTable.get("composite_fk_children").columns().stream()
            .filter(c -> "tenantItem".equals(c.attributePath()))
            .toList();
    assertThat(compositeFkCols).hasSize(2).allMatch(c -> c.foreignKeyTarget() == null);
  }

  private static Map<String, ColumnMapping> byPath(EntityMapping entity) {
    return entity.columns().stream()
        .collect(Collectors.toMap(ColumnMapping::attributePath, Function.identity()));
  }

  private static Path resolveDemoClassesDir() {
    Path fromModule = Path.of("../rowguard-demo/target/classes").toAbsolutePath().normalize();
    if (Files.isDirectory(fromModule)) {
      return fromModule;
    }
    return Path.of("rowguard-demo/target/classes").toAbsolutePath().normalize();
  }
}
