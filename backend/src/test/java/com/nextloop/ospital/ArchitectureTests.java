package com.nextloop.ospital;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(
    packages = "com.nextloop.ospital",
    importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTests {
  /** Only adapters may use vendor SDKs; domain and api code stays free of them. */
  @ArchTest
  static final ArchRule noAwsSdkOutsideAdapters =
      noClasses()
          .that()
          .resideOutsideOfPackage("..adapter..")
          .should()
          .dependOnClassesThat()
          .resideInAPackage("software.amazon.awssdk..");

  @ArchTest
  static final ArchRule noFieldInjection =
      noClasses()
          .should()
          .dependOnClassesThat()
          .haveFullyQualifiedName("org.springframework.beans.factory.annotation.Autowired");

  /** Inside a module: web calls service, service calls persistence, never the other way. */
  @ArchTest
  static final ArchRule moduleLayers =
      layeredArchitecture()
          .consideringOnlyDependenciesInLayers()
          .layer("Web")
          .definedBy("..internal.web..")
          .layer("Service")
          .definedBy("..internal.service..")
          .layer("Persistence")
          .definedBy("..internal.persistence..")
          .whereLayer("Web")
          .mayNotBeAccessedByAnyLayer()
          .whereLayer("Service")
          .mayOnlyBeAccessedByLayers("Web")
          .whereLayer("Persistence")
          .mayOnlyBeAccessedByLayers("Service", "Web");
}
