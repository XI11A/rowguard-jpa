package io.github.xi11a.rowguard.sql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class SqlIdentifierTest {

  @Test
  void quotesIdentifiersAndEscapesEmbeddedDoubleQuotes() {
    assertThat(SqlIdentifier.quote("employees")).isEqualTo("\"employees\"");
    assertThat(SqlIdentifier.quote("MixedCase")).isEqualTo("\"MixedCase\"");
    assertThat(SqlIdentifier.quote("weird\"col")).isEqualTo("\"weird\"\"col\"");
    assertThat(SqlIdentifier.qualifiedTable("my\"schema", "my_table"))
        .isEqualTo("\"my\"\"schema\".\"my_table\"");
  }

  @Test
  void rejectsBlankOrNulIdentifiers() {
    assertThatThrownBy(() -> SqlIdentifier.quote(null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> SqlIdentifier.quote("  "))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> SqlIdentifier.quote("bad\0name"))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
