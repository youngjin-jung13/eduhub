package com.example.eduhub;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * NFR-07: 도메인 의존 방향과 계층 규칙을 검사한다.
 *
 * <p>서비스가 course.api.dto를 반환하는 현재 패턴(Q8 미결)은 위반으로 잡지 않는다.
 */
@AnalyzeClasses(
    packages = "com.example.eduhub",
    importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

  /** 의존 방향은 enrollment → course 한쪽뿐이다. 남은 자리는 SessionSeatCounter 포트로 역전한다. */
  @ArchTest
  static final ArchRule courseMustNotDependOnEnrollment =
      noClasses()
          .that()
          .resideInAPackage("..course..")
          .should()
          .dependOnClassesThat()
          .resideInAPackage("..enrollment..");

  /** enrollment는 course를 service를 통해서만 쓴다. enrollment 클래스가 아직 없으므로 빈 결과를 허용한다 (FR-04부터 실제로 검사됨). */
  @ArchTest
  static final ArchRule enrollmentMustNotUseCourseRepository =
      noClasses()
          .that()
          .resideInAPackage("..enrollment..")
          .should()
          .dependOnClassesThat()
          .resideInAPackage("..course.repository..")
          .allowEmptyShould(true);

  /** Controller → Service → Repository. api 계층은 repository를 직접 쓰지 않는다. */
  @ArchTest
  static final ArchRule apiMustNotDependOnRepository =
      noClasses()
          .that()
          .resideInAPackage("..api..")
          .should()
          .dependOnClassesThat()
          .resideInAPackage("..repository..");
}
