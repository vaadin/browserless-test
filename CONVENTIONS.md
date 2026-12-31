# Conventions

The canonical list of checkable conventions for this repository. Read it in
full when authoring or reviewing code. The design-level reasoning behind
several of these rules lives in `guidelines/` — see
[`guidelines/overview.md`](guidelines/overview.md).

## Vaadin Version Coupling

One Browserless Test version targets exactly one Vaadin version — the branch's
`flow.version` / `flow-components.version` in the root `pom.xml`, mapped per branch in
[`guidelines/flow-version.md`](guidelines/flow-version.md). Do not write code
that keeps working against an older release. No reflective fallbacks, no
`Class.forName` probes, no "if this method exists" branches, no deprecation
cycles for the sake of an older Flow or an older component.

When what a tester needs is not exposed, add it upstream first and use it
directly here. That is the preferred fix, not a workaround built on reflection.
Upstream is `vaadin/flow` for core server-side API and `vaadin/flow-components`
for the component being wrapped — the component is frequently the right place.
Everything lands in the same release train, so there is no window in which the
hook is missing.

When you touch code that still branches on a version, delete the branch instead
of extending it.

Reflection into Flow or component internals is a last resort, and it needs a
comment saying which upstream API is missing and where it belongs.
`ComponentTester` has `getField(...)` / `getMethod(...)` helpers for the cases
that are already there; do not add new ones without first checking whether the
state can be exposed properly instead.

See [`guidelines/flow-version.md`](guidelines/flow-version.md).

## Simulating the Browser

A tester interaction has to be indistinguishable from the real one: every event
an application observes must report `isFromClient() == true`. Never drive a
component through its plain server-side setter from a tester — use the shared
`ComponentTester` helpers (`setValueAsUser`, `setPropertyAsUser`,
`clearAsUser`, `clickClearButtonAsUser`).

This covers every state change a user can cause, not only field values:
selection, sorting, tab switching, expanding, opening and closing. Use the
path the component's own client listener takes (`selectFromClient(…)`, an
overload with a `userOriginated` flag, `setPropertyAsUser`, `fireDomEvent`);
when none is reachable on a Vaadin component, add it upstream instead of
calling the public setter. Only a field the framework cannot reach the client
path of, such as an application's own `HasValue`, falls back to `setValue`
(`canSetValueAsUser`).

One gesture fires the same events as in the browser — the same ones, the same
number, in the same order. Do not compose a gesture from several server-side
calls that each fire their own programmatic event.

A gesture aimed at a part of a component — an item, a row, a tab, a menu
item, a column header — is refused only when the user could not perform it.
When the part exists but is hidden or disabled, throw `IllegalStateException`
naming the part. When the argument names no part at all (no such item or
column), throw `IllegalArgumentException`. Otherwise perform the gesture and
let the component and the application react; do not refuse it because the
tester predicts it will have no effect.

A public tester method is a user action. Setup only the application can do,
such as opening an overlay, stays in the test, calling the component's API.
Where neighbouring tester code breaks these rules, follow the rules; removing
a public tester method is still a Public API change.

Call `ensureComponentIsUsable()` first in every tester method that changes
state. A value change that claims to come from the client is silently dropped
on a read-only field, so without the check the call quietly does nothing
instead of throwing.

Commit whatever the browser would commit. A value outside `min` / `max`, off
the `step` scale, or the empty value on a required field is set and leaves the
field invalid — that is the state a validation test needs to reach. Assert it
with `isValid()` rather than refusing the value at set time.

Refuse a value only when the real control physically cannot produce it: a
slider clamps to its range and snaps to its step, so `RangeInputTester` and
`NumberSliderTester` do reject out-of-range and off-step values, and a text
input truncates at `maxLength` and filters the keystrokes `allowedCharPattern`
does not match, so `TextFieldTester` and `TextAreaTester` reject a value that
breaks either one. `minLength`, `pattern` and required are validation-only and
keep committing an invalid value. Structural refusals stay too, such as `null`
on a field whose empty value is not `null`.

Usability describes the whole component. Override `isUsable()` /
`notUsableReasons()` only for state that blocks every interaction; state that
blocks one action or part (a disabled item, a disabled submit) is checked in
that action's method and throws `IllegalStateException` naming the reason.

Read-only state counts towards usability. `isUsable()` is enabled + attached +
effectively visible + not inert + not read-only, and effective visibility walks
the parent chain — a component inside a hidden parent is not usable.

See [`guidelines/testers.md`](guidelines/testers.md).

## Naming

Every method name contains a verb that says what the method does. A name that
is only a noun or a category — `header(…)`, `names(…)`, `report(…)` — leaves
the reader to open the method; `writeHeader(…)`, `collectNames(…)`,
`warnAboutMissingFiles(…)` say what happens. This holds for the mocks and the
internal helpers as much as for tester API.

Three families take their names from elsewhere and keep them:

- a tester's read-only accessor uses the component's own vocabulary
  (`getText()`, `size()`);
- a fluent chain reads as one sentence — query and locator filters and
  terminals (`withText(…)`, `withoutTheme(…)`, `all()`, `first()`,
  `single()`, `component()`), builder and extension options
  (`withFeatureFlags(…)`, `withApplicationProperty(…)`) and modifier toggles
  (`MetaKeys.ctrl()`);
- a static factory follows the Java naming for factories: `new…` for a new
  instance (`newUser()`, `newWindow()`), `of(…)`, `from(…)`, `for…(…)`,
  `builder()`, `empty()`.

New methods in these families follow the existing ones rather than adding a
verb. Existing names outside them are not renamed just for this rule; a
rename of published API follows the Public API section.

Name a type after what it is, not after what the code around it does with it.

Name a boolean property after its positive state — `isEnabled()`, not
`isDisabled()` — so that a negated check never reads as a double negative.
This wins over the component's vocabulary: a field tester exposes `isValid()`
even though the component's own accessor is `isInvalid()`.

Do not expose two names for the same value — a record component and a `get…`
method beside it returning the same thing is one accessor too many.

A second way to do what an existing method already does is an overload of that
method, not a new name. An overload is found by everyone who already calls the
method, while a separate name has to be discovered on its own. Spell out the
difference between the overloads in the Javadoc of both.

See [`guidelines/design.md`](guidelines/design.md).

## Tester API

One tester per component, named `<Component>Tester`, in the same package as the
component it wraps (`com.vaadin.flow.component.<component>`), annotated with
`@Tests(<Component>.class)` — or `@Tests(fqn = "…")` for a generic or
multi-target tester, where a class literal would be raw or would need more than
one entry.

Name a tester method after the user action, not after the component's setter:
`click()`, `selectItem(...)`, `clickClearButton()`, `expand(...)`. A method
that only reads state keeps the component's own name (`getText()`,
`isOpened()`).

Keep helper methods for tester authors `protected`, not `public`. Every public
method of a tester is delegated onto the generated locator, so a public helper
becomes public API of the locator API too.

A tester whose component implements `HasClearButton` must declare a public
`clickClearButton()`. `LocatorProcessor` fails the build otherwise.

Resolution of `test(component)` happens by classpath scan of `@Tests`, but the
*typed* overload does not: add a `test(<Component>)` method to `TesterWrappers`
— or to `CommercialTesterWrappers` when the component lives in the Charts,
Dashboard or GridPro package — so a test gets the specific tester type without
a cast.

Do not hand-write a `*Locator` class for a built-in tester — the annotation
processor generates it. Hand-written locators are for application-level
composites (`Locator<C, SELF>` subclasses).

See [`guidelines/design.md`](guidelines/design.md) and
[`guidelines/locators.md`](guidelines/locators.md).

## Mocked Environment

Keep the mocks behaving like the real thing they stand in for, including the
failure modes. `MockRequest.changeSessionId()` throws `IllegalStateException`
without a valid session because a servlet container does; do not simplify a
mock into always succeeding.

Do not add an `UnsupportedOperationException` stub to a mock and leave it. If a
test needs the method, implement it the way the container behaves.

Go through the Vaadin extension points rather than around them — fire service
and session lifecycle events through the `VaadinService` event bus, and forward
`Instantiator` calls to the real instantiator instead of reimplementing them.

This repository is written in Java; do not add Kotlin sources.

See [`guidelines/architecture.md`](guidelines/architecture.md).

## Public API

`shared`, `junit6`, `spring` and `quarkus` are published artifacts, so their
public and protected members are API that applications compile against. The
`locator-processor` options are an internal contract and can be broken freely.

The framework tests Flow and the components; it does not extend their API. Do
not add a helper that duplicates what Flow or the component already offers —
call the Flow method instead. A helper the framework does
need takes the component as a parameter.

Prefer an existing precedent over a new shape. There is already a pattern for
value testers, for selection testers, for the context hierarchy
(`BrowserlessApplicationContext` → `BrowserlessUserContext` →
`BrowserlessUIContext`) and for the DSL mixin interfaces (`TesterWrappers`,
`Locators`) — match it rather than inventing a new one.

Breaking the framework's own API is allowed between minors, but it is never
silent: mark the commit and PR title with `!`, and say in the description which
calls stop compiling and what to write instead. Prefer adding the new name and
deprecating the old one with a `@deprecated` pointer to the replacement when
that costs little.

This is about the API *this* framework publishes. It does not soften the Flow
rule above — against Flow there is nothing to keep compatible.

## Javadoc

Do not add `@since` tags. They are reconciled against the release history in a
separate pass before a release — see the `Update @since tags` workflow.

Javadoc on a tester method explains what the *user action* is, what it leaves
the component in, and when it throws. `@throws IllegalStateException` when the
method calls `ensureComponentIsUsable()` is part of the contract, not a
detail.

Javadoc describes the code today, not what changed. Change history belongs in
commit messages.

In a tester, spell cross-package `@link` and `@throws` targets out in full:
`locator-processor` copies the Javadoc into the generated `*Locator`, which has
no imports. Every module builds clean under doclint, warnings included, so every
published member needs a description, its `@param`s and its `@return` — a class
that would otherwise get an undocumented default constructor declares an
explicit one.

See [`guidelines/documenting.md`](guidelines/documenting.md).

## Testing

Write the tests that should pass first. If they expose problems in the
implementation, fix the implementation — do not rewrite the tests to match a
broken implementation.

Analyze why a test fails, code does not compile, or a build breaks, before
changing anything. Do not start rewriting code.

A new or changed value tester implements the shared contracts that apply —
`ClearContract`, `ClearButtonContract`, `CommitsEmptyValueContract`. The
compiler asks for the hooks.

Tests for code in `shared` go in `junit6`, next to the component package they
cover (`junit6/src/test/java/com/vaadin/flow/component/<component>/`), because
`BrowserlessTest` and the extensions live in `junit6`. Views and fixtures the
tests navigate to go under `com/example/`.

Keep the test count minimal — add only the essential cases. Assert concrete
outputs, not just "not null".

Assert that an interaction reached the application as a user action
(`isFromClient() == true`) and that it is refused on a component that is not
usable. Those two are the cases a tester regresses on silently. Record every
event the gesture fires and assert the whole list, not only the last event,
so an extra programmatic event fired along the way fails the test.

Add a test to the existing test class for the component under change rather
than creating a near-duplicate class.

See [`guidelines/testing.md`](guidelines/testing.md).

## Code Style

Run `mvn spotless:apply` before every commit. The `Format Check` CI job fails
on unformatted code and the changes it needs are suggested on the pull request.

No wildcard imports — Spotless rejects them.

Names and comments describe how the code works and why, not what changed from
a previous version.

Use Java text blocks for multi-line strings instead of string concatenation.

## Commit & PR Hygiene

Commit subjects follow Conventional Commits: `<type>: <summary>` or
`<type>(<scope>): <summary>`, under 72 characters, imperative verb, with `!`
before the colon for a breaking change. Types in use here: `feat`, `fix`,
`refactor`, `docs`, `test`, `chore`, `ci`.

Branch names follow the type too — `feat/…`, `fix/…`, `docs/…`, `chore/…`.

Do not sign commits for the tool that wrote them: no `Co-Authored-By` trailer
and no generated-with footer. This repository squash-merges, so those trailers
would end up on `main`.

A pull request description uses the sections this repository already uses, in
this order, omitting the ones that do not apply:

- `## Summary` — what was wrong or missing and what now happens, in plain
  words, no class names
- `## What changed` — one bullet per behavior, identifiers in backticks;
  breaking changes first and spelled out
- `## Use case` — a short realistic snippet, when the change adds API
- `## API Changes` — the public/protected delta, for a change that has one
- `## Test summary` — what each test pins down and why it matters

Keep the description readable as a commit message — that is what it becomes
on `main`. Write each paragraph and each bullet as one line; do not wrap lines
by hand. GitHub renders every newline in a description as a line break, so
wrapped text looks broken on the pull request page, while `git log` and
terminals wrap long lines on their own.
