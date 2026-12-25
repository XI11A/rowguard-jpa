package io.github.xi11a.rowguard.mapping.fixtures;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Converter;
import jakarta.persistence.DiscriminatorColumn;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinColumns;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.io.Serializable;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.hibernate.annotations.Formula;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** JPA mapping fixtures used across M1 unit tests. */
public final class MappingFixtures {

  private MappingFixtures() {}

  public enum Color {
    RED,
    GREEN,
    BLUE
  }

  public enum Priority {
    LOW,
    MEDIUM,
    HIGH
  }

  @Entity
  @Table(name = "enum_and_primitive_samples")
  public static class EnumAndPrimitiveEntity {
    @Id private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "string_color", length = 16, nullable = false)
    private Color stringColor;

    @Enumerated(EnumType.ORDINAL)
    private Priority ordinalPriority;

    // Default JPA @Enumerated when omitted is ORDINAL
    private Color defaultOrdinalColor;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    private Color nativePgEnumColor;

    private int primitiveCount;
    private boolean primitiveFlag;
    private Integer wrapperCount;
    private Boolean wrapperFlag;

    @Basic(optional = false)
    private String basicNonNull;

    @Column(length = 42)
    private String boundedText;

    @Column(length = 255)
    private String explicit255Text;

    @Lob private String lobText;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(length = 100)
    private String longJdbcText;

    @Column(columnDefinition = "text", length = 100)
    private String textDefColumn;

    private String unboundedText;
  }

  @Embeddable
  public static class PostalAddress {
    @Column(length = 120, nullable = false)
    private String street;

    @Column(name = "postal_code", length = 10)
    private String zip;
  }

  @Entity
  @Table(name = "customers")
  public static class CustomerWithEmbeddables {
    @Id private Long id;

    @Embedded private PostalAddress address;

    @Embedded
    @AttributeOverride(name = "street", column = @Column(name = "billing_street", length = 80))
    @AttributeOverride(name = "zip", column = @Column(name = "billing_zip"))
    private PostalAddress billingAddress;
  }

  @MappedSuperclass
  public abstract static class AuditableBase {
    @Column(nullable = false)
    private Instant createdAt;

    @Column(length = 64)
    private String createdBy;
  }

  @Entity
  @Table(name = "audit_records")
  public static class AuditRecord extends AuditableBase {
    @Id private Long id;
    private String payload;
  }

  @Entity
  @Table(name = "vehicles")
  @Inheritance(strategy = InheritanceType.SINGLE_TABLE)
  @DiscriminatorColumn(name = "vehicle_type")
  public abstract static class Vehicle {
    @Id private Long id;

    @Column(nullable = false, length = 32)
    private String vin;
  }

  @Entity
  @DiscriminatorValue("CAR")
  public static class Car extends Vehicle {
    private int seats;

    @Enumerated(EnumType.STRING)
    private Color paintColor;
  }

  @Entity
  @DiscriminatorValue("TRUCK")
  public static class Truck extends Vehicle {
    @Column(nullable = false)
    private Double payloadTons;
  }

  @Entity
  @Table(name = "accounts")
  @Inheritance(strategy = InheritanceType.JOINED)
  public static class Account {
    @Id private Long id;

    @Column(nullable = false)
    private String ownerName;
  }

  @Entity
  @Table(name = "savings_accounts")
  public static class SavingsAccount extends Account {
    private double interestRate;
  }

  @Entity
  @Table(name = "tpc_base")
  @Inheritance(strategy = InheritanceType.TABLE_PER_CLASS)
  public abstract static class TablePerClassBase {
    @Id private Long id;
    private String label;
  }

  @Entity
  @Table(name = "tpc_child")
  public static class TablePerClassChild extends TablePerClassBase {
    private int rank;
  }

  @Embeddable
  public static class TenantKey implements Serializable {
    private String tenantId;
    private String itemCode;

    @Override
    public boolean equals(Object o) {
      if (this == o) {
        return true;
      }
      if (!(o instanceof TenantKey other)) {
        return false;
      }
      return Objects.equals(tenantId, other.tenantId) && Objects.equals(itemCode, other.itemCode);
    }

    @Override
    public int hashCode() {
      return Objects.hash(tenantId, itemCode);
    }
  }

  @Entity
  @Table(name = "tenant_items")
  public static class EmbeddedIdEntity {
    @EmbeddedId private TenantKey id;

    @Column(length = 50, nullable = false)
    private String title;
  }

  public static class OrderLineId implements Serializable {
    private Long orderId;
    private Integer lineNo;

    @Override
    public boolean equals(Object o) {
      if (this == o) {
        return true;
      }
      if (!(o instanceof OrderLineId other)) {
        return false;
      }
      return Objects.equals(orderId, other.orderId) && Objects.equals(lineNo, other.lineNo);
    }

    @Override
    public int hashCode() {
      return Objects.hash(orderId, lineNo);
    }
  }

  @Entity
  @IdClass(OrderLineId.class)
  @Table(name = "order_lines")
  public static class IdClassEntity {
    @Id private Long orderId;
    @Id private Integer lineNo;
    private int quantity;
  }

  @Entity
  @Table(name = "parents")
  public static class ParentEntity {
    @Id private Long id;

    @OneToMany(mappedBy = "parent")
    private List<ChildEntity> children;

    @OneToOne(mappedBy = "parent")
    private ParentProfile profile;

    @Transient private String transientNote;

    @Formula("upper(name)")
    private String computedUpper;

    private String name;
  }

  @Entity
  @Table(name = "children")
  public static class ChildEntity {
    @Id private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "parent_id")
    private ParentEntity parent;

    @ManyToOne
    @JoinColumn(name = "optional_parent_id")
    private ParentEntity optionalParent;
  }

  @Entity
  @Table(name = "parent_profiles")
  public static class ParentProfile {
    @Id private Long id;

    @OneToOne(optional = false)
    @JoinColumn(name = "parent_id", nullable = false)
    private ParentEntity parent;
  }

  public static class YesNoStringConverter implements AttributeConverter<Boolean, String> {
    @Override
    public String convertToDatabaseColumn(Boolean attribute) {
      return Boolean.TRUE.equals(attribute) ? "Y" : "N";
    }

    @Override
    public Boolean convertToEntityAttribute(String dbData) {
      return "Y".equals(dbData);
    }
  }

  public record CustomTag(String code) {}

  @Converter(autoApply = true)
  public static class AutoTagConverter implements AttributeConverter<CustomTag, String> {
    @Override
    public String convertToDatabaseColumn(CustomTag attribute) {
      return attribute == null ? null : attribute.code();
    }

    @Override
    public CustomTag convertToEntityAttribute(String dbData) {
      return dbData == null ? null : new CustomTag(dbData);
    }
  }

  @Entity
  @Table(name = "converter_samples")
  public static class ConverterEntity {
    @Id private Long id;

    @Convert(converter = YesNoStringConverter.class)
    private Boolean activeFlag;

    private CustomTag autoConvertedTag;

    private String plainField;
  }

  @Entity
  @Table(name = "json_samples")
  public static class JsonEntity {
    @Id private Long id;

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> objectPayload;

    @JdbcTypeCode(SqlTypes.JSON)
    private List<String> arrayTags;

    @JdbcTypeCode(SqlTypes.JSON)
    private String rawJson;

    private String plainText;
  }

  @Entity
  @Table(name = "ref_targets")
  public static class ReferencedTargetEntity {
    @Id private Long id;

    @Column(name = "ext_code", unique = true)
    private String extCode;
  }

  @Entity
  @Table(name = "fk_children")
  public static class SelfRefAndNonPkChild {
    @Id private Long id;

    @ManyToOne
    @JoinColumn(name = "manager_id")
    private SelfRefAndNonPkChild manager;

    @ManyToOne
    @JoinColumn(name = "target_code", referencedColumnName = "ext_code")
    private ReferencedTargetEntity targetByCode;
  }

  @Entity
  @Table(name = "composite_fk_children")
  public static class CompositeFkChild {
    @Id private Long id;

    @ManyToOne
    @JoinColumns({@JoinColumn(name = "fk_tenant_id"), @JoinColumn(name = "fk_item_code")})
    private EmbeddedIdEntity tenantItem;
  }
}
