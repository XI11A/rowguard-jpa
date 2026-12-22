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
import java.time.LocalDate;

/** Employee entity in the HR demo domain. */
@Entity
@Table(name = "employees")
public class Employee {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  private String fullName;

  private String email;

  @Enumerated(EnumType.STRING)
  @Column(length = 20)
  private EmploymentStatus status;

  private int grade;

  @Column(length = 200)
  private String bio;

  @Column private String notes;

  private LocalDate hireDate;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "department_id")
  private Department department;

  /** Required by JPA. */
  protected Employee() {}

  /**
   * Creates an employee.
   *
   * @param fullName employee full name
   * @param email work email
   * @param status employment status
   * @param grade pay grade (primitive int)
   * @param bio short biography (max 200 chars)
   * @param notes free-form HR notes (unbounded text, no explicit length)
   * @param hireDate date hired
   * @param department assigned department
   */
  public Employee(
      String fullName,
      String email,
      EmploymentStatus status,
      int grade,
      String bio,
      String notes,
      LocalDate hireDate,
      Department department) {
    this.fullName = fullName;
    this.email = email;
    this.status = status;
    this.grade = grade;
    this.bio = bio;
    this.notes = notes;
    this.hireDate = hireDate;
    this.department = department;
  }

  public Long getId() {
    return id;
  }

  public String getFullName() {
    return fullName;
  }

  public String getEmail() {
    return email;
  }

  public EmploymentStatus getStatus() {
    return status;
  }

  public int getGrade() {
    return grade;
  }

  public String getBio() {
    return bio;
  }

  public String getNotes() {
    return notes;
  }

  public LocalDate getHireDate() {
    return hireDate;
  }

  public Department getDepartment() {
    return department;
  }
}
