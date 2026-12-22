package io.github.xi11a.rowguard.mapping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EntityScannerTest {

  private final EntityScanner scanner = new EntityScanner();

  @Test
  void scansPackagesForEntitiesMappedSuperclassesEmbeddablesAndConverters() {
    List<Class<?>> classes = scanner.scanPackages("io.github.xi11a.rowguard.mapping.fixtures");

    assertThat(classes)
        .extracting(Class::getSimpleName)
        .contains("EnumAndPrimitiveEntity", "PostalAddress", "AuditableBase", "AutoTagConverter");
    assertThat(classes)
        .extracting(Class::getSimpleName)
        .doesNotContain("YesNoStringConverter", "OrderLineId", "CustomTag");
  }

  @Test
  void scansJarFileWithClassGraph(@TempDir Path tempDir) throws Exception {
    Path demoClasses = resolveDemoClassesDir();
    Path jarPath = tempDir.resolve("demo-entities.jar");
    packageDirectoryAsJar(demoClasses, jarPath);

    try (EntityScanner.ScannedClasses scanned = scanner.scanPaths(List.of(jarPath), List.of())) {
      assertThat(scanned.classes())
          .extracting(Class::getName)
          .containsExactlyInAnyOrder(
              "demo.hr.Department", "demo.hr.Employee", "demo.hr.LeaveRequest");
    }
  }

  @Test
  void extraClasspathEntriesAreNotScannedForEntities(@TempDir Path tempDir) throws Exception {
    Path demoClasses = resolveDemoClassesDir();
    Path emptyTarget = tempDir.resolve("empty-entities");
    Files.createDirectories(emptyTarget);

    try (EntityScanner.ScannedClasses scanned =
        scanner.scanPaths(List.of(emptyTarget), List.of(demoClasses))) {
      assertThat(scanned.classes()).isEmpty();
    }
  }

  @Test
  void rejectsMissingScanPath(@TempDir Path tempDir) {
    Path missing = tempDir.resolve("does-not-exist");
    assertThatThrownBy(() -> scanner.scanPaths(List.of(missing), List.of()))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("does not exist");
  }

  @Test
  void parsesNamingStrategyOptions() {
    assertThat(NamingStrategyOption.parse(null)).isEqualTo(NamingStrategyOption.spring());
    assertThat(NamingStrategyOption.parse("SPRING")).isEqualTo(NamingStrategyOption.spring());
    assertThat(NamingStrategyOption.parse("jpa")).isEqualTo(NamingStrategyOption.jpa());
    assertThat(NamingStrategyOption.parse("com.example.MyStrategy"))
        .isEqualTo(NamingStrategyOption.custom("com.example.MyStrategy"));
  }

  private static Path resolveDemoClassesDir() {
    Path fromModule = Path.of("../rowguard-demo/target/classes").toAbsolutePath().normalize();
    if (Files.isDirectory(fromModule)) {
      return fromModule;
    }
    return Path.of("rowguard-demo/target/classes").toAbsolutePath().normalize();
  }

  private static void packageDirectoryAsJar(Path sourceDir, Path targetJar) throws IOException {
    try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(targetJar));
        var stream = Files.walk(sourceDir)) {
      List<Path> files = stream.filter(Files::isRegularFile).toList();
      for (Path file : files) {
        String entryName = sourceDir.relativize(file).toString().replace('\\', '/');
        out.putNextEntry(new JarEntry(entryName));
        Files.copy(file, out);
        out.closeEntry();
      }
    }
  }
}
