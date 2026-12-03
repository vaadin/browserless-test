# Contributing

Thanks for contributing to Vaadin Browserless Test! This page is the entry
point: what to run, what the conventions are, and where the detailed
guidelines live.

## Where things are written down

- [`CONVENTIONS.md`](CONVENTIONS.md) — the canonical list of checkable
  conventions. Read it in full before opening a pull request.
- [`guidelines/`](guidelines/overview.md) — the reasoning behind the
  conventions, one chapter per topic. The two that apply to almost every
  change are [Flow Version](guidelines/flow-version.md) and
  [Testers](guidelines/testers.md).
- [`CLAUDE.md`](CLAUDE.md) — repository overview and the build, test and
  format commands, for both people and coding agents.

## Building and testing

```bash
mvn clean install   # build everything and run the tests
mvn spotless:apply  # before every commit
```

[`CLAUDE.md`](CLAUDE.md) has the rest — building one module, running a single
test class or method, and the Javadoc profile CI uses. Most tests live in the
`junit6` module rather than next to the code they cover, see
[Testing](guidelines/testing.md).

## One Vaadin version per branch

A Browserless Test version targets exactly one Vaadin version — one Flow
version and the components that ship with it. There is no backwards
compatibility with older releases, so when a tester needs something that is not
exposed, the preferred fix is to add it upstream first (often to the component
in `vaadin/flow-components`, sometimes to `vaadin/flow`) and use it directly
here — and code that branches on a version should be deleted rather than
extended. The branch-to-version mapping and the reasoning are in
[Flow Version](guidelines/flow-version.md).

## Commits and pull requests

Commit subjects follow Conventional Commits, branch names follow the commit
type, and a pull request description uses the sections this repository already
uses. The full rules are in the Commit & PR Hygiene section of
[`CONVENTIONS.md`](CONVENTIONS.md#commit--pr-hygiene).

One practical note: run `mvn spotless:apply` before committing. If the
`Format Check` job fails anyway, the formatting changes are posted as review
suggestions you can commit from the pull request page.

Pull requests against `main` are reviewed automatically by Claude when someone
with write access to the repository opens them or marks them ready for review;
drafts, `chore:` pull requests, pull requests from forks and those opened by
`dependabot[bot]` or `vaadin-bot` are skipped. To request a review explicitly —
again after new commits, or on a draft pull request — comment `/code-review` on
the pull request or request a review from `vaadin-review-bot`. This also
requires write access. On a pull request from a fork or against a maintenance
branch such as `25.3`, only the `/code-review` comment works.

## Javadoc `@since` tags

Individual pull requests should **not** add `@since` tags to new public API.

`@since` values are added in a single, separate pass just before a release, once
the target version is known. Adding them per-PR is error-prone: the version a
change actually ships in may differ from what is current on the branch (releases
slip, changes get backported, etc.), so tags added during development are often
wrong by the time the API is published. Deferring them to a pre-release pass
keeps the tags accurate.

## Simulating the browser in testers

A tester interaction has to be indistinguishable from the real one: the events
an application observes must report `isFromClient() == true`. Never drive a
component through its plain server-side setter from a tester — use the shared
`ComponentTester` helpers, and call `ensureComponentIsUsable()` first in any
method that changes state. This covers every user action, including selection,
sorting and tab switching, and one gesture fires the same events, in the same
order, as in a browser.

The helpers, what a `setValue` may refuse, and the steps for adding a tester
are documented in [Testers](guidelines/testers.md).

## Test contracts for value testers

`clear()` and `clickClearButton()` behave the same on every value tester, so
their expectations are asserted once, as `default` methods on shared contract
interfaces that each tester's test class implements. If you add or change a
value tester, implement the ones that apply — the compiler will ask you for the
hooks. Which contract applies when, and what each one asserts, is in
[Testing](guidelines/testing.md).
