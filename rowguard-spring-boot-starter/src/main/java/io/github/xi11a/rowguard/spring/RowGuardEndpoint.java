package io.github.xi11a.rowguard.spring;

import io.github.xi11a.rowguard.model.ColumnSummary;
import io.github.xi11a.rowguard.model.Finding;
import io.github.xi11a.rowguard.model.Meta;
import io.github.xi11a.rowguard.model.Notice;
import io.github.xi11a.rowguard.model.ScanResult;
import io.github.xi11a.rowguard.model.Severity;
import java.util.List;
import java.util.Objects;
import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.annotation.ReadOperation;

/**
 * Strictly read-only Spring Boot Actuator endpoint ({@code /actuator/rowguard}) returning
 * entity-to-row scan findings without database credentials.
 */
@Endpoint(id = "rowguard")
public class RowGuardEndpoint {

  private final RowGuardScanner scanner;

  /** Creates a {@link RowGuardEndpoint} backed by {@code scanner}. */
  public RowGuardEndpoint(RowGuardScanner scanner) {
    this.scanner = Objects.requireNonNull(scanner, "scanner must not be null");
  }

  /**
   * Executes or returns the cached read-only database integrity scan snapshot.
   *
   * @return read-only scan snapshot
   */
  @ReadOperation
  public RowGuardSnapshot rowguard() {
    ScanResult result = scanner.scan();
    long totalBadRows = result.summaries().stream().mapToLong(ColumnSummary::totalBadRows).sum();
    String status =
        result.hasFindingsAtOrAbove(Severity.ERROR)
            ? "ERROR"
            : (result.hasFindingsAtOrAbove(Severity.WARNING) ? "WARNING" : "PASS");
    return new RowGuardSnapshot(
        status,
        totalBadRows,
        result.meta(),
        result.summaries(),
        result.findings(),
        result.notices());
  }

  /** Immutable JSON payload exposed by {@code /actuator/rowguard}. */
  public record RowGuardSnapshot(
      String status,
      long totalBadRows,
      Meta meta,
      List<ColumnSummary> summaries,
      List<Finding> findings,
      List<Notice> notices) {}
}
