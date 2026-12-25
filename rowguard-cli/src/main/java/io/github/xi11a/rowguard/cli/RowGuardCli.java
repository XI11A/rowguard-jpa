package io.github.xi11a.rowguard.cli;

import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.function.Function;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.IFactory;
import picocli.CommandLine.IVersionProvider;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.ParameterException;
import picocli.CommandLine.Spec;

/** Main CLI entry point for {@code rowguard}. */
@Command(
    name = "rowguard",
    mixinStandardHelpOptions = true,
    versionProvider = RowGuardCli.VersionProvider.class,
    description =
        "Read-only scanner that checks PostgreSQL rows against JPA/Hibernate entity mappings.",
    subcommands = {ScanCommand.class, RulesCommand.class, ExplainCommand.class})
public final class RowGuardCli implements Callable<Integer> {

  /** Exit code returned when configuration or CLI arguments are invalid. */
  public static final int EXIT_USAGE = 2;

  /** Exit code returned when scanning or report I/O fails at runtime. */
  public static final int EXIT_RUNTIME = 3;

  @Spec private CommandSpec spec;

  /** Creates the root {@code rowguard} CLI command. */
  public RowGuardCli() {}

  /**
   * Program entry point.
   *
   * @param args CLI arguments
   */
  public static void main(String[] args) {
    int exitCode =
        execute(
            args,
            System::getenv,
            new PrintWriter(System.out, true, StandardCharsets.UTF_8),
            new PrintWriter(System.err, true, StandardCharsets.UTF_8));
    System.exit(exitCode);
  }

  /**
   * Executes the CLI against custom streams and environment lookup (useful for testing).
   *
   * @param args CLI arguments
   * @param envLookup environment variable lookup function
   * @param out standard output writer
   * @param err standard error writer
   * @return process exit code ({@code 0}, {@code 1}, {@code 2}, or {@code 3})
   */
  public static int execute(
      String[] args, Function<String, String> envLookup, PrintWriter out, PrintWriter err) {
    Objects.requireNonNull(args, "args must not be null");
    Objects.requireNonNull(envLookup, "envLookup must not be null");
    Objects.requireNonNull(out, "out must not be null");
    Objects.requireNonNull(err, "err must not be null");

    IFactory factory = new CliFactory(envLookup);
    CommandLine cmd = new CommandLine(new RowGuardCli(), factory);
    cmd.setOut(out);
    cmd.setErr(err);
    cmd.setExecutionExceptionHandler((ex, commandLine, parseResult) -> {
      PrintWriter errWriter = commandLine.getErr();
      if (ex instanceof ParameterException) {
        errWriter.println("Error: " + ex.getMessage());
        commandLine.usage(errWriter);
        errWriter.flush();
        return EXIT_USAGE;
      }
      errWriter.println("Runtime error: " + JdbcUrlSanitizer.sanitizeUrl(ex.getMessage()));
      errWriter.flush();
      return EXIT_RUNTIME;
    });
    cmd.setExitCodeExceptionMapper(ex -> {
      if (ex instanceof ParameterException) {
        return EXIT_USAGE;
      }
      return EXIT_RUNTIME;
    });

    int exitCode = cmd.execute(args);
    out.flush();
    err.flush();
    return exitCode;
  }

  @Override
  public Integer call() {
    PrintWriter err = spec.commandLine().getErr();
    err.println("Missing subcommand. Specify one of: scan, rules, explain.");
    spec.commandLine().usage(err);
    err.flush();
    return EXIT_USAGE;
  }

  /** Version provider reading JAR implementation metadata with local snapshot fallback. */
  public static final class VersionProvider implements IVersionProvider {

    /** Creates the version provider. */
    public VersionProvider() {}

    @Override
    public String[] getVersion() {
      Package pkg = RowGuardCli.class.getPackage();
      String version = pkg == null ? null : pkg.getImplementationVersion();
      if (version == null || version.isBlank()) {
        version = "0.7.0-SNAPSHOT";
      }
      return new String[] {"rowguard-jpa " + version};
    }
  }

  static final class RuntimeFailureException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    RuntimeFailureException(String message, Throwable cause) {
      super(message, cause);
    }
  }

  private static final class CliFactory implements IFactory {
    private final Function<String, String> envLookup;
    private final IFactory delegate = CommandLine.defaultFactory();

    private CliFactory(Function<String, String> envLookup) {
      this.envLookup = envLookup;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <K> K create(Class<K> cls) throws Exception {
      if (ScanCommand.class.equals(cls)) {
        return (K) new ScanCommand(envLookup);
      }
      return delegate.create(cls);
    }
  }
}
