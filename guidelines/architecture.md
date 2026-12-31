# Architecture

How the pieces of the mocked environment fit together, and what to keep in mind
when touching them.

## The mocked Vaadin environment

There is no servlet container and no browser. `MockVaadin.setup(routes,
uiFactory, lookupServices)` builds the objects Flow expects and installs them
as thread-locals:

- `MockVaadinServlet` / `MockService` — a `VaadinServletService` that resolves
  routes from a `Routes` instance instead of from a real deployment. Object
  creation is *not* mocked: the service uses whatever `Instantiator` the
  environment's `Lookup` provides, seeded by `BrowserlessLookupInitializer` and
  by the Spring and Quarkus lookup initializers, which is how views and beans
  still come from the real container.
  (`MockInstantiator` is deprecated and scheduled for removal — it forwards
  every call to that same instantiator and mocks nothing. Do not build on it.)
- `MockHttpSession` + `MockRequest` / `MockResponse` — the servlet API surface
  a `VaadinSession` needs. IDs come from a sequential counter, so test output
  stays readable.
- `MockedUI` — the `UI` instance. The UI factory *must* return a fresh
  instance per test, or a test inherits the previous test's state.
- Strong references to the session, UI, request and response are held in
  thread-locals, because Flow itself only soft-references them and they would
  otherwise be collected mid-test.

`Routes` is populated by `RouteDiscovery`, which classpath-scans the packages
named by `@ViewPackages` (a full scan when the annotation is absent — slow,
so tests should always narrow it).

The Spring and Quarkus modules do not reimplement any of this: they subclass
the mocks (`MockSpringServlet` / `MockSpringServletService`,
`MockQuarkusServlet` / `MockQuarkusServletService`) so views and beans come
from the real container.

**Keep the mocks faithful, including the failure modes.** A mock that always
succeeds is worse than no mock, because the application code it exercises is
the code that handles the failure. `MockRequest.changeSessionId()` throws
`IllegalStateException` without a valid session because a servlet container
does. Go through the Vaadin extension points rather than around them: fire
service and session lifecycle events through the `VaadinService` event bus, and
forward `Instantiator` calls to the real instantiator instead of
reimplementing them.

## Round trips

The browser is what normally makes Flow flush the state tree, run
`UI.access()` tasks and deliver `beforeClientResponse` callbacks. Browserless
Test does it explicitly:

- `MockVaadin.clientRoundtrip()` runs the pending UI queue and the
  `beforeClientResponse` callbacks, i.e. everything a real client response
  would trigger.
- `MockVaadin.runUIQueue()` runs just the queued `UI.access()` tasks, and can
  propagate an exception to the `ErrorHandler` when a test wants to assert on
  it.
- `ComponentTester#roundTrip()` (protected) is the tester-level entry point;
  `roundTrip()` on the test base class and `window.roundTrip()` are the
  test-level ones. All of them build on `MockVaadin.clientRoundtrip()`, so
  they run the `UI.access()` queue and remove closed dialogs too, and then
  also collect the state tree changes and send the pending JavaScript through
  `JavaScriptDispatcher`. Tester actions that end in `roundTrip()` do the same. They call
  `clientRoundtrip()` directly, not through the `TestingLifecycleHook`.
- `JavaScriptDispatcher.dispatch(ui)` runs the `beforeClientResponse`
  callbacks and then takes the UI's whole pending JavaScript queue, the way a
  response would send it, and offers each invocation to the handlers: the
  focus simulation, the configured `JavaScriptHandler`s, the upload testers
  and every active `ExecutedJavaScript` capture. It is the only code that takes
  the queue. Round trips, component lookups, the end of tester interactions,
  UI creation and the end of `navigate()` and `reload()` call it. It fails if
  something else, such as a test, took the queue since its previous run.
- `TestingLifecycleHook.awaitBeforeLookup` calls the round trip before a
  component lookup by default, so a query already sees the state a real client
  response would have produced.

A tester that pushes a change through the client path (`setPropertyAsUser`)
must round-trip for the derived event to fire — see [Testers](testers.md).

## Component tree queries

`ComponentQuery<T>` walks the tree from a root (the current view, a parent
layout, or any component) and filters by type, id, test id, class name,
attribute, text, label, value, theme or an arbitrary predicate. Traversal goes
through `ComponentUtil.getAllChildren`, so slotted and virtual children are
found too — a Dialog's content, a Grid's header, footer and editor components,
a Card's slots.

`ElementConditions` holds the element-level predicates the query builds on.
`Locator` (the internal one, not the public locator API) and
`DepthFirstTreeIterator` do the walking; `PrettyPrintTree` renders the tree for
`TreeOnFailureExtension`.

## Tester resolution

`TesterRegistry` maps component class → tester class. It is seeded at class
load with the built-in testers and extended by `registerPackages(…)` from
`@ComponentTesterPackages`, using ClassGraph to find `@Tests`-annotated
`ComponentTester` subclasses. Each package is scanned at most once per JVM.

Resolution walks the component's superclass chain and returns the most specific
tester registered, so a custom tester for a component subclass wins over the
built-in one. `test(component)` goes through this; the typed `test(…)`
overloads in `TesterWrappers` only pin the *return* type, and still prefer a
more specific registered tester at runtime.

## The context hierarchy

For multi-user and multi-window tests the environment is layered to mirror
Vaadin's own:

| Context                         | Maps to                       |
| ------------------------------- | ----------------------------- |
| `BrowserlessApplicationContext` | shared `VaadinServletService` |
| `BrowserlessUserContext`        | one `VaadinSession`           |
| `BrowserlessUIContext`          | one `UI`                      |

Every DSL call on a `BrowserlessUIContext` calls `activate()` first, which
switches the Vaadin thread-locals to that window and, on a user switch, saves
the outgoing user's security context and restores the incoming user's
snapshot. That is why tests can interleave `w1.…` and `w2.…` freely.

The application context hands the session lock over on every user switch
(`BrowserlessApplicationContext.holdSessionLock`): only the active window's
session is locked, so cross-session access without `UI.access()` fails as in a
running application, and releasing the outgoing lock runs its queued
`UI.access()` commands. The deprecated `withSessionLockIsolation(false)` opts
out, keeping every session locked by the test thread for its whole lifetime.
Anything that creates, closes or destroys a user's UI or session has to take
that user's lock through the same method first.

Two properties to preserve when touching this code: the contexts are
**thread-affine** (created, used and closed on one thread, with the active
context in a `ThreadLocal`), and closing the application context closes users
and windows in order, fires destroy listeners and clears both Vaadin and
security thread-locals.

The single-user `BrowserlessTest` base class and the JUnit extensions are a
thinner path over the same mocks — a change to session or UI setup has to hold
for both.

## Signals

Signal effects and shared-signal confirmations are not dispatched to a
background pool in a browserless test. `TestSignalEnvironment` replaces the
`SignalEnvironment` effect dispatcher with one that queues tasks, and
`runPendingSignalsTasks()` drains the queue on the test thread — releasing the
`VaadinSession` lock while it does, so a background thread can take it. Every
round trip (`MockVaadin.clientRoundtrip()`) also runs the tasks that are
already queued, each in its own hold of the session lock: while the lock is
held, signal reads go through a snapshot that is only refreshed when the lock
is released, so an effect run inside the test's own hold would see stale
values.

The consequence worth knowing when writing or reviewing signal code: a write to
a shared signal is applied optimistically and visible through `peek()` at once,
but the `SignalOperation` it returns completes only when the queued
confirmation runs. Blocking on the operation without draining the queue always
times out, because the confirmation task needs the thread that is blocked.

Unregistering the environment at teardown runs whatever is still queued. A
shared signal can outlive the test, and a confirmation dropped with the queue
would leave its write unconfirmed for good, so that every later conditional
update of that signal is rejected and retried forever. Teardown runs the queue
before closing the UIs and again, through `unregister()`, after closing them,
so that tasks queued by detach and destroy listeners stay on the test thread
instead of reaching the next `SignalEnvironment`.

## Client-side behavior that has no client

Some things the browser does have to be modeled explicitly, and the model is
the framework's contract with its users:

- **`isFromClient()`** — the whole point of the tester layer; see
  [Testers](testers.md).
- **External navigation** — `Page.setLocation()`, `Page.open()` and
  `Page.openUnsafe()` are captured
  on the window's mock `Page` and asserted with `getExternalNavigationURL()` /
  `getOpenedWindows()` instead of leaving the test.
- **Shortcuts** — `Shortcuts` fires the key events a shortcut listens for,
  including modifiers, and then round-trips.
- **Modality and inertness** — `setModal(…)` generates the client-side change,
  and an inert node is not usable, so a test can assert that a dialog blocks
  the view behind it.
- **Client-side component logic** — some web components change their own
  state and send it back to the server, such as an accordion opening the panel
  at its `opened` index. Each time the simulated client gets a response,
  `JavaScriptDispatcher` asks every `ComponentSupport` to apply it to every
  attached component (`applyResponse`), and the update is sent as a client
  update, so its events report `isFromClient() == true`. An update the server
  would drop, for a disabled or inert element, is skipped.
