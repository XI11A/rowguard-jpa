package io.github.xi11a.rowguard.mapping;

import io.github.classgraph.ClassGraph;
import io.github.classgraph.ClassInfo;
import io.github.classgraph.ScanResult;
import jakarta.persistence.Converter;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.MappedSuperclass;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Discovers JPA-managed classes ({@code @Entity}, {@code @MappedSuperclass}, {@code @Embeddable},
 * and {@code @Converter}) from directories, JAR files, or classpath packages using ClassGraph.
 */
public final class EntityScanner {

  private static final Logger log = LoggerFactory.getLogger(EntityScanner.class);

  private static final List<String> JPA_ANNOTATIONS =
      List.of(
          Entity.class.getName(),
          MappedSuperclass.class.getName(),
          Embeddable.class.getName(),
          Converter.class.getName());

  /**
   * Result of scanning classpath locations, holding loaded classes and the {@link ClassLoader}
   * created for them (if any).
   *
   * @param classes discovered JPA-managed classes sorted by class name
   * @param classLoader class loader owning the scanned entries, or {@code null} if using context
   */
  public record ScannedClasses(List<Class<?>> classes, URLClassLoader classLoader)
      implements AutoCloseable {

    /** Defensively copies {@code classes}. */
    public ScannedClasses {
      classes = classes == null ? List.of() : List.copyOf(classes);
    }

    @Override
    public void close() throws IOException {
      if (classLoader != null) {
        classLoader.close();
      }
    }
  }

  /**
   * Scans the given directories and/or JAR files for JPA-annotated classes.
   *
   * @param classPaths directories or JAR paths to scan for entities (required, non-empty)
   * @param extraClasspath additional directories or JARs needed to resolve entity dependencies
   * @return discovered classes wrapped with the {@link URLClassLoader} used to load them
   */
  public ScannedClasses scanPaths(List<Path> classPaths, List<Path> extraClasspath) {
    Objects.requireNonNull(classPaths, "classPaths must not be null");
    if (classPaths.isEmpty()) {
      throw new IllegalArgumentException("At least one class path must be provided");
    }
    List<Path> normalizedTargets = normalizeAndValidate(classPaths);
    List<Path> normalizedExtras =
        extraClasspath == null ? List.of() : normalizeAndValidate(extraClasspath);

    Set<Path> allEntries = new LinkedHashSet<>(normalizedTargets);
    allEntries.addAll(normalizedExtras);

    URL[] urls = allEntries.stream().map(EntityScanner::toUrl).toArray(URL[]::new);
    ClassLoader parent = Thread.currentThread().getContextClassLoader();
    if (parent == null) {
      parent = EntityScanner.class.getClassLoader();
    }
    URLClassLoader loader = new URLClassLoader(urls, parent);
    try {
      Set<Path> targetSet = Set.copyOf(normalizedTargets);
      List<String> discoveredNames = new ArrayList<>();
      try (ScanResult scanResult =
          new ClassGraph()
              .enableClassInfo()
              .enableAnnotationInfo()
              .enableClassLoaders(loader)
              .ignoreParentClassLoaders()
              .enableClasspathEntries(List.of(urls))
              .scan()) {
        for (ClassInfo classInfo :
            scanResult.getClassesWithAnyAnnotation(JPA_ANNOTATIONS.toArray(String[]::new))) {
          if (classInfo.getClasspathElementFile() != null) {
            Path origin = classInfo.getClasspathElementFile().toPath().toAbsolutePath().normalize();
            if (targetSet.contains(origin)) {
              discoveredNames.add(classInfo.getName());
            }
          }
        }
      }
      discoveredNames.sort(Comparator.naturalOrder());
      List<Class<?>> loaded = new ArrayList<>(discoveredNames.size());
      for (String name : discoveredNames) {
        loaded.add(loadClass(name, loader));
      }
      log.debug("Discovered {} JPA-managed classes across {}", loaded.size(), normalizedTargets);
      return new ScannedClasses(loaded, loader);
    } catch (RuntimeException e) {
      try {
        loader.close();
      } catch (IOException suppressed) {
        e.addSuppressed(suppressed);
      }
      throw e;
    }
  }

  /**
   * Scans packages on the current runtime classpath for JPA-annotated classes.
   *
   * @param basePackages package names to scan (for example {@code "demo.hr"})
   * @return discovered JPA-managed classes sorted by class name
   */
  public List<Class<?>> scanPackages(String... basePackages) {
    Objects.requireNonNull(basePackages, "basePackages must not be null");
    if (basePackages.length == 0) {
      throw new IllegalArgumentException("At least one base package must be provided");
    }
    ClassLoader cl = Thread.currentThread().getContextClassLoader();
    if (cl == null) {
      cl = EntityScanner.class.getClassLoader();
    }
    List<String> discoveredNames = new ArrayList<>();
    try (ScanResult scanResult =
        new ClassGraph()
            .enableClassInfo()
            .enableAnnotationInfo()
            .enableClasspath()
            .acceptPackages(basePackages)
            .scan()) {
      for (ClassInfo classInfo :
          scanResult.getClassesWithAnyAnnotation(JPA_ANNOTATIONS.toArray(String[]::new))) {
        discoveredNames.add(classInfo.getName());
      }
    }
    discoveredNames.sort(Comparator.naturalOrder());
    List<Class<?>> loaded = new ArrayList<>(discoveredNames.size());
    for (String name : discoveredNames) {
      loaded.add(loadClass(name, cl));
    }
    return List.copyOf(loaded);
  }

  private static List<Path> normalizeAndValidate(List<Path> paths) {
    List<Path> result = new ArrayList<>(paths.size());
    for (Path path : paths) {
      Objects.requireNonNull(path, "classpath entry must not be null");
      Path normalized = path.toAbsolutePath().normalize();
      if (!Files.exists(normalized)) {
        throw new IllegalArgumentException("Class path does not exist: " + normalized);
      }
      result.add(normalized);
    }
    return result;
  }

  private static URL toUrl(Path path) {
    try {
      return path.toUri().toURL();
    } catch (MalformedURLException e) {
      throw new IllegalArgumentException("Invalid classpath entry: " + path, e);
    }
  }

  private static Class<?> loadClass(String className, ClassLoader loader) {
    try {
      return Class.forName(className, false, loader);
    } catch (ClassNotFoundException | LinkageError e) {
      throw new IllegalStateException("Failed to load JPA class: " + className, e);
    }
  }
}
