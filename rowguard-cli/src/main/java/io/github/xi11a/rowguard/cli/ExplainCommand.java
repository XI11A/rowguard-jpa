package io.github.xi11a.rowguard.cli;

import io.github.xi11a.rowguard.rule.Rules;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.ExitCode;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.ParameterException;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.Spec;

/** Prints the detailed markdown explanation for a single built-in rule ID. */
@Command(
    name = "explain",
    mixinStandardHelpOptions = true,
    description = "Print detailed documentation for a rule ID (for example RG001).")
public final class ExplainCommand implements Callable<Integer> {

  @Spec private CommandSpec spec;

  @Parameters(index = "0", paramLabel = "<RULE_ID>", description = "Rule ID such as RG001.")
  private String ruleId;

  /** Creates the {@code explain} subcommand. */
  public ExplainCommand() {}

  @Override
  public Integer call() throws IOException {
    String normalized = ruleId == null ? "" : ruleId.trim().toUpperCase(Locale.ROOT);
    try {
      Rules.byIds(List.of(normalized));
    } catch (IllegalArgumentException ex) {
      throw new ParameterException(spec.commandLine(), ex.getMessage(), ex);
    }

    String resourcePath = "/rules/" + normalized + ".md";
    try (InputStream stream = ExplainCommand.class.getResourceAsStream(resourcePath)) {
      if (stream == null) {
        throw new ParameterException(
            spec.commandLine(), "No explanation available for rule: " + normalized);
      }
      String doc = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
      PrintWriter out = spec.commandLine().getOut();
      out.print(doc);
      if (!doc.endsWith("\n")) {
        out.println();
      }
      out.flush();
    }
    return ExitCode.OK;
  }
}
