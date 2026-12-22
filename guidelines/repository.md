# Repository

## Technology stack

- **Java 21+**, **Maven** (multi-module, parent `com.vaadin:vaadin-parent`).
- **Flow and Flow Components** (Vaadin 25) as `provided` dependencies, one
  fixed version per branch — see [Flow Version](flow-version.md).
- **JUnit 6 (Jupiter)** for the published test API and for this repository's
  own tests.
- **ClassGraph** for classpath scanning (routes, testers).
- **Spotless** with the Eclipse formatter for style; no checkstyle.
- **maven-javadoc-plugin** for Javadoc in every module. It fails the build on
  any warning it reports: a link that does not resolve or a missing comment,
  for example.

## Module structure

| Module              | Artifact                               | Contents                                                                                     |
| ------------------- | -------------------------------------- | -------------------------------------------------------------------------------------------- |
| `shared`            | `browserless-test-shared`              | The framework: mocked Vaadin environment, 57 component testers, `ComponentQuery`, locators, the multi-user/multi-window contexts. |
| `junit6`            | `browserless-test-junit6`              | JUnit 6 integration (`BrowserlessTest`, `BrowserlessExtension`, `BrowserlessClassExtension`, `TreeOnFailureExtension`) — and most of this repository's tests. |
| `spring`            | `browserless-test-spring`              | Spring / Spring Boot integration, `SpringBrowserlessTest`, Spring Security support.           |
| `quarkus`           | `browserless-test-quarkus`             | Quarkus integration, `QuarkusBrowserlessTest`, CDI and Quarkus Security support.               |
| `junit6-cdi-tests`  | —                                      | CDI integration tests only, kept separate so Weld stays off the other modules' classpath.      |
| `locator-processor` | `browserless-test-locator-processor`   | Internal annotation processor that generates the `*Locator` classes and the `findXxx()` entry points. Not published for end users. |
| `bom`               | `browserless-test-bom`                 | Bill of materials.                                                                             |

Dependency direction is `spring`/`quarkus` → `junit6` → `shared`, with
`locator-processor` wired in as an `annotationProcessorPaths` entry of the
modules that declare testers.

## Where things live

- **A tester** lives in the package of the component it wraps:
  `shared/src/main/java/com/vaadin/flow/component/<component>/<Component>Tester.java`.
  That is deliberate — the tester reads as part of the component's own testing
  surface, and the generated locator is emitted as its sibling.
- **The HTML component testers** (`com.vaadin.flow.component.html`) live in
  `vaadin/flow`, in `flow-html-components-browserless`, together with their
  locators and their tests. That module depends on `shared`; nothing here
  depends on it, so this repository has no typed `test(…)` or `findXxx()` for
  HTML components; the latter are in Flow's generated `HtmlLocators`.
  `TesterRegistry` finds the testers when an application has
  the artifact on its classpath.
- **Framework classes** live in `com.vaadin.browserless` in `shared`:
  `ComponentTester`, `ComponentQuery`, `TesterWrappers`,
  `BrowserlessApplicationContext` / `…UserContext` / `…UIContext`,
  `TestSignalEnvironment`.
- **Locator plumbing** lives in `com.vaadin.browserless.locator`:
  `Locator`, `Locators`, `CommercialLocators` and the `Has*Filter` mixins. The
  `*Locator` classes themselves are generated into
  `target/generated-sources/annotations`.
- **The mocks** live in `com.vaadin.browserless.mocks` (Java):
  `MockService`, `MockVaadinServlet`, `MockRequest`, `MockResponse`,
  `MockHttpSession`, `MockedUI`.
- **Internal helpers** live in `com.vaadin.browserless.internal` (Java):
  `MockVaadin`, `Routes`, `RouteDiscovery`, `TesterRegistry`,
  `BrowserlessDSL`, `Locator`, `PrettyPrintTree`, `Shortcuts`.
- **No package access from `junit6` to `shared`.** `junit6` declares classes
  in `com.vaadin.browserless` too, but uses only public members of `shared`.
  Quarkus can load `shared` and `junit6` with different class loaders, and a
  package-private call between two class loaders fails with
  `IllegalAccessError` — so does a `protected` call that relies on package
  access rather than on subclassing. A helper `junit6` needs goes in
  `internal`; a member of a class in `com.vaadin.browserless` that must stay
  out of the API is reached through `BrowserlessInternals`.
- **Tests** live in `junit6/src/test/java`, mirroring the package of the code
  they cover. See [Testing](testing.md).

## Build

The commands live in [`CLAUDE.md`](../CLAUDE.md); what is worth knowing beyond
them is how the modules interact.

The `locator-processor` module has to be installed before `shared` compiles,
which `mvn install` at the root handles. When you build `shared` alone, include
`-am` so the processor is built too.

CI (`.github/workflows/validation.yml`) runs `spotless:apply` and fails if it
changes anything, then `mvn clean install -DskipTests -Djavadocs`, then
`mvn test`, and publishes the surefire reports. When the build fails on Javadoc,
`.github/scripts/javadocErrorsToJUnit.py` turns each Javadoc problem
into an annotation on the PR diff and a failed test in the published results.
`formatter-suggestions.yml` posts the formatting changes as review suggestions
on the pull request, also for forks.

`.github/workflows/code-review.yml` reviews pull requests against `main` with
the shared `vaadin/github-actions/code-review` action when they are opened or
marked ready for review, skipping drafts, `chore:` pull requests and forks.
Commenting `/code-review` or requesting a review from `vaadin-review-bot`
triggers a review on demand; on fork pull requests and pull requests against
maintenance branches only the comment does.
Every trigger needs write access to the repository from whoever caused it.

## Code style

Formatting is applied by `mvn spotless:apply` and validated by
`mvn spotless:check`: the Eclipse formatter profile in
`eclipse/VaadinJavaConventions.xml`, the import order in
`eclipse/flow.importorder`, the Apache 2 license header in
`eclipse/apache2-license-header.txt`, no wildcard imports, and a trailing
newline.

## Blast radius

The interesting changes in this repository are rarely local.

- `ComponentTester` is the base class of every tester and the source of every
  delegated method on the generated locators. A change to a `protected` helper
  there can change behavior in every tester at once — which is usually the
  point, and always worth a full `mvn test`.
- `LocatorProcessor` output is compiled as part of the build, so a processor
  change can break compilation of modules that have no processor code in them.
  `GeneratedAggregatorsTest` and `LocatorApiTest` are the first places to look.
- The mocked environment (`MockVaadin`, `MockService`, `MockRequest`) stands in
  for the servlet container for every test in every module, including the
  Spring and Quarkus ones. Changes there need the whole test suite, not just
  `junit6`.
- The Spring and Quarkus modules subclass the mocks
  (`MockSpringServlet` and friends), so a constructor or protected-method
  change in `shared` can break them without touching their sources.
