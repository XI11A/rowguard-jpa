package io.github.xi11a.rowguard.mapping;

import io.github.classgraph.AnnotationInfo;
import io.github.classgraph.AnnotationParameterValue;
import io.github.classgraph.ClassGraph;
import io.github.classgraph.ClassInfo;
import io.github.classgraph.FieldInfo;
import io.github.classgraph.MethodInfo;
import io.github.classgraph.ScanResult;
import io.github.xi11a.rowguard.model.ColumnMapping;
import io.github.xi11a.rowguard.model.EntityMapping;
import io.github.xi11a.rowguard.model.EnumMapping;
import io.github.xi11a.rowguard.model.EnumStyle;
import io.github.xi11a.rowguard.model.ForeignKeyTarget;
import io.github.xi11a.rowguard.model.InheritanceKind;
import io.github.xi11a.rowguard.model.JavaKind;
import io.github.xi11a.rowguard.model.JsonShape;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Basic;
import jakarta.persistence.Convert;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Inheritance;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.hibernate.annotations.JdbcType;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.boot.Metadata;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.model.naming.PhysicalNamingStrategySnakeCaseImpl;
import org.hibernate.boot.model.naming.PhysicalNamingStrategyStandardImpl;
import org.hibernate.boot.registry.BootstrapServiceRegistry;
import org.hibernate.boot.registry.BootstrapServiceRegistryBuilder;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.cfg.MappingSettings;
import org.hibernate.cfg.SchemaToolingSettings;
import org.hibernate.dialect.PostgreSQLDialect;
import org.hibernate.mapping.BasicValue;
import org.hibernate.mapping.Column;
import org.hibernate.mapping.Component;
import org.hibernate.mapping.JoinedSubclass;
import org.hibernate.mapping.KeyValue;
import org.hibernate.mapping.PersistentClass;
import org.hibernate.mapping.PrimaryKey;
import org.hibernate.mapping.Property;
import org.hibernate.mapping.RootClass;
import org.hibernate.mapping.Selectable;
import org.hibernate.mapping.SingleTableSubclass;
import org.hibernate.mapping.Table;
import org.hibernate.mapping.ToOne;
import org.hibernate.mapping.UnionSubclass;
import org.hibernate.mapping.Value;
import org.hibernate.type.SqlTypes;
import org.hibernate.type.descriptor.jdbc.JdbcTypeIndicators;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * {@link MappingExtractor} backed by Hibernate ORM 7.4's offline boot-time metadata model.
 *
 * <p>Bootstraps Hibernate with {@code hibernate.boot.allow_jdbc_metadata_access=false} and an
 * explicit {@link PostgreSQLDialect} so no JDBC connection is ever opened. Uses ClassGraph bytecode
 * annotation parameter inspection (excluding annotation defaults) to distinguish explicit
 * {@code @Column(length = ...)} from JPA's implicit default of {@code 255}, and falls back to
 * reflection when Hibernate metadata does not expose an annotation detail directly.
 */
public final class HibernateMappingExtractor implements MappingExtractor {

  private static final Logger log = LoggerFactory.getLogger(HibernateMappingExtractor.class);

  private static final String ALLOW_JDBC_METADATA_ACCESS =
      "hibernate.boot.allow_jdbc_metadata_access";
  private static final String TEMP_USE_JDBC_METADATA_DEFAULTS =
      "hibernate.temp.use_jdbc_metadata_defaults";
  private static final String DIALECT_SETTING = "hibernate.dialect";
  private static final String DEFAULT_SCHEMA_SETTING = "hibernate.default_schema";

  private static final Set<Class<?>> WRAPPER_TYPES =
      Set.of(
          Boolean.class,
          Byte.class,
          Short.class,
          Integer.class,
          Long.class,
          Float.class,
          Double.class,
          Character.class);

  private static final Set<Integer> LONG_OR_LOB_SQL_TYPES =
      Set.of(
          SqlTypes.LONGVARCHAR,
          SqlTypes.LONGNVARCHAR,
          SqlTypes.LONG32VARCHAR,
          SqlTypes.CLOB,
          SqlTypes.NCLOB);

  @Override
  public ExtractionResult extract(
      Collection<Class<?>> managedClasses, MappingExtractionOptions options) {
    Objects.requireNonNull(managedClasses, "managedClasses must not be null");
    Objects.requireNonNull(options, "options must not be null");
    if (managedClasses.isEmpty()) {
      return new ExtractionResult(List.of(), List.of());
    }

    BootstrapServiceRegistryBuilder bootstrapBuilder = new BootstrapServiceRegistryBuilder();
    Set<ClassLoader> seenClassLoaders = new LinkedHashSet<>();
    for (Class<?> clazz : managedClasses) {
      if (clazz != null && clazz.getClassLoader() != null) {
        if (seenClassLoaders.add(clazz.getClassLoader())) {
          bootstrapBuilder.applyClassLoader(clazz.getClassLoader());
        }
      }
    }
    BootstrapServiceRegistry bootstrapRegistry = bootstrapBuilder.build();

    StandardServiceRegistryBuilder registryBuilder =
        new StandardServiceRegistryBuilder(bootstrapRegistry);
    if (options.hibernateProperties() != null) {
      options.hibernateProperties().forEach(registryBuilder::applySetting);
    }

    registryBuilder.applySetting(ALLOW_JDBC_METADATA_ACCESS, "false");
    registryBuilder.applySetting(TEMP_USE_JDBC_METADATA_DEFAULTS, "false");
    registryBuilder.applySetting(SchemaToolingSettings.HBM2DDL_AUTO, "none");
    String dialectClass =
        options.hibernateDialectClassName() != null
            ? options.hibernateDialectClassName()
            : PostgreSQLDialect.class.getName();
    registryBuilder.applySetting(DIALECT_SETTING, dialectClass);
    registryBuilder.applySetting(
        MappingSettings.PHYSICAL_NAMING_STRATEGY, resolveNamingStrategy(options.namingStrategy()));
    if (options.defaultSchema() != null && !options.defaultSchema().isBlank()) {
      registryBuilder.applySetting(DEFAULT_SCHEMA_SETTING, options.defaultSchema());
    }

    StandardServiceRegistry registry = registryBuilder.build();
    try {
      MetadataSources sources = new MetadataSources(registry);
      for (Class<?> clazz : managedClasses) {
        if (clazz != null) {
          sources.addAnnotatedClass(clazz);
        }
      }
      Metadata metadata = sources.buildMetadata();
      BytecodeAnnotationIndex annotationIndex =
          BytecodeAnnotationIndex.scan(managedClasses, metadata, seenClassLoaders);
      return extractFromMetadata(metadata, options.defaultSchema(), annotationIndex);
    } finally {
      StandardServiceRegistryBuilder.destroy(registry);
      BootstrapServiceRegistryBuilder.destroy(bootstrapRegistry);
    }
  }

  private ExtractionResult extractFromMetadata(
      Metadata metadata, String defaultSchema, BytecodeAnnotationIndex annotationIndex) {
    List<EntityMapping> entities = new ArrayList<>();
    List<ExtractionNotice> notices = new ArrayList<>();

    for (PersistentClass pc : metadata.getEntityBindings()) {
      if (pc instanceof UnionSubclass) {
        notices.add(
            new ExtractionNotice(
                "SKIPPED",
                pc.getEntityName(),
                "UNSUPPORTED_INHERITANCE",
                "InheritanceType.TABLE_PER_CLASS is unsupported in v1 for entity "
                    + pc.getEntityName()));
        continue;
      }

      if (pc instanceof SingleTableSubclass) {
        // Subclass columns in SINGLE_TABLE are included on the root table's EntityMapping
        // with partOfSubclassInSingleTable = true.
        continue;
      }

      if (pc instanceof RootClass root) {
        InheritanceKind inheritance = detectInheritanceKind(root);
        if (inheritance == InheritanceKind.TABLE_PER_CLASS) {
          notices.add(
              new ExtractionNotice(
                  "SKIPPED",
                  root.getEntityName(),
                  "UNSUPPORTED_INHERITANCE",
                  "InheritanceType.TABLE_PER_CLASS is unsupported in v1 for entity "
                      + root.getEntityName()));
          continue;
        }
        entities.add(
            extractRootOrJoinedEntity(metadata, root, inheritance, defaultSchema, annotationIndex));
      } else if (pc instanceof JoinedSubclass joined) {
        entities.add(extractJoinedSubclassEntity(metadata, joined, defaultSchema, annotationIndex));
      } else {
        log.debug("Ignoring unhandled PersistentClass type: {}", pc.getClass().getName());
      }
    }

    entities.sort(
        Comparator.comparing((EntityMapping e) -> Objects.toString(e.schema(), ""))
            .thenComparing(EntityMapping::table)
            .thenComparing(EntityMapping::entityName));
    notices.sort(
        Comparator.comparing(ExtractionNotice::entity)
            .thenComparing(ExtractionNotice::code)
            .thenComparing(ExtractionNotice::message));

    return new ExtractionResult(entities, notices);
  }

  private EntityMapping extractRootOrJoinedEntity(
      Metadata metadata,
      RootClass root,
      InheritanceKind inheritance,
      String defaultSchema,
      BytecodeAnnotationIndex annotationIndex) {
    Table table = root.getTable();
    List<String> idColumns = extractIdColumns(root, table);
    List<ColumnMapping> columns = new ArrayList<>();

    extractProperties(
        metadata,
        defaultSchema,
        root.getMappedClass(),
        root.getProperties(),
        "",
        false,
        Map.of(),
        annotationIndex,
        columns);

    if (inheritance == InheritanceKind.SINGLE_TABLE) {
      Set<String> seenKeys = new LinkedHashSet<>();
      for (ColumnMapping cm : columns) {
        seenKeys.add(cm.attributePath() + "|" + cm.column());
      }
      for (PersistentClass sub : root.getSubclassClosure()) {
        if (sub instanceof SingleTableSubclass) {
          List<ColumnMapping> subColumns = new ArrayList<>();
          extractProperties(
              metadata,
              defaultSchema,
              sub.getMappedClass(),
              sub.getProperties(),
              "",
              true,
              Map.of(),
              annotationIndex,
              subColumns);
          for (ColumnMapping cm : subColumns) {
            if (seenKeys.add(cm.attributePath() + "|" + cm.column())) {
              columns.add(cm);
            }
          }
        }
      }
    }

    columns.sort(
        Comparator.comparing(ColumnMapping::attributePath).thenComparing(ColumnMapping::column));

    return new EntityMapping(
        root.getEntityName(),
        root.getMappedClass().getName(),
        resolveSchema(table, defaultSchema),
        table.getName(),
        idColumns,
        inheritance,
        columns);
  }

  private EntityMapping extractJoinedSubclassEntity(
      Metadata metadata,
      JoinedSubclass joined,
      String defaultSchema,
      BytecodeAnnotationIndex annotationIndex) {
    Table table = joined.getTable();
    List<String> idColumns = extractIdColumns(joined, table);
    List<ColumnMapping> columns = new ArrayList<>();
    extractProperties(
        metadata,
        defaultSchema,
        joined.getMappedClass(),
        joined.getProperties(),
        "",
        false,
        Map.of(),
        annotationIndex,
        columns);

    columns.sort(
        Comparator.comparing(ColumnMapping::attributePath).thenComparing(ColumnMapping::column));

    return new EntityMapping(
        joined.getEntityName(),
        joined.getMappedClass().getName(),
        resolveSchema(table, defaultSchema),
        table.getName(),
        idColumns,
        InheritanceKind.JOINED,
        columns);
  }

  private void extractProperties(
      Metadata metadata,
      String defaultSchema,
      Class<?> ownerClass,
      List<Property> properties,
      String pathPrefix,
      boolean partOfSubclassInSingleTable,
      Map<String, ColumnOverrideSpec> activeOverrides,
      BytecodeAnnotationIndex annotationIndex,
      List<ColumnMapping> out) {
    for (Property prop : properties) {
      if (prop.isSynthetic() || "_identifierMapper".equals(prop.getName())) {
        continue;
      }
      String attrPath = pathPrefix.isEmpty() ? prop.getName() : pathPrefix + "." + prop.getName();
      Value value = prop.getValue();

      if (value instanceof org.hibernate.mapping.Collection) {
        // @OneToMany / @ManyToMany / @ElementCollection have no column on the entity table.
        continue;
      }

      if (value instanceof Component component) {
        Class<?> componentClass = safeComponentClass(component, ownerClass, prop.getName());
        Map<String, ColumnOverrideSpec> mergedOverrides =
            mergeOverrides(activeOverrides, ownerClass, prop.getName(), annotationIndex);
        extractProperties(
            metadata,
            defaultSchema,
            componentClass,
            component.getProperties(),
            attrPath,
            partOfSubclassInSingleTable,
            mergedOverrides,
            annotationIndex,
            out);
        continue;
      }

      if (value instanceof ToOne toOne) {
        extractToOne(
            metadata,
            defaultSchema,
            ownerClass,
            prop,
            toOne,
            attrPath,
            partOfSubclassInSingleTable,
            out);
        continue;
      }

      if (value instanceof BasicValue basicValue) {
        ColumnOverrideSpec overrideSpec = findOverrideForProperty(activeOverrides, prop.getName());
        ColumnMapping cm =
            extractBasicValue(
                ownerClass,
                prop,
                basicValue,
                attrPath,
                partOfSubclassInSingleTable,
                overrideSpec,
                annotationIndex);
        if (cm != null) {
          out.add(cm);
        }
      }
    }
  }

  private static Map<String, ColumnOverrideSpec> mergeOverrides(
      Map<String, ColumnOverrideSpec> parentOverrides,
      Class<?> ownerClass,
      String componentPropName,
      BytecodeAnnotationIndex annotationIndex) {
    Map<String, ColumnOverrideSpec> merged = new HashMap<>();
    String prefix = componentPropName + ".";
    for (Map.Entry<String, ColumnOverrideSpec> entry : parentOverrides.entrySet()) {
      if (entry.getKey().startsWith(prefix)) {
        merged.put(entry.getKey().substring(prefix.length()), entry.getValue());
      }
    }
    Map<String, ColumnOverrideSpec> local =
        annotationIndex.findAttributeOverrides(ownerClass, componentPropName);
    merged.putAll(local);
    return merged;
  }

  private static ColumnOverrideSpec findOverrideForProperty(
      Map<String, ColumnOverrideSpec> activeOverrides, String propName) {
    return activeOverrides.get(propName);
  }

  private void extractToOne(
      Metadata metadata,
      String defaultSchema,
      Class<?> ownerClass,
      Property prop,
      ToOne toOne,
      String attrPath,
      boolean partOfSubclassInSingleTable,
      List<ColumnMapping> out) {
    if (toOne.getColumnSpan() == 0) {
      return;
    }
    AnnotatedElement member = findAnnotatedMember(ownerClass, prop.getName());
    boolean nullable = isToOneNullable(prop, toOne, member);
    String refType =
        toOne.getReferencedEntityName() != null
            ? toOne.getReferencedEntityName()
            : resolveMemberClassName(member, Object.class.getName());
    ForeignKeyTarget fkTarget = resolveForeignKeyTarget(metadata, defaultSchema, toOne);

    for (Selectable selectable : toOne.getSelectables()) {
      if (selectable instanceof Column col && !selectable.isFormula()) {
        boolean colNullable = nullable && col.isNullable();
        out.add(
            new ColumnMapping(
                attrPath,
                col.getName(),
                JavaKind.OTHER,
                refType,
                false,
                colNullable,
                null,
                false,
                null,
                false,
                partOfSubclassInSingleTable,
                JsonShape.NONE,
                fkTarget));
      }
    }
  }

  private static ForeignKeyTarget resolveForeignKeyTarget(
      Metadata metadata, String defaultSchema, ToOne toOne) {
    if (toOne.getColumnSpan() != 1) {
      return null;
    }
    String referencedEntityName = toOne.getReferencedEntityName();
    if (referencedEntityName == null || referencedEntityName.isBlank()) {
      return null;
    }
    PersistentClass targetPc = metadata.getEntityBinding(referencedEntityName);
    if (targetPc == null || targetPc instanceof UnionSubclass) {
      return null;
    }
    if (targetPc instanceof RootClass targetRoot
        && detectInheritanceKind(targetRoot) == InheritanceKind.TABLE_PER_CLASS) {
      return null;
    }
    Table targetTable = targetPc.getTable();
    if (targetTable == null || targetTable.getName() == null || targetTable.getName().isBlank()) {
      return null;
    }
    String targetSchema = resolveSchema(targetTable, defaultSchema);
    String targetColumn = resolveReferencedTargetColumn(targetPc, targetTable, toOne);
    if (targetColumn == null || targetColumn.isBlank()) {
      return null;
    }
    return new ForeignKeyTarget(
        targetPc.getEntityName(), targetSchema, targetTable.getName(), targetColumn);
  }

  private static String resolveReferencedTargetColumn(
      PersistentClass targetPc, Table targetTable, ToOne toOne) {
    String refPropName = toOne.getReferencedPropertyName();
    if (refPropName != null && !refPropName.isBlank()) {
      try {
        Property refProp = targetPc.getRecursiveProperty(refPropName);
        if (refProp != null
            && refProp.getValue() != null
            && refProp.getValue().getColumnSpan() == 1) {
          for (Selectable s : refProp.getValue().getSelectables()) {
            if (s instanceof Column col && !s.isFormula()) {
              return col.getName();
            }
          }
        }
      } catch (RuntimeException ignored) {
        log.debug(
            "Could not resolve referenced property '{}' on '{}'",
            refPropName,
            targetPc.getEntityName());
      }
    }
    if (toOne.isReferenceToPrimaryKey() || refPropName == null || refPropName.isBlank()) {
      List<String> targetIds = extractIdColumns(targetPc, targetTable);
      return targetIds.size() == 1 ? targetIds.get(0) : null;
    }
    return null;
  }

  private ColumnMapping extractBasicValue(
      Class<?> ownerClass,
      Property prop,
      BasicValue bv,
      String attrPath,
      boolean partOfSubclassInSingleTable,
      ColumnOverrideSpec overrideSpec,
      BytecodeAnnotationIndex annotationIndex) {
    Column column = findSingleColumn(bv);
    if (column == null) {
      // @Formula or non-column selectable: skip.
      return null;
    }

    AnnotatedElement member = findAnnotatedMember(ownerClass, prop.getName());
    BasicValue.Resolution<?> resolution = safeResolve(bv);
    Class<?> rawType = resolveRawType(bv, resolution, member);
    boolean javaPrimitive = rawType != null && rawType.isPrimitive();
    String javaType =
        rawType != null
            ? rawType.getName()
            : (bv.getTypeName() != null ? bv.getTypeName() : Object.class.getName());

    JavaKind javaKind = classifyJavaKind(rawType, javaPrimitive);
    boolean hasConverter = hasAttributeConverter(bv, member);
    boolean declaredNullable = isBasicNullable(prop, column, javaPrimitive, member);

    Integer declaredLength = null;
    boolean lengthExplicit = false;
    if (javaKind == JavaKind.STRING) {
      ExplicitLength explicitLength =
          resolveExplicitStringLength(
              ownerClass, prop.getName(), member, overrideSpec, annotationIndex);
      lengthExplicit = explicitLength.explicit();
      declaredLength = explicitLength.length();
    }

    EnumMapping enumMapping = null;
    if (javaKind == JavaKind.ENUM && rawType != null) {
      enumMapping = extractEnumMapping(bv, resolution, rawType, member);
    }

    JsonShape jsonShape = resolveJsonShape(bv, resolution, rawType, member);

    return new ColumnMapping(
        attrPath,
        column.getName(),
        javaKind,
        javaType,
        javaPrimitive,
        declaredNullable,
        declaredLength,
        lengthExplicit,
        enumMapping,
        hasConverter,
        partOfSubclassInSingleTable,
        jsonShape);
  }

  private static JsonShape resolveJsonShape(
      BasicValue bv,
      BasicValue.Resolution<?> resolution,
      Class<?> rawType,
      AnnotatedElement member) {
    boolean isJson = false;
    if (member != null) {
      JdbcTypeCode jdbcTypeCode = member.getAnnotation(JdbcTypeCode.class);
      if (jdbcTypeCode != null && jdbcTypeCode.value() == SqlTypes.JSON) {
        isJson = true;
      }
    }
    if (!isJson
        && bv.getExplicitJdbcTypeCode() != null
        && bv.getExplicitJdbcTypeCode() == SqlTypes.JSON) {
      isJson = true;
    }
    if (!isJson
        && resolution != null
        && resolution.getJdbcType() != null
        && resolution.getJdbcType().getDefaultSqlTypeCode() == SqlTypes.JSON) {
      isJson = true;
    }
    if (!isJson && rawType != null && rawType.getName().endsWith(".JsonNode")) {
      isJson = true;
    }
    if (!isJson) {
      return JsonShape.NONE;
    }
    if (rawType == null
        || String.class.equals(rawType)
        || Object.class.equals(rawType)
        || rawType.getName().endsWith(".JsonNode")) {
      return JsonShape.ANY;
    }
    if (Collection.class.isAssignableFrom(rawType) || rawType.isArray()) {
      return JsonShape.ARRAY;
    }
    return JsonShape.OBJECT;
  }

  private static ExplicitLength resolveExplicitStringLength(
      Class<?> ownerClass,
      String propName,
      AnnotatedElement member,
      ColumnOverrideSpec overrideSpec,
      BytecodeAnnotationIndex annotationIndex) {
    if (isLobOrLongText(member)) {
      return ExplicitLength.NONE;
    }

    if (overrideSpec != null) {
      if (overrideSpec.columnDefinitionIsText()) {
        return ExplicitLength.NONE;
      }
      if (overrideSpec.explicitLength() != null && overrideSpec.explicitLength() > 0) {
        return new ExplicitLength(true, overrideSpec.explicitLength());
      }
      return ExplicitLength.NONE;
    }

    ColumnOverrideSpec memberColumnSpec = annotationIndex.findColumnSpec(ownerClass, propName);
    if (memberColumnSpec == null) {
      return ExplicitLength.NONE;
    }
    if (memberColumnSpec.columnDefinitionIsText()) {
      return ExplicitLength.NONE;
    }
    if (memberColumnSpec.explicitLength() != null && memberColumnSpec.explicitLength() > 0) {
      return new ExplicitLength(true, memberColumnSpec.explicitLength());
    }
    return ExplicitLength.NONE;
  }

  private static boolean isLobOrLongText(AnnotatedElement member) {
    if (member == null) {
      return false;
    }
    if (member.getAnnotation(Lob.class) != null) {
      return true;
    }
    JdbcTypeCode jdbcTypeCode = member.getAnnotation(JdbcTypeCode.class);
    if (jdbcTypeCode != null && LONG_OR_LOB_SQL_TYPES.contains(jdbcTypeCode.value())) {
      return true;
    }
    jakarta.persistence.Column colAnn = member.getAnnotation(jakarta.persistence.Column.class);
    if (colAnn != null && containsTextType(colAnn.columnDefinition())) {
      return true;
    }
    return false;
  }

  private static boolean containsTextType(String columnDefinition) {
    return columnDefinition != null && columnDefinition.toLowerCase(Locale.ROOT).contains("text");
  }

  private static BasicValue.Resolution<?> safeResolve(BasicValue bv) {
    try {
      BasicValue.Resolution<?> existing = bv.getResolution();
      return existing != null ? existing : bv.resolve();
    } catch (RuntimeException e) {
      log.debug("Could not resolve BasicValue via Hibernate resolution: {}", e.getMessage());
      return null;
    }
  }

  private static Column findSingleColumn(BasicValue bv) {
    for (Selectable selectable : bv.getSelectables()) {
      if (selectable instanceof Column col && !selectable.isFormula()) {
        return col;
      }
    }
    return null;
  }

  private static Class<?> resolveRawType(
      BasicValue bv, BasicValue.Resolution<?> resolution, AnnotatedElement member) {
    if (member instanceof Field f) {
      return f.getType();
    }
    if (member instanceof Method m) {
      return m.getReturnType();
    }
    if (resolution != null && resolution.getDomainJavaType() != null) {
      Class<?> cls = resolution.getDomainJavaType().getJavaTypeClass();
      if (cls != null) {
        return cls;
      }
    }
    Type resolved = bv.getResolvedJavaType();
    if (resolved instanceof Class<?> cls) {
      return cls;
    }
    if (resolved instanceof ParameterizedType pt && pt.getRawType() instanceof Class<?> cls) {
      return cls;
    }
    return null;
  }

  private static JavaKind classifyJavaKind(Class<?> rawType, boolean javaPrimitive) {
    if (javaPrimitive) {
      return JavaKind.PRIMITIVE;
    }
    if (rawType == null) {
      return JavaKind.OTHER;
    }
    if (rawType.isEnum()) {
      return JavaKind.ENUM;
    }
    if (String.class.equals(rawType)) {
      return JavaKind.STRING;
    }
    if (WRAPPER_TYPES.contains(rawType)) {
      return JavaKind.WRAPPER;
    }
    return JavaKind.OTHER;
  }

  private static boolean hasAttributeConverter(BasicValue bv, AnnotatedElement member) {
    if (bv.getJpaAttributeConverterDescriptor() != null) {
      return true;
    }
    if (member != null) {
      Convert convert = member.getAnnotation(Convert.class);
      if (convert != null && !convert.disableConversion()) {
        return true;
      }
    }
    return false;
  }

  private static boolean isBasicNullable(
      Property prop, Column column, boolean javaPrimitive, AnnotatedElement member) {
    if (javaPrimitive) {
      return false;
    }
    if (!column.isNullable() || !prop.isOptional()) {
      return false;
    }
    if (member != null) {
      jakarta.persistence.Column colAnn = member.getAnnotation(jakarta.persistence.Column.class);
      if (colAnn != null && !colAnn.nullable()) {
        return false;
      }
      Basic basicAnn = member.getAnnotation(Basic.class);
      if (basicAnn != null && !basicAnn.optional()) {
        return false;
      }
    }
    return true;
  }

  private static boolean isToOneNullable(Property prop, ToOne toOne, AnnotatedElement member) {
    if (!prop.isOptional() || !toOne.isNullable()) {
      return false;
    }
    if (member != null) {
      ManyToOne mto = member.getAnnotation(ManyToOne.class);
      if (mto != null && !mto.optional()) {
        return false;
      }
      OneToOne oto = member.getAnnotation(OneToOne.class);
      if (oto != null && !oto.optional()) {
        return false;
      }
      JoinColumn jc = member.getAnnotation(JoinColumn.class);
      if (jc != null && !jc.nullable()) {
        return false;
      }
    }
    return true;
  }

  private static EnumMapping extractEnumMapping(
      BasicValue bv,
      BasicValue.Resolution<?> resolution,
      Class<?> enumClass,
      AnnotatedElement member) {
    EnumStyle style = resolveEnumStyle(bv, member);
    boolean nativeDbEnum = isNativeEnum(bv, resolution, member);
    List<String> constants =
        Arrays.stream(enumClass.getEnumConstants()).map(c -> ((Enum<?>) c).name()).toList();
    return new EnumMapping(style, constants, nativeDbEnum);
  }

  private static EnumStyle resolveEnumStyle(BasicValue bv, AnnotatedElement member) {
    jakarta.persistence.EnumType enumType = bv.getEnumeratedType();
    if (enumType == null) {
      enumType = bv.getEnumerationStyle();
    }
    if (enumType == null && member != null) {
      Enumerated ann = member.getAnnotation(Enumerated.class);
      if (ann != null) {
        enumType = ann.value();
      }
    }
    if (enumType == jakarta.persistence.EnumType.STRING) {
      return EnumStyle.STRING;
    }
    return EnumStyle.ORDINAL;
  }

  private static boolean isNativeEnum(
      BasicValue bv, BasicValue.Resolution<?> resolution, AnnotatedElement member) {
    if (resolution != null && resolution.getJdbcType() != null) {
      int code = resolution.getJdbcType().getJdbcTypeCode();
      int defaultCode = resolution.getJdbcType().getDefaultSqlTypeCode();
      if (isNativeEnumSqlTypeCode(code) || isNativeEnumSqlTypeCode(defaultCode)) {
        return true;
      }
    }
    Integer explicitCode = bv.getExplicitJdbcTypeCode();
    if (explicitCode != null && isNativeEnumSqlTypeCode(explicitCode)) {
      return true;
    }
    if (member != null) {
      JdbcTypeCode jdbcTypeCode = member.getAnnotation(JdbcTypeCode.class);
      if (jdbcTypeCode != null && isNativeEnumSqlTypeCode(jdbcTypeCode.value())) {
        return true;
      }
      JdbcType jdbcType = member.getAnnotation(JdbcType.class);
      if (jdbcType != null) {
        String name = jdbcType.value().getSimpleName();
        if (name.contains("Enum") || name.contains("ENUM")) {
          return true;
        }
      }
    }
    if (bv instanceof JdbcTypeIndicators indicators && bv.getExplicitJdbcTypeAccess() != null) {
      return bv.isPreferNativeEnumTypesEnabled()
          && indicators.getEnumeratedType() != null
          && bv.getExplicitJdbcTypeCode() != null
          && isNativeEnumSqlTypeCode(bv.getExplicitJdbcTypeCode());
    }
    return false;
  }

  private static boolean isNativeEnumSqlTypeCode(int code) {
    return code == SqlTypes.NAMED_ENUM
        || code == SqlTypes.NAMED_ORDINAL_ENUM
        || code == SqlTypes.ENUM
        || code == SqlTypes.ORDINAL_ENUM;
  }

  private static InheritanceKind detectInheritanceKind(RootClass root) {
    for (PersistentClass sub : root.getSubclassClosure()) {
      if (sub instanceof UnionSubclass) {
        return InheritanceKind.TABLE_PER_CLASS;
      }
      if (sub instanceof JoinedSubclass) {
        return InheritanceKind.JOINED;
      }
      if (sub instanceof SingleTableSubclass) {
        return InheritanceKind.SINGLE_TABLE;
      }
    }
    Class<?> mappedClass = root.getMappedClass();
    if (mappedClass != null) {
      Inheritance ann = mappedClass.getAnnotation(Inheritance.class);
      if (ann != null) {
        return switch (ann.strategy()) {
          case SINGLE_TABLE -> InheritanceKind.SINGLE_TABLE;
          case JOINED -> InheritanceKind.JOINED;
          case TABLE_PER_CLASS -> InheritanceKind.TABLE_PER_CLASS;
        };
      }
    }
    return InheritanceKind.NONE;
  }

  private static List<String> extractIdColumns(PersistentClass pc, Table table) {
    List<String> ids = new ArrayList<>();
    PrimaryKey pk = table.getPrimaryKey();
    if (pk != null && !pk.getColumns().isEmpty()) {
      for (Column col : pk.getColumns()) {
        ids.add(col.getName());
      }
      return ids;
    }
    KeyValue key = pc.getIdentifier();
    if (key != null) {
      for (Column col : key.getColumns()) {
        ids.add(col.getName());
      }
    }
    return ids;
  }

  private static String resolveSchema(Table table, String defaultSchema) {
    if (table.getSchema() != null && !table.getSchema().isBlank()) {
      return table.getSchema();
    }
    if (defaultSchema != null && !defaultSchema.isBlank()) {
      return defaultSchema;
    }
    return null;
  }

  private static String resolveNamingStrategy(NamingStrategyOption option) {
    return switch (option.kind()) {
      case SPRING -> PhysicalNamingStrategySnakeCaseImpl.class.getName();
      case JPA -> PhysicalNamingStrategyStandardImpl.class.getName();
      case CUSTOM -> option.customClassName();
    };
  }

  private static Class<?> safeComponentClass(
      Component component, Class<?> ownerClass, String propertyName) {
    try {
      Class<?> cls = component.getComponentClass();
      if (cls != null) {
        return cls;
      }
    } catch (RuntimeException ignored) {
      // Fall back to reflection below.
    }
    AnnotatedElement member = findAnnotatedMember(ownerClass, propertyName);
    if (member instanceof Field f) {
      return f.getType();
    }
    if (member instanceof Method m) {
      return m.getReturnType();
    }
    return ownerClass;
  }

  private static AnnotatedElement findAnnotatedMember(Class<?> ownerClass, String propName) {
    if (ownerClass == null || propName == null) {
      return null;
    }
    Class<?> current = ownerClass;
    while (current != null && !Object.class.equals(current)) {
      try {
        return current.getDeclaredField(propName);
      } catch (NoSuchFieldException ignored) {
        // Check getter methods next.
      }
      String capitalized = Character.toUpperCase(propName.charAt(0)) + propName.substring(1);
      for (String getterName : List.of("get" + capitalized, "is" + capitalized)) {
        try {
          return current.getDeclaredMethod(getterName);
        } catch (NoSuchMethodException ignored) {
          // Continue searching.
        }
      }
      current = current.getSuperclass();
    }
    return null;
  }

  private static String resolveMemberClassName(AnnotatedElement member, String fallback) {
    if (member instanceof Field f) {
      return f.getType().getName();
    }
    if (member instanceof Method m) {
      return m.getReturnType().getName();
    }
    return fallback;
  }

  private record ExplicitLength(boolean explicit, Integer length) {
    static final ExplicitLength NONE = new ExplicitLength(false, null);
  }

  private record ColumnOverrideSpec(Integer explicitLength, boolean columnDefinitionIsText) {}

  private static final class BytecodeAnnotationIndex {
    private static final String COLUMN_ANN = jakarta.persistence.Column.class.getName();
    private static final String OVERRIDE_ANN = AttributeOverride.class.getName();
    private static final String OVERRIDES_ANN = AttributeOverrides.class.getName();

    private final Map<String, ColumnOverrideSpec> columnSpecsByMemberKey;
    private final Map<String, Map<String, ColumnOverrideSpec>> overridesByMemberKey;

    private BytecodeAnnotationIndex(
        Map<String, ColumnOverrideSpec> columnSpecsByMemberKey,
        Map<String, Map<String, ColumnOverrideSpec>> overridesByMemberKey) {
      this.columnSpecsByMemberKey = columnSpecsByMemberKey;
      this.overridesByMemberKey = overridesByMemberKey;
    }

    static BytecodeAnnotationIndex scan(
        Collection<Class<?>> managedClasses, Metadata metadata, Set<ClassLoader> classLoaders) {
      Set<String> classNames = new LinkedHashSet<>();
      Set<ClassLoader> loaders = new LinkedHashSet<>(classLoaders);
      for (Class<?> clazz : managedClasses) {
        collectHierarchy(clazz, classNames, loaders);
      }
      for (PersistentClass pc : metadata.getEntityBindings()) {
        collectHierarchy(pc.getMappedClass(), classNames, loaders);
        for (Property prop : pc.getPropertyClosure()) {
          if (prop.getValue() instanceof Component comp) {
            collectComponentHierarchy(comp, classNames, loaders);
          }
        }
      }

      if (classNames.isEmpty()) {
        return new BytecodeAnnotationIndex(Map.of(), Map.of());
      }

      Set<URL> extraUrls = new LinkedHashSet<>();
      for (ClassLoader cl : loaders) {
        if (cl instanceof URLClassLoader urlCl) {
          extraUrls.addAll(Arrays.asList(urlCl.getURLs()));
        }
      }

      ClassGraph cg =
          new ClassGraph()
              .enableClassInfo()
              .enableFieldInfo()
              .enableMethodInfo()
              .enableAnnotationInfo()
              .ignoreClassVisibility()
              .ignoreFieldVisibility()
              .ignoreMethodVisibility()
              .enableClasspath()
              .acceptClasses(classNames.toArray(String[]::new));
      if (!loaders.isEmpty()) {
        cg.enableClassLoaders(loaders.toArray(ClassLoader[]::new));
      }
      if (!extraUrls.isEmpty()) {
        cg.enableClasspathEntries(extraUrls);
      }

      Map<String, ColumnOverrideSpec> columnSpecs = new HashMap<>();
      Map<String, Map<String, ColumnOverrideSpec>> overrides = new HashMap<>();

      try (ScanResult scanResult = cg.scan()) {
        for (String className : classNames) {
          ClassInfo ci = scanResult.getClassInfo(className);
          if (ci == null) {
            continue;
          }
          for (FieldInfo fi : ci.getDeclaredFieldInfo()) {
            String key = memberKey(className, fi.getName());
            var directAnns = fi.getDirectAnnotationInfo();
            AnnotationInfo colAnn = directAnns.get(COLUMN_ANN);
            if (colAnn != null) {
              columnSpecs.put(key, parseColumnSpec(colAnn));
            }
            Map<String, ColumnOverrideSpec> fieldOverrides = parseAttributeOverrides(directAnns);
            if (!fieldOverrides.isEmpty()) {
              overrides.put(key, fieldOverrides);
            }
          }
          for (MethodInfo mi : ci.getDeclaredMethodInfo()) {
            if (!mi.getParameterInfo().isEmpty()) {
              continue;
            }
            String propName = getterToPropertyName(mi.getName());
            if (propName == null) {
              continue;
            }
            String key = memberKey(className, propName);
            var directAnns = mi.getDirectAnnotationInfo();
            AnnotationInfo colAnn = directAnns.get(COLUMN_ANN);
            if (colAnn != null) {
              columnSpecs.putIfAbsent(key, parseColumnSpec(colAnn));
            }
            Map<String, ColumnOverrideSpec> methodOverrides = parseAttributeOverrides(directAnns);
            if (!methodOverrides.isEmpty()) {
              overrides.putIfAbsent(key, methodOverrides);
            }
          }
        }
      } catch (RuntimeException e) {
        log.debug("Failed bytecode annotation scan for explicit lengths: {}", e.getMessage());
        return new BytecodeAnnotationIndex(Map.of(), Map.of());
      }

      return new BytecodeAnnotationIndex(columnSpecs, overrides);
    }

    ColumnOverrideSpec findColumnSpec(Class<?> ownerClass, String propName) {
      Class<?> current = ownerClass;
      while (current != null && !Object.class.equals(current)) {
        ColumnOverrideSpec spec =
            columnSpecsByMemberKey.get(memberKey(current.getName(), propName));
        if (spec != null) {
          return spec;
        }
        current = current.getSuperclass();
      }
      return null;
    }

    Map<String, ColumnOverrideSpec> findAttributeOverrides(Class<?> ownerClass, String propName) {
      Class<?> current = ownerClass;
      while (current != null && !Object.class.equals(current)) {
        Map<String, ColumnOverrideSpec> found =
            overridesByMemberKey.get(memberKey(current.getName(), propName));
        if (found != null) {
          return found;
        }
        current = current.getSuperclass();
      }
      return Map.of();
    }

    private static ColumnOverrideSpec parseColumnSpec(AnnotationInfo colAnn) {
      Integer explicitLength = null;
      boolean isText = false;
      for (AnnotationParameterValue apv : colAnn.getDeclaredParameterValues()) {
        if ("length".equals(apv.getName()) && apv.getValue() instanceof Number num) {
          explicitLength = num.intValue();
        } else if ("columnDefinition".equals(apv.getName())
            && apv.getValue() instanceof String def) {
          isText = containsTextType(def);
        }
      }
      return new ColumnOverrideSpec(explicitLength, isText);
    }

    private static Map<String, ColumnOverrideSpec> parseAttributeOverrides(
        List<AnnotationInfo> annotations) {
      if (annotations == null || annotations.isEmpty()) {
        return Map.of();
      }
      Map<String, ColumnOverrideSpec> result = new HashMap<>();
      for (AnnotationInfo ann : annotations) {
        if (OVERRIDE_ANN.equals(ann.getName())) {
          addSingleOverride(ann, result);
        } else if (OVERRIDES_ANN.equals(ann.getName())) {
          AnnotationParameterValue valueParam = ann.getParameterValues().get("value");
          if (valueParam != null && valueParam.getValue() instanceof Object[] nested) {
            for (Object item : nested) {
              if (item instanceof AnnotationInfo nestedAnn) {
                addSingleOverride(nestedAnn, result);
              }
            }
          }
        }
      }
      return result;
    }

    private static void addSingleOverride(
        AnnotationInfo overrideAnn, Map<String, ColumnOverrideSpec> out) {
      AnnotationParameterValue nameParam = overrideAnn.getDeclaredParameterValues().get("name");
      AnnotationParameterValue colParam = overrideAnn.getDeclaredParameterValues().get("column");
      if (nameParam != null
          && nameParam.getValue() instanceof String attrName
          && colParam != null
          && colParam.getValue() instanceof AnnotationInfo colAnn) {
        out.put(attrName, parseColumnSpec(colAnn));
      }
    }

    private static void collectComponentHierarchy(
        Component component, Set<String> classNames, Set<ClassLoader> loaders) {
      try {
        Class<?> compClass = component.getComponentClass();
        collectHierarchy(compClass, classNames, loaders);
      } catch (RuntimeException ignored) {
        // Ignore if unresolvable.
      }
      for (Property prop : component.getProperties()) {
        if (prop.getValue() instanceof Component nested) {
          collectComponentHierarchy(nested, classNames, loaders);
        }
      }
    }

    private static void collectHierarchy(
        Class<?> clazz, Set<String> classNames, Set<ClassLoader> loaders) {
      Class<?> current = clazz;
      while (current != null && !Object.class.equals(current)) {
        classNames.add(current.getName());
        if (current.getClassLoader() != null) {
          loaders.add(current.getClassLoader());
        }
        current = current.getSuperclass();
      }
    }

    private static String memberKey(String className, String propName) {
      return className + "#" + propName;
    }

    private static String getterToPropertyName(String methodName) {
      if (methodName.startsWith("get") && methodName.length() > 3) {
        return Character.toLowerCase(methodName.charAt(3)) + methodName.substring(4);
      }
      if (methodName.startsWith("is") && methodName.length() > 2) {
        return Character.toLowerCase(methodName.charAt(2)) + methodName.substring(3);
      }
      return null;
    }
  }
}
