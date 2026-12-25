package io.github.xi11a.rowguard.cli;

import io.github.xi11a.rowguard.rule.Rule;
import io.github.xi11a.rowguard.rule.Rules;
import java.io.PrintWriter;
import java.util.List;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.ExitCode;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Spec;

/** Prints the built-in rule catalogue ({@code RG001}–{@code RG010}). */
@Command(
    name = "rules",
    mixinStandardHelpOptions = true,
    description = "Print the built-in rowguard-jpa rule catalogue.")
public final class RulesCommand implements Callable<Integer> {

  @Spec private CommandSpec spec;

  /** Creates the {@code rules} subcommand. */
  public RulesCommand() {}

  @Override
  public Integer call() {
    PrintWriter out = spec.commandLine().getOut();
    List<Rule> rules = Rules.all();
    int titleWidth =
        rules.stream().mapToInt(r -> r.title().length()).max().orElse("TITLE".length());
    titleWidth = Math.max(titleWidth, "TITLE".length());

    String header =
        String.format(
            "%-6s  %-" + titleWidth + "s  %-8s  %s", "ID", "TITLE", "SEVERITY", "DESCRIPTION");
    out.println(header);
    out.println("-".repeat(header.length()));
    for (Rule rule : rules) {
      String description = rule.optIn() ? "[opt-in] " + rule.description() : rule.description();
      out.printf(
          "%-6s  %-" + titleWidth + "s  %-8s  %s%n",
          rule.id(),
          rule.title(),
          rule.severity().name(),
          description);
    }
    out.flush();
    return ExitCode.OK;
  }
}
