import { Callout } from '../Callout'
import { CodeBlock } from '../CodeBlock'

export function InstallationSection() {
  return (
    <div className="space-y-10">
      <header className="border-b border-slate-200 pb-6 dark:border-slate-800">
        <p className="mb-1 text-xs font-semibold uppercase tracking-widest text-teal-700 dark:text-teal-400">
          Getting Started
        </p>
        <h1 className="text-3xl font-bold tracking-tight text-slate-900 dark:text-slate-50">
          Installation
        </h1>
        <p className="mt-2 text-base text-slate-600 dark:text-slate-300">
          Choose the shaded CLI uber-JAR, multi-arch Docker image, Maven/Gradle library artifacts, or
          a local source build. Prerequisites: <strong>Java 21+</strong> (tested on Java 21 &amp; 25).
        </p>
      </header>

      <section id="install-cli" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          1. CLI Uber-JAR &amp; Wrapper
        </h2>
        <p className="text-sm leading-relaxed text-slate-600 dark:text-slate-300">
          The shaded CLI JAR bundles <code className="font-mono">rowguard-core</code>, Hibernate 7.4
          metadata extraction, ClassGraph, PostgreSQL, MySQL, and MariaDB JDBC drivers, and the
          single-file HTML report template in a single executable artifact.
        </p>
        <CodeBlock
          language="bash"
          title="Download v2.0.0 CLI uber-JAR + verify SHA-256"
          code={`curl -fsSL -O https://github.com/xi11a/rowguard-jpa/releases/download/v2.0.0/rowguard-cli-2.0.0-all.jar
curl -fsSL -O https://github.com/xi11a/rowguard-jpa/releases/download/v2.0.0/SHA256SUMS.txt
sha256sum -c SHA256SUMS.txt

java -jar rowguard-cli-2.0.0-all.jar --version
java -jar rowguard-cli-2.0.0-all.jar rules`}
        />
        <p className="text-sm text-slate-600 dark:text-slate-300">
          Inside a cloned repository, the included launcher <code className="font-mono">./bin/rowguard</code>{' '}
          automatically resolves <code className="font-mono">ROWGUARD_CLI_JAR</code>, a JAR beside the
          script, or <code className="font-mono">rowguard-cli/target/rowguard-cli-*-all.jar</code>:
        </p>
        <CodeBlock
          language="bash"
          title="Using ./bin/rowguard"
          code={`export ROWGUARD_CLI_JAR=/opt/tools/rowguard-cli-2.0.0-all.jar
./bin/rowguard scan --help`}
        />
      </section>

      <section id="install-docker" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          2. Docker &amp; GHCR
        </h2>
        <p className="text-sm leading-relaxed text-slate-600 dark:text-slate-300">
          Each release publishes a non-root Alpine JRE 21 container image at{' '}
          <code className="font-mono">ghcr.io/xi11a/rowguard-jpa</code>. Mount compiled entity
          classes read-only (<code className="font-mono">:ro</code>) and an output directory for reports.
        </p>
        <CodeBlock
          language="bash"
          title="Run via GitHub Container Registry"
          code={`docker run --rm \\
  --network host \\
  -e ROWGUARD_DB_PASSWORD \\
  -v "$PWD/target/classes:/workspace/classes:ro" \\
  -v "$PWD/target/reports:/workspace/out" \\
  ghcr.io/xi11a/rowguard-jpa:2.0.0 scan \\
  --classes /workspace/classes \\
  --jdbc-url "jdbc:postgresql://localhost:5432/app" \\
  --user rowguard_ro \\
  --password-env ROWGUARD_DB_PASSWORD \\
  --report /workspace/out/rowguard-report.html`}
        />
        <Callout kind="note" title="Linux Docker networking tip">
          When scanning a database bound to <code className="font-mono">localhost</code> on the host from
          inside a container, pass <code className="font-mono">--network host</code> on Linux or use{' '}
          <code className="font-mono">host.docker.internal</code> on macOS/Windows.
        </Callout>
      </section>

      <section id="install-maven" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          3. Java, JUnit, Maven Plugin &amp; Spring Boot Starter
        </h2>
        <p className="text-sm leading-relaxed text-slate-600 dark:text-slate-300">
          Add <code className="font-mono">io.github.xi11a</code> dependencies directly from{' '}
          <a
            href="https://central.sonatype.com/search?q=g:io.github.xi11a"
            target="_blank"
            rel="noreferrer"
            className="font-medium text-teal-700 underline decoration-teal-700/40 underline-offset-2 hover:text-teal-800 dark:text-teal-400 dark:hover:text-teal-300"
          >
            Maven Central
          </a>
          , or install artifacts locally into <code className="font-mono">~/.m2</code> with{' '}
          <code className="font-mono">./mvnw -B -DskipTests install</code>:
        </p>
        <CodeBlock
          language="xml"
          title="Maven dependencies (pick what you need)"
          code={`<!-- Core programmatic API (no Spring dependency) -->
<dependency>
  <groupId>io.github.xi11a</groupId>
  <artifactId>rowguard-core</artifactId>
  <version>2.0.0</version>
</dependency>

<!-- JUnit 5 assertion helpers -->
<dependency>
  <groupId>io.github.xi11a</groupId>
  <artifactId>rowguard-junit</artifactId>
  <version>2.0.0</version>
  <scope>test</scope>
</dependency>

<!-- Spring Boot 4.2.x read-only Actuator endpoint -->
<dependency>
  <groupId>io.github.xi11a</groupId>
  <artifactId>rowguard-spring-boot-starter</artifactId>
  <version>2.0.0</version>
</dependency>`}
        />

        <CodeBlock
          language="groovy"
          title="Gradle (Kotlin / Groovy DSL)"
          code={`repositories {
  mavenCentral()
  mavenLocal()
}

dependencies {
  implementation("io.github.xi11a:rowguard-core:2.0.0")
  implementation("io.github.xi11a:rowguard-spring-boot-starter:2.0.0") // optional Boot starter
  testImplementation("io.github.xi11a:rowguard-junit:2.0.0")
}`}
        />

        <p className="text-xs text-slate-600 dark:text-slate-400">
          All six Maven Central artifacts under <code className="font-mono">io.github.xi11a</code>:{' '}
          <code className="font-mono">rowguard-jpa</code> (POM),{' '}
          <code className="font-mono">rowguard-core</code>,{' '}
          <code className="font-mono">rowguard-cli</code>,{' '}
          <code className="font-mono">rowguard-junit</code>,{' '}
          <code className="font-mono">rowguard-maven-plugin</code>, and{' '}
          <code className="font-mono">rowguard-spring-boot-starter</code>.
        </p>

        <Callout kind="tip" title="JDBC drivers for library users">
          <code className="font-mono">rowguard-cli</code> and <code className="font-mono">rowguard-maven-plugin</code>{' '}
          bundle PostgreSQL, MySQL, and MariaDB drivers. When using <code className="font-mono">rowguard-core</code> or{' '}
          <code className="font-mono">rowguard-junit</code> directly inside your application, they reuse your
          project&apos;s <code className="font-mono">DataSource</code> and JDBC driver automatically.
        </Callout>
      </section>

      <section id="install-source" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          4. Building from Source
        </h2>
        <p className="text-sm text-slate-600 dark:text-slate-300">
          Prerequisites for full build &amp; tests: <strong>Java 21+</strong>, <strong>Node.js 22+</strong>{' '}
          (for <code className="font-mono">rowguard-report-ui</code>), and <strong>Docker</strong> (for Testcontainers).
        </p>
        <CodeBlock
          language="bash"
          title="Clone, verify, and install locally"
          code={`git clone https://github.com/xi11a/rowguard-jpa.git
cd rowguard-jpa

# Build UI, run unit + Testcontainers tests across PostgreSQL, MySQL & MariaDB
./mvnw -B verify

# Fast package without running Testcontainers
./mvnw -B -DskipTests package

# Build local Docker image
docker build -t rowguard-jpa:local .`}
        />
        <Callout kind="warning" title="Maven Wrapper rate-limit workaround">
          If <code className="font-mono">./mvnw</code> fails with HTTP 429 fetching Maven from{' '}
          <code className="font-mono">repo.maven.apache.org</code>, point the wrapper to Google&apos;s
          Maven Central mirror:{' '}
          <code className="font-mono">
            MVNW_REPOURL=https://maven-central.storage-download.googleapis.com/maven2 ./mvnw -B verify
          </code>
        </Callout>
      </section>
    </div>
  )
}
