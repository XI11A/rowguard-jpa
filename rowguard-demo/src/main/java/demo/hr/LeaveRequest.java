package demo.hr;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Leave request entity in the HR demo domain. */
@Entity
@Table(name = "leave_requests")
public class LeaveRequest {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "employee_id")
  private Employee employee;

  @Enumerated(EnumType.ORDINAL)
  private LeaveType type;

  private int days;

  private boolean approved;

  @Column(nullable = false)
  private String reason;

  /** Required by JPA. */
  protected LeaveRequest() {}

  /**
   * Creates a leave request.
   *
   * @param employee requesting employee
   * @param type leave category
   * @param days number of days
   * @param approved whether approved (primitive boolean)
   * @param reason reason text (non-nullable)
   */
  public LeaveRequest(
      Employee employee, LeaveType type, int days, boolean approved, String reason) {
    this.employee = employee;
    this.type = type;
    this.days = days;
    this.approved = approved;
    this.reason = reason;
  }

  public Long getId() {
    return id;
  }

  public Employee getEmployee() {
    return employee;
  }

  public LeaveType getType() {
    return type;
  }

  public int getDays() {
    return days;
  }

  public boolean isApproved() {
    return approved;
  }

  public String getReason() {
    return reason;
  }
}
