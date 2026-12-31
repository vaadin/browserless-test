# Vaadin Browserless Test

[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://www.apache.org/licenses/LICENSE-2.0)

A fast, browser-free UI testing framework for [Vaadin](https://vaadin.com/) 25+ applications.

Browserless Test lets you write unit-style tests for your Vaadin views and
components without launching a browser or a servlet container. Tests run entirely
in-process against a mocked Vaadin environment, giving you millisecond-level
execution times while still exercising real server-side component logic.

It complements [Vaadin TestBench](https://vaadin.com/testbench) (browser-based
end-to-end testing) by covering the fast-feedback layer of the testing pyramid.

## Features

- **70+ built-in component testers** — ready-made wrappers for Grid, Button,
  TextField, ComboBox, Dialog, DatePicker, Upload, Charts, and many more
- **View navigation** — navigate to `@Route`-annotated views with path, query,
  and template parameters
- **Component queries** — find components by type from the current view or any
  parent layout
- **Typed locators** — fluent, compile-time-safe `findButton()` /
  `findTextField()` entry points that combine query filters with tester
  actions
- **Keyboard shortcut simulation** — fire shortcuts with modifier keys
- **Signals / reactive state** — process pending signal tasks in tests,
  including the confirmation of shared-signal writes
- **Round-trip simulation** — flush pending server-side changes
- **Page reload simulation** — simulate a browser refresh (F5): the UI is
  recreated in the same Vaadin session, session-scoped state survives, and
  `@PreserveOnRefresh` views keep their instance and state
- **Focus and blur simulation** — clicks and value changes made through testers
  move focus like a real user would, firing focus and blur listeners in browser
  order; server-side `Focusable.focus()` and `blur()` calls are applied as well
- **JavaScript assertions** — check which JavaScript the server sent to the
  browser, such as `callJsFunction` calls and their arguments, and answer the
  calls whose result the application waits for
- **Component tree debugging** — print the UI tree on test failure with
  `TreeOnFailureExtension`
- **Spring Boot integration** — `SpringBrowserlessTest` base class with full
  Spring context support, including `@WithMockUser` security testing
- **Quarkus integration** — `QuarkusBrowserlessTest` base class with CDI
  injection and `@TestSecurity` support
- **Multi-user / multi-window testing** — drive multiple users and multiple
  browser windows per user against a shared application within a single test;
  Vaadin thread-locals and per-user security context are switched
  automatically as you interact with each window
- **Per-test Vaadin configuration** — apply application properties, feature
  flags, and `Lookup` services to a single test class or method with
  `@BrowserlessTestConfig`, without touching system properties or leaking into
  other tests
- **External navigation capture** — assert URLs triggered by
  `Page.setLocation()`, `Page.open()` and `Page.openUnsafe()` (including `_blank`, named, and
  `_self` / `_parent` / `_top` targets) without leaving the test
- **Custom testers** — create your own `ComponentTester` implementations and
  register them with `@Tests`

## Modules

| Module      | Artifact ID                | Description                                                                       |
|-------------|----------------------------|-----------------------------------------------------------------------------------|
| **shared**  | `browserless-test-shared`  | Core framework: mocked Vaadin environment, component testers, navigation, queries |
| **junit6**  | `browserless-test-junit6`  | JUnit 6 integration: base classes and extensions                                  |
| **spring**  | `browserless-test-spring`  | Spring / Spring Boot integration                                                  |
| **quarkus** | `browserless-test-quarkus` | Quarkus integration                                                               |
| **bom**     | `browserless-test-bom`     | Bill of Materials for dependency management                                       |

## Requirements

- Java 21+
- Vaadin 25.1+
- Maven (the framework is distributed as Maven artifacts)

## Getting Started

### 1. Import the BOM

Add the BOM to your `<dependencyManagement>` section:

```xml
<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>com.vaadin</groupId>
            <artifactId>browserless-test-bom</artifactId>
            <version>${browserless-test.version}</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>
```

### 2. Add the test dependency

**Spring Boot:**

```xml
<dependency>
    <groupId>com.vaadin</groupId>
    <artifactId>browserless-test-spring</artifactId>
    <scope>test</scope>
</dependency>
```

**Quarkus:**

```xml
<dependency>
    <groupId>com.vaadin</groupId>
    <artifactId>browserless-test-quarkus</artifactId>
    <scope>test</scope>
</dependency>
```

**Plain JUnit 6:**

```xml
<dependency>
    <groupId>com.vaadin</groupId>
    <artifactId>browserless-test-junit6</artifactId>
    <scope>test</scope>
</dependency>
```

## Quick Start

### Spring Boot

```java
import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.browserless.ViewPackages;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ContextConfiguration;
import org.junit.jupiter.api.Test;

@ContextConfiguration(classes = TestConfig.class)
@ViewPackages(classes = AdminView.class)
class AdminViewTest extends SpringBrowserlessTest {

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanAccessView() {
        AdminView view = navigate(AdminView.class);
        assertNotNull(view);
    }
}
```

### Quarkus

```java
import com.vaadin.browserless.quarkus.QuarkusBrowserlessTest;
import com.vaadin.browserless.ViewPackages;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.junit.jupiter.api.Test;

@QuarkusTest
@ViewPackages(classes = MainView.class)
class MainViewTest extends QuarkusBrowserlessTest {

    @Test
    @TestSecurity(user = "admin", roles = "ADMIN")
    void accessProtectedView() {
        MainView view = navigate(MainView.class);
        assertNotNull(view);
    }
}
```

### Plain JUnit 6

```java
import com.vaadin.browserless.BrowserlessTest;
import com.vaadin.browserless.ViewPackages;
import com.vaadin.flow.component.button.Button;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

@ViewPackages(classes = CartView.class)
class CartViewTest extends BrowserlessTest {

    @Test
    void addItemToCart() {
        CartView view = navigate(CartView.class);

        // interact with components through testers
        test(view.getAddButton()).click();

        // find components and verify state
        Span cartCount = find(Span.class).withId("cart-count").single();
        assertEquals("1", cartCount.getText());
    }

    @Test
    void queryComponents() {
        navigate(CartView.class);

        // find components by type
        Button btn = find(Button.class).first();
        assertNotNull(btn);
    }
}
```

## Locators API

The Locators API is a typed, fluent layer over `find(Class)` /
`ComponentQuery`. Every built-in component tester has a matching `findXxx()`
entry point that returns a *locator* — an object that exposes both the query
filters *and* that component's tester actions, so you can find and act on a
component in a single chain. Resolution is deferred to the first action and
cached, so a locator can be reused (for example across a `roundTrip()`).

```java
window.findTextField().withId("name").setValue("World");
window.findButton().withText("Save").click();
assertEquals("Saved: World", window.findSpan().withId("echo").getText());
```

### Availability

The typed `findXxx()` / `use(...)` entry points are available out of the box on
every `BrowserlessUIContext` window (`app.newUser().newWindow()`), as used in
the examples here.

The single-user `BrowserlessTest` base class exposes the lower-level
`find(Class)` query API. To get the same typed locators in a plain
`BrowserlessTest`, have your test (or a shared base class) implement
`com.vaadin.browserless.locator.Locators`:

```java
import com.vaadin.browserless.BrowserlessTest;
import com.vaadin.browserless.locator.Locators;

class CartViewTest extends BrowserlessTest implements Locators {

    @Test
    void addItemToCart() {
        navigate(CartView.class);
        findButton().withText("Add to cart").click();
        assertEquals("1", findSpan().withId("cart-count").getText());
    }
}
```

The JUnit 5 extensions (`BrowserlessExtension` / `BrowserlessClassExtension`)
also expose the typed `findXxx()` locator API directly, so you get it for free
when you register the extension explicitly instead of extending the base class:

```java
@ViewPackages(classes = CartView.class)
class CartViewTest {

    @RegisterExtension
    BrowserlessExtension ext = new BrowserlessExtension();

    @Test
    void addItemToCart() {
        ext.navigate(CartView.class);

        ext.findTextField().withId("quantity").setValue("3");
        ext.findButton().withId("add").click();

        assertEquals("3", ext.findSpan().withId("cart-count").getText());
    }
}
```

Use `BrowserlessClassExtension` instead for a shared Vaadin environment
across all tests in the class. Tests that depend on commercial Vaadin
components (Charts, etc.) can mix in `CommercialLocators` on their own
subclass to get the additional `find<Component>()` entries.

### Filters

Locators carry the common filters directly: `withId`, `withTestId`,
`withClassName` / `withoutClassName`, `withAttribute` (with or without an
expected value), `withoutAttribute`, `withinSlot` for content a component
places in a named slot, and `withCondition` for an arbitrary typed predicate.

Filters that depend on a component capability are mixed in only where the
component actually supports them, so misuse is a compile error rather than a
runtime surprise:

| Filter                                | Available when the component is |
|---------------------------------------|---------------------------------|
| `withText` / `withTextContaining`     | `HasText`                       |
| `withLabel` / `withLabelContaining`   | `HasLabel`                      |
| `withAriaLabel` / `withAriaLabelContaining` | `HasAriaLabel`            |
| `withValue`                           | `HasValue` (typed to its value) |
| `withTheme` / `withoutTheme`          | `HasTheme`                      |

```java
// Button is HasText — compiles
window.findButton().withText("Save").click();

// TextField is HasLabel + HasValue, but not HasText
window.findTextField().withLabel("Name").setValue("Ada");
window.findTextField().withValue("Ada");   // value type is checked: String here

// window.findTextField().withText("Name");  // does NOT compile
```

For filters not surfaced on the locator (for example `withPropertyValue` or
`withResultsSize`), use the `with(q -> ...)` escape hatch to reach the
underlying `ComponentQuery`:

```java
window.findButton().with(q -> q.withPropertyValue(Button::getText, "Save"))
        .click();
```

### Selecting and scoping

When a filter chain matches more than one component, pick one with `atIndex(n)`
(1-based). Scope the search to a subtree with `inside(component)` or
`inside(otherLocator)` — the latter resolves its parent lazily, at the moment
the child is resolved:

```java
// pick the second button in the view
window.findButton().atIndex(2).click();

// only look inside a resolved parent
window.findButton().inside(window.findButton().withId("toolbar")).click();
```

Content a component places in a named slot — a card's footer, a dialog's
header — is scoped with `withinSlot(name)`. It matches content nested inside
the slot too, not only the component that is the slot root:

```java
// the Save button in the card's footer, however deeply it is nested there
window.findButton().inside(card).withinSlot("footer").withText("Save").click();
```

Slot names are the ones the component uses in the browser and differ per
component: a card's header slot is `header`, a dialog's is `header-content`.
A name nothing is slotted under simply matches no components.

When slots nest, the outermost one wins, so everything below a slot matches:
a button in the header of a card that another card placed in *its* footer is
footer content, because that footer is the outer slot. Only the search context
bounds the walk, so scoping to the slot's host, to a layout above it, or to
nothing at all all see the same slots. The `withinSlot` javadoc walks through
annotated component trees for that case and for components that slot content
into wrapper elements.

Beyond the action methods, locators expose `component()` (the single match,
cached), `components()` (all matches), `exists()` (true if anything matches),
and `invalidate()` (drop the cached resolution and the `atIndex` pick so the
next action re-resolves — useful after a UI change replaces the component).

### Seeding with `use(...)`

When the test already holds a component reference, `use(component)` seeds a
locator with it directly instead of running a query:

```java
window.use(form.nameField).setValue("Ada");
window.use(form.submit).click();
```

### Custom locators

For composite components, subclass `Locator<C, SELF>` and compose the built-in
locators, scoping them to the composite's subtree with `inside(this)`:

```java
import com.vaadin.browserless.locator.Locator;
import com.vaadin.flow.component.button.ButtonLocator;
import com.vaadin.flow.component.textfield.TextFieldLocator;

public class PersonFormLocator extends Locator<PersonForm, PersonFormLocator> {

    public PersonFormLocator() {
        super(PersonForm.class);
    }

    public PersonFormLocator fillIn(String name, String email) {
        new TextFieldLocator().withId("pf-name").inside(this).setValue(name);
        new TextFieldLocator().withId("pf-email").inside(this).setValue(email);
        return this;
    }

    public void submit() {
        new ButtonLocator().withId("pf-submit").inside(this).click();
    }
}
```

Invoke a custom locator through the generic `find(Supplier)` entry point:

```java
window.find(PersonFormLocator::new).fillIn("Ada", "ada@example.com").submit();
```

### Relationship to `ComponentQuery`

Locators are the typed convenience layer; `find(Class)` and `ComponentQuery`
remain available for ad-hoc, lower-level queries and for filters not surfaced
on locators. Use whichever fits — they search the same component tree.

## What `find()` can and cannot see

`find(Class)`, `findInView(Class)` and the typed locators all walk the same
thing: the server-side component tree. A component that another component
renders per item is rendered into that component and not into the tree, and
the content of an overlay is attached only while the overlay is open. Neither
is reachable that way — reach it through that component's tester instead. The
lookup returns an empty result rather than an error, so the failure reads as
"the component was never created".

### Components rendered per item

```java
grid.addComponentColumn(person -> new Checkbox(person.isSubscriber()))
        .setKey("subscriber");
```

A grid renders that checkbox into the column, not into the grid, so
`find(Checkbox.class)` finds none of them, no matter how many rows are on
screen. `GridTester` hands out the one the grid rendered:

```java
var checkbox = (Checkbox) test(grid).getCellComponent(0, "subscriber");
test(checkbox).click();
```

- `getCellComponent(int row, int column)` / `getCellComponent(int row, String
  columnKey)` — the component the grid rendered for the cell, which is the one
  the browser shows. Reading the same cell twice gives the same instance, and
  the instance is replaced when the row is rendered anew, for example after
  `refreshItem(...)`. A row the client has not asked for yet is scrolled into
  view first, the way a user reaches it. A cell the grid does not render at
  all, such as one in a hidden column, throws.
- `renderCellComponent(int row, int column)` / `renderCellComponent(int row,
  String columnKey)` — renders the cell on its own, without the grid, and
  attaches the copy to the grid so that it can be used. Every call renders the
  cell again and leaves the copy behind, so a later `find()` reports every one
  of them. It is for the cells the grid does not render, and for tests written
  against the old behaviour of `getCellComponent`.
- `getCellText(int row, int column)` — the text the cell sends to the client,
  for both value and component renderers.
- `getLitRendererPropertyValue(...)` / `invokeLitRendererFunction(...)` — for
  `LitRenderer` columns, which have no server-side component at all.

### Overlay content

A context menu's content is not attached to the UI until a client opens the
overlay, so a top-level `find()` does not see it:

```java
find(Div.class).withText("Rename").all(); // empty while the menu is closed

test(menu).open();

find(Div.class).withText("Rename").all(); // one match
```

A closed menu is not attached to the UI, so, as in the browser, its items
cannot be interacted with: `clickItem("Rename")`, `isItemChecked(...)` and
`getItemTooltipText(...)` throw an `IllegalStateException` until the menu is
opened. The tester-scoped `test(menu).find(Div.class)` is the exception, since
it reads the menu contents rather than the UI; it finds the items whether the
menu is open or not, and returns them detached while it is closed.

A `GridContextMenu` is always about a row, so its tester takes one:
`test(grid).contextMenu(row)` targets a row without opening the menu, `open()`
then opens it there, and `clickItem("Rename")` clicks an item of the open menu.
`GridContextMenuTester.open(row)` opens the menu on a row directly.

## Per-test Vaadin configuration

Some tests need a Vaadin environment configured differently from the rest of
the suite — a view behind a feature flag, or a setting such as
`devmode.sessionSerialization.enabled`. Annotate the test class or the test
method with `@BrowserlessTestConfig`:

```java
@ViewPackages(classes = CartView.class)
@BrowserlessTestConfig(
        applicationProperties = "devmode.sessionSerialization.enabled=true",
        featureFlags = "myExperimentalFeature")
class CartViewTest extends BrowserlessTest {

    @Test
    void experimentalFeatureIsAvailable() {
        // the feature flag is enabled for this test only
    }

    @Test
    @BrowserlessTestConfig(featureFlags = "myExperimentalFeature=false")
    void fallbackWhenFeatureIsDisabled() {
        // method level configuration wins over the class level one
    }
}
```

- `applicationProperties` entries are `name=value` pairs, applied to the Vaadin
  deployment configuration of the mock environment. The value is everything
  after the first `=`.
- `featureFlags` entries are either a feature identifier, to enable it, or an
  `id=true|false` pair. They override whatever
  `vaadin-featureflags.properties` or the `vaadin.experimental.*` system
  properties declare.
- `lookupServices` are implementation classes registered with the Vaadin
  `Lookup` — an `InstantiatorFactory`, a `ResourceProvider`, and so on:

  ```java
  @BrowserlessTestConfig(lookupServices = MyInstantiatorFactory.class)
  class MyViewTest extends BrowserlessTest {
  }
  ```

All of them are scoped to the Vaadin environment created for the test, so there
is nothing to reset afterwards and nothing leaks into other tests.

Copilot is disabled by default in the mock environment: there is no browser to
show it in, and initializing it scans the classpath every time a test sets up
the environment. A test that needs it can enable it again with the
`copilot.enable` application property:

```java
@BrowserlessTestConfig(applicationProperties = "copilot.enable=true")
```

With Spring, Copilot reads `vaadin.copilot.enable` from the Spring
`Environment` instead, so the default does not apply there. Set
`vaadin.copilot.enable=false` in the test properties, for example with
`@SpringBootTest(properties = "vaadin.copilot.enable=false")`.

Every annotation a test inherits is merged in, rather than shadowed by the
nearest one. The closer a declaration is to the test method, the higher it
ranks: method, then test class, then superclasses from the nearest up, then —
for a `@Nested` test — enclosing classes from the innermost out. So a shared
abstract base test can declare part of the configuration and a subclass refines
it:

```java
@BrowserlessTestConfig(applicationProperties = "base.property=fromBase")
abstract class AbstractViewTest extends BrowserlessTest {
}

@BrowserlessTestConfig(featureFlags = "myExperimentalFeature")
class CartViewTest extends AbstractViewTest {
    // both base.property and myExperimentalFeature apply
}
```

Lookup services are the exception: they **accumulate** instead of being
replaced, so a test method can add a service but cannot remove one declared by
its class. Services required by the Spring and Quarkus integrations are always
registered and are never affected by the test configuration — since 25.3 they
come from `frameworkLookupServices()`, so an override of the deprecated
`lookupServices()` adds to them and can no longer replace one.
A method level annotation cannot be honored when the Vaadin environment is
shared by all the tests in a class (`BrowserlessClassExtension`), and is
rejected with an error.

The same configuration can be defined programmatically, without annotations,
on the extensions:

```java
@RegisterExtension
BrowserlessExtension extension = new BrowserlessExtension()
        .withApplicationProperty("devmode.sessionSerialization.enabled", "true")
        .withFeatureFlags(FeatureFlags.COLLABORATION_ENGINE_BACKEND);
```

on the application context builder, for multi-user tests:

```java
try (var app = BrowserlessApplicationContext.create(builder -> builder
        .withViewPackages(CartView.class)
        .withApplicationProperty("devmode.sessionSerialization.enabled", "true")
        .withFeatureFlags("myExperimentalFeature"))) {
    // ...
}
```

or by overriding `testConfiguration()` on a base class based test:

```java
@Override
protected BrowserlessConfiguration testConfiguration() {
    return BrowserlessConfiguration.builder()
            .withConfiguration(super.testConfiguration())
            .withFeatureFlags("myExperimentalFeature").build();
}
```

When both are used, a configuration defined on an extension or on the
application context builder wins over the class level annotation, and loses
against the method level one.

A `testConfiguration()` override behaves differently: `super.testConfiguration()`
returns the configuration already resolved from the annotations, so whatever the
override adds on top of it wins over **all** of them, the method level one
included. Build on `super.testConfiguration()` to refine the declared
configuration, and leave out the values a test method should be able to
override.

> [!NOTE]
> With Spring, a Vaadin property defined in the Spring environment (e.g.
> `vaadin.devmode.sessionSerialization.enabled` in `application.properties`) is
> applied by `SpringServlet` on top of the test configuration, and therefore
> wins over `@BrowserlessTestConfig`. Use `@TestPropertySource` to override
> such a property for a test. Properties that are not Vaadin init parameters
> are not affected.

## Signals

Signal effects and shared-signal confirmations are not executed on a background
thread pool in a browserless test. They are queued, so that a test can decide
when they run, and are executed on the test thread by every round trip — a
component lookup, `roundTrip()`, or a tester action that ends with a round
trip — the same way as tasks queued with `UI.access()`. To wait for tasks that
have not been queued yet, call `runPendingSignalsTasks()` (also available as
`window.runPendingSignalsTasks()` in the multi-window API and on the JUnit
extension).

### Effects triggered outside the UI thread

When the background work has already finished, the next round trip runs its
effects:

```java
CompletableFuture.runAsync(() -> counterSignal.incrementBy(10.0)).join();
roundTrip();
assertEquals("Counter: 10", view.counter.getText());
```

When it may still be running, wait for it:

```java
CompletableFuture.runAsync(() -> counterSignal.incrementBy(10.0));
runPendingSignalsTasks(); // waits up to 100 ms for the first task
assertEquals("Counter: 10", test(view.counter).getText());
```

### Writes to shared signals

A write to a `SharedValueSignal`, `SharedListSignal`,
`SharedMapSignal` or `SharedNumberSignal` is applied optimistically and
is visible through `peek()` straight away. The `SignalOperation`
returned by the write is completed only when the underlying signal tree
confirms the command, and that confirmation is dispatched through the same
queue — so it completes on the next round trip or
`runPendingSignalsTasks()`:

```java
var operation = tickets.insertLast("a ticket");

assertEquals(1, tickets.peek().size()); // already applied
assertFalse(operation.result().isDone()); // not confirmed yet

runPendingSignalsTasks();

assertTrue(operation.result().join().successful());
```

Blocking on the operation before draining the queue —
`operation.result().get(5, SECONDS)` — always times out: the confirmation
task can only run on the thread that is blocked waiting for it. A timeout there
means the queue has not been drained, not that the write was lost.

Tasks still queued when a test ends — or when a `BrowserlessApplicationContext`
is closed — are run during teardown, so a write to a shared signal that outlives
the test (for example one held by an application-scoped bean) is always
confirmed before the next test uses it. The queue is run before the windows
are closed, so pending effects still update open UIs, and once more after
closing, so writes made by detach and session destroy listeners are confirmed
too. A task that fails is logged and skipped. The tasks run
one after another on the test thread, so a task must not block waiting for
another one — an effect that calls `signal.update(...).result().join()` hangs
teardown, outside the reach of `@Timeout`.

### Parallel test execution

Flow registers signal environments for the whole JVM, and signal tasks go to
the test environment registered last. Tests that use signals therefore share
one queue when they run in parallel in the same JVM: a round trip in one test
can run the effects of another test, and `runPendingSignalsTasks()` can miss the
test's own effects. Keep such tests from overlapping, for example with JUnit's
`@Isolated` or the same `@ResourceLock` on every test class that uses signals,
or run them in a separate fork.

## Focus and blur

Focus is tracked per UI while a test runs, so focus and blur listeners fire
implicitly when a tester clicks a component or sets its value, the way they do
with a real user in a browser:

```java
test(amount).setValue("100"); // focuses the field
test(save).click();           // blurs the field first, then handles the click
```

The blur listener of `amount` runs before the click listener of `save`, in the
same order as in a browser. The events are fired as DOM events coming from the
client, so `isFromClient()` returns `true` for them, exactly as after a real
round-trip.

Focus can also be moved explicitly, which is useful when nothing else is
interacted with afterwards:

```java
test(amount).focus();
test(amount).blur();
assertFalse(test(amount).isFocused());
```

Server-side `Focusable.focus()` and `Focusable.blur()` calls are simulated as
well, for example a click listener that opens a dialog and focuses a field in
it. Such a call only schedules client-side JavaScript, which is applied at the
end of a focus-tracked interaction, on `roundTrip()` and on component lookups,
and whenever focus is queried with `isFocused()`. The resulting focus or blur event reports
`isFromClient() == false`, just like with a browser:

```java
Button open = new Button("Open", e -> {
    dialog.open();
    quickAdd.focus();
});

test(open).click();
assertTrue(test(quickAdd).isFocused());
```

### Notes and limitations

- Focus moves on clicks made through the common tester `click()` implementation,
  on value changes made with a tester's `setValue(...)`, and on explicit
  `focus()` / `blur()` calls.
- Some testers fire their events directly instead of going through that
  implementation — among them radio button, menu bar and context menu item
  clicks — so they neither take focus nor blur the previously focused
  component. The same holds for events fired by hand, for example with
  `ComponentUtil.fireEvent(...)`. A server-side `Focusable` call scheduled by
  such an interaction is applied at the next client boundary: a focus-tracked
  interaction, a `roundTrip()`, a component lookup, or an `isFocused()` query.
- Only `Focusable` components take focus. Interacting with anything else blurs
  the previously focused component and leaves nothing focused, as focus falls
  back to the document body in a browser.
- `focus()` and `blur()` throw an `IllegalStateException` for a component that
  is disabled or not attached to a UI, since neither can take or lose focus in
  a browser either. A read-only field can be focused. `isFocused()` never
  throws and reports `false` for a component that is not attached.
- A focused component that is disabled, hidden or detached loses focus without
  a blur event, as in a browser: detaching drops focus at once, disabling or
  hiding at the next client boundary. It does not get focus back when it is
  enabled, shown or attached again. A server-side `Focusable.focus()` on a
  disabled component is ignored and leaves focus where it is.
- Only focus and blur calls made through `Focusable` are simulated. JavaScript
  the application schedules itself, such as a call of its own JavaScript
  definition that runs `this.focus()`, is not interpreted; it is only
  sent, and a test can check it with a capture, see
  [JavaScript sent to the browser](#javascript-sent-to-the-browser).

## JavaScript sent to the browser

There is no browser to run the JavaScript that the server schedules: calls of
a JavaScript definition made through `executeJs(Class)`, `callJsFunction`
calls, and string expressions passed to the deprecated
`executeJs(String, Object...)`. Instead, at every client boundary — a round
trip, a component lookup, the end of a navigation or a tester interaction —
the pending JavaScript of the UI is sent to a simulated client, the way a
server response would send it. What the framework can simulate, such as
server-side focus and blur calls, is simulated.

Since Vaadin 25.4, JavaScript is declared in a JavaScript definition: an
interface annotated with `@JsDefinition` that extends `JsInvokers`, whose
methods declare the JavaScript they run with `@JsExpression`. The examples
below use these definitions:

```java
@JsDefinition
public interface WakeLockJs extends JsInvokers {
    @JsExpression("return navigator.wakeLock.request('screen')")
    PendingJavaScriptResult request();
}

@JsDefinition
public interface TimeZoneJs extends JsInvokers {
    @JsExpression("return Intl.DateTimeFormat().resolvedOptions().timeZone")
    JavaScriptResult<String> timeZone();
}

@JsDefinition
public interface ResizeJs extends JsInvokers {
    @JsExpression("window.addEventListener('resize', "
            + "() => $0(window.innerWidth, window.innerHeight))")
    void listen(ReturnChannelRegistration channel);
}
```

To check what was sent, start a capture with `ExecutedJavaScript.capture()`,
run the steps to check, however many round trips they take, and query the
capture:

```java
ExecutedJavaScript executed = ExecutedJavaScript.capture();
test(save).click();

assertEquals(List.of(List.of("week", 7)),
        executed.getFunctionCalls(calendar, "setOptions"));
assertEquals(1, executed.getCalls(Focusable.FocusJs.class,
        js -> js.focus(null)).size());
```

`getCalls` returns the calls of one method of a definition, each a `JsCall`
with the definition, the method name and the arguments as the application
passed them. It names the method by calling it, so renaming the method updates
the test and a typo does not compile. Arguments of a method with parameters
are ignored, so any value will do. A method without parameters can be a method
reference, such as `Focusable.FocusJs::blur`. `getFunctionCalls` returns the
arguments of each `callJsFunction` call of one function on a component.

`getExecutions()` lists everything that was sent, in order, with the element
it ran on and, for a call of a definition, the call itself (`getJsCall()`),
which is what to check for such calls. `getExecutions(component)` and
`getExecutions(element)` keep only what was run on that element; JavaScript
run on the page belongs to the UI, so `getExecutions(ui)` gets it.
`getExecutions(definitionType, method)` keeps only the calls of one method of
a definition, named the same way as for `getCalls`. A test can check a call's
arguments and, for a call whose result the application waits for, answer it as
the browser would:

```java
executed.getExecutions(WakeLockJs.class, WakeLockJs::request)
        .getFirst().resolve(null);
```

The typed lookups take a `JsInvokers` definition. A call of a
`JsModuleInvokers` definition, made with `Page.executeModuleJs(Class)`, is in
`getExecutions()` and is told apart by its `getJsCall()`.

`getExpression()` and `getParameters()` give the JavaScript and its
parameters. For a call of a definition, the expression is the one the method
declares, which stays on the server: the browser gets only an identifier of
the function to run, so check the call with `getJsCall()` instead. The
parameters are the flattened arguments, followed by the element it runs on, or
`null` for a call on the page. For a string run on the page with the deprecated
`Page.executeJs(String, Object...)`, it is the expression and parameters as the
application wrote them. For a string run on an element with the deprecated
`executeJs(String, Object...)`, the expression is wrapped so that it runs with
the element as `this`, so check it with `contains(...)`, and the element is
added as its last parameter.

Each UI also has a capture of its own, started when the UI is created, so
it holds everything that UI was sent, including what the first view sent
while it was navigated to. A capture started in the test would come too late
for that. Get it with `getExecutedJavaScript()` from the test class or from a
window context (`BrowserlessUIContext`):

```java
navigate(ReportView.class);

assertEquals(List.of(), getExecutedJavaScript().getCalls(PrintJs.class, PrintJs::print));
```

After `reload()`, or in another window, `getExecutedJavaScript()` returns the
capture of that UI, which starts empty, as a new page in a browser does. To
check a single step, start a capture of your own just before it.

A capture holds everything sent after it started or was last cleared;
JavaScript still pending when it starts is sent first and is left out. Querying
sends whatever is still pending first and does not consume anything, so a
capture can be queried any number of times, and several captures of the same UI each see
every call sent while they are active. Use `capture(ui)` for a UI other than
the current one.

A test that plays the browser step by step can call `clear()` on a capture of
its own after reading a step, so that the next query only sees what is sent
afterwards. The capture from `getExecutedJavaScript()` is shared and cannot be
cleared. JavaScript still pending is not sent by `clear()`, so nothing
scheduled just before is lost:

```java
List<List<Object>> pages = executed.getFunctionCalls(viewer, "scrollToPage");
executed.clear();
```

JavaScript whose result the application waits for, with `then(...)` or
`toCompletableFuture(...)`, can be answered the way the browser would:

```java
ExecutedJavaScript executed = ExecutedJavaScript.capture();
view.showTimeZone();    // calls getPage().executeJs(TimeZoneJs.class).timeZone().then(...)

ExecutedJavaScript.Execution execution = executed
        .getExecutions(TimeZoneJs.class, TimeZoneJs::timeZone).getFirst();
execution.resolve("Europe/Helsinki");   // runs the success handler
// or execution.reject("Not allowed"); runs the error handler
```

A return channel passed to the JavaScript, such as a
`ReturnChannelRegistration` given as an argument to a definition method, can
be called the way the JavaScript would call it in the browser:

```java
ExecutedJavaScript executed = ExecutedJavaScript.capture();
view.listenToResize();  // calls getElement().executeJs(ResizeJs.class).listen(channel)

executed.getExecutions(ResizeJs.class, js -> js.listen(null))
        .getFirst().invokeReturnChannel(800, 600);
```

The call fails where Flow would ignore the message: when the channel was
removed, or its element is detached, hidden, or disabled and the channel does
not accept updates while disabled. `invokeReturnChannelAt(index, ...)` picks
one channel by its parameter index when the JavaScript received several.

When the browser calls the channel on its own as soon as the JavaScript runs,
a [`JavaScriptHandler`](#answering-javascript-like-the-browser) can call it
live, so the test does not have to:

```java
@JsDefinition
public interface ClipboardJs extends JsInvokers {
    @JsExpression("navigator.clipboard.writeText($0).then(() => $1(true))")
    void writeText(String text, ReturnChannelRegistration done);
}

public class ClipboardAllowed implements JavaScriptHandler {
    @Override
    public void handle(ExecutedJavaScript.Execution execution) {
        if (execution.getJsCall().map(JsCall::definitionType)
                .orElse(null) == ClipboardJs.class) {
            execution.invokeReturnChannel(true);
        }
    }
}
```

JavaScript that the channel's handler schedules is then sent at the next
client boundary.

### Answering JavaScript like the browser

JavaScript that reads something only the browser knows, such as the user's
time zone, can be answered for the whole test environment with a
`JavaScriptHandler`. Every UI, also after a reload or in a new window, gets
its own instance, which sees each call as it is sent, also while a view is
being navigated to, so the application behaves as in a browser without the
test doing anything:

```java
public class BrowserInHelsinki implements JavaScriptHandler {
    @Override
    public void handle(ExecutedJavaScript.Execution execution) {
        if (execution.isWaitingForResult() && execution.getJsCall()
                .map(JsCall::definitionType).orElse(null) == TimeZoneJs.class) {
            execution.resolve("Europe/Helsinki");
        }
    }
}

@BrowserlessTestConfig(javaScriptHandlers = BrowserInHelsinki.class)
class ScheduleViewTest extends BrowserlessTest {
    @Test
    void showsTimesInTheUsersTimeZone() {
        ScheduleView view = navigate(ScheduleView.class);
        assertEquals("Times shown in Europe/Helsinki",
                view.getTimeZone().getText());
    }
}
```

A handler is offered every piece of JavaScript and ignores what it does not
answer. To match a call of a definition, check `getJsCall()`; JavaScript sent
as a string with the deprecated `executeJs(String, Object...)` has no call, so
a handler can only match its `getExpression()`.

Handlers can also be added with
`BrowserlessConfiguration.builder().withJavaScriptHandlers(...)`. They
accumulate like lookup services.

### Notes and limitations

- Once sent, JavaScript is no longer pending: a test that reads
  `UIInternals.dumpPendingJavaScriptInvocations()` or
  `containsPendingJavascript(...)` after a navigation, a lookup or a tester
  interaction finds nothing there. Assert on `ExecutedJavaScript` instead. Taking the
  queue in a test would also hide the JavaScript from the simulation, for example a
  server-side `focus()` call, so the next round trip, lookup or tester interaction
  fails with an `IllegalStateException` that points to `ExecutedJavaScript`.
- JavaScript scheduled for an element that is not visible is not sent, as in a
  browser, and appears once the element becomes visible.
- A capture runs until `stop()` is called or its UI is gone, and keeps what it
  holds until then, unless it is cleared. The capture of a UI keeps everything the UI was sent for
  as long as the UI lives.

## Clipboard

A copy wired with `Clipboard.onClick(...)` runs when the test clicks the
component or menu item, as in a browser, and writes to the clipboard of the simulated
user. A test reads it with `SimulatedClipboard.get()`:

```java
assertNull(SimulatedClipboard.get().getText());
test(copyButton).click();               // Clipboard.onClick(copyButton).writeText("Hello")
assertEquals("Hello", SimulatedClipboard.get().getText());
```

The clipboard belongs to the user: all windows of a user share it, and in a
multi-user test each user has their own, also available as
`user.getClipboard()`. A copy replaces the whole content, so copying only HTML
leaves `getText()` empty. When the copy reports its outcome to the server,
the success callback runs after the server-side click listeners, as in a
browser. If a click listener disables, hides or detaches the component, the
callback does not run, as the browser's report is then ignored too.

To test how the application handles a browser that refuses the copy, call
`SimulatedClipboard.get().setWriteAllowed(false)`: a copy then leaves the
clipboard as it is and the error callback receives a `NotAllowedError`.

### Notes and limitations

- Copies of fixed text or HTML and of a field's value, `writeText(...)`,
  `writeHtml(...)` and `write(ClipboardContent)` with those, are simulated.
  Copying an image, reading the clipboard and triggers other than a click are
  logged as not simulated and otherwise ignored: the click itself still
  reaches the server.
- A click with the middle or right button does not copy, as browsers fire the
  `click` event for the primary button only.

## Multi-user and multi-window testing

For tests that need to drive multiple users — or multiple browser windows for
the same user — against a single application, Browserless Test exposes a
layered context API that mirrors the Vaadin hierarchy:

| Context                            | Maps to                          | Created via                                                                                |
|------------------------------------|----------------------------------|--------------------------------------------------------------------------------------------|
| `BrowserlessApplicationContext<C>` | shared `VaadinServletService`    | `BrowserlessApplicationContext.create(viewPackagesOrClasses)` (or a framework factory)     |
| `BrowserlessUserContext`           | one `VaadinSession` (one user)   | `app.newUser()` / `app.newUser(credentials)` / `app.newUser(username, roles...)`           |
| `BrowserlessUIContext`             | one `UI` (one browser window)    | `user.newWindow()`                                                                         |

`BrowserlessUIContext` exposes the same DSL as `BrowserlessTest` (`navigate`,
`find`, `findInView`, `test`, `roundTrip`, `reload`). Every DSL call
automatically activates the context: Vaadin thread-locals (`VaadinService`,
`VaadinSession`, `UI`, `VaadinRequest`, `VaadinResponse`) are switched to the
target window, and on a user-switch the outgoing user's security context is
saved and the incoming user's snapshot is restored. You can interleave
operations on different windows freely without manual context switching.

The application context is `AutoCloseable`: closing it (typically via
`try-with-resources`) closes every user and every window in the right order,
fires destroy listeners, and clears Vaadin and security thread-locals.

### Plain Java

```java
import com.vaadin.browserless.BrowserlessApplicationContext;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Paragraph;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SharedCounterTest {

    @Test
    void twoUsersShareApplicationState() {
        try (var app = BrowserlessApplicationContext
                .create(SharedCounterView.class)) {
            var w1 = app.newUser().newWindow();
            var w2 = app.newUser().newWindow();

            w1.navigate(SharedCounterView.class);
            w2.navigate(SharedCounterView.class);

            // user 1 increments — only their UI reflects it locally
            w1.test(w1.find(Button.class).withText("Increment").single()).click();
            assertEquals("Count: 1", w1.find(Paragraph.class).single().getText());
            assertEquals("Count: 0", w2.find(Paragraph.class).single().getText());

            // user 2 refreshes to observe the shared application state
            w2.test(w2.find(Button.class).withText("Refresh").single()).click();
            assertEquals("Count: 1", w2.find(Paragraph.class).single().getText());
        }
    }
}
```

### Spring

`SpringBrowserlessApplicationContext.create(springCtx, viewPackagesOrClasses)`
wires the application context to the Spring `ApplicationContext` and (when
Spring Security is on the classpath) installs a `SecurityContextHandler` so
per-user authentication is automatically isolated across windows. The
`newUser(username, roles...)` shorthand mirrors `@WithMockUser`.

```java
import com.testapp.security.LoginView;
import com.testapp.security.ProtectedView;
import com.vaadin.browserless.SecuredBrowserlessApplicationContext;
import com.vaadin.browserless.SpringBrowserlessApplicationContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = SecurityTestConfig.class)
class MultiUserSecurityTest {

    @Autowired
    private ApplicationContext springCtx;

    @Test
    void securityContextIsIsolatedPerUser() {
        try (SecuredBrowserlessApplicationContext<Authentication> app =
                SpringBrowserlessApplicationContext.createSecured(
                        springCtx, "com.testapp.security")) {

            var adminWindow = app.newUser("john", "USER").newWindow();
            var anonWindow = app.newUser().newWindow();

            adminWindow.navigate(ProtectedView.class);
            assertInstanceOf(ProtectedView.class, adminWindow.getCurrentView());

            // Anonymous user is redirected to the login view
            assertThrows(IllegalArgumentException.class,
                    () -> anonWindow.navigate(ProtectedView.class));
            assertInstanceOf(LoginView.class, anonWindow.getCurrentView());

            // Switch back — admin's SecurityContext is restored automatically
            adminWindow.navigate(ProtectedView.class);
            assertInstanceOf(ProtectedView.class, adminWindow.getCurrentView());
        }
    }
}
```

For full control over the principal, `app.newUser(authentication)` accepts a
hand-built `Authentication` token.

### Quarkus

`QuarkusBrowserlessApplicationContext.create(viewPackagesOrClasses)` resolves
Quarkus beans through CDI and installs a `SecurityContextHandler` backed by
`CurrentIdentityAssociation`. The `newUser(username, roles...)` shorthand
builds a matching `QuarkusSecurityIdentity`.

```java
import com.testapp.security.LoginView;
import com.testapp.security.ProtectedView;
import com.vaadin.browserless.SecuredBrowserlessApplicationContext;
import com.vaadin.browserless.quarkus.QuarkusBrowserlessApplicationContext;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

@QuarkusTest
class MultiUserSecurityTest {

    @Test
    void securityContextIsIsolatedPerUser() {
        try (SecuredBrowserlessApplicationContext<SecurityIdentity> app =
                QuarkusBrowserlessApplicationContext
                        .createSecured("com.testapp.security")) {

            var adminWindow = app.newUser("john", "USER").newWindow();
            var anonWindow = app.newUser().newWindow();

            adminWindow.navigate(ProtectedView.class);
            assertInstanceOf(ProtectedView.class, adminWindow.getCurrentView());

            assertThrows(IllegalArgumentException.class,
                    () -> anonWindow.navigate(ProtectedView.class));
            assertInstanceOf(LoginView.class, anonWindow.getCurrentView());

            adminWindow.navigate(ProtectedView.class);
            assertInstanceOf(ProtectedView.class, adminWindow.getCurrentView());
        }
    }
}
```

For a hand-built identity, pass it directly:
`app.newUser(QuarkusSecurityIdentity.builder()...build())`.

### Reloading a window

`reload()` simulates the user pressing F5 on one window: that window's `UI` is
detached and a fresh one is created in the same `VaadinSession`, and the
current location — route parameters and query string included — is rendered
again. Session-scoped state survives and sibling windows are untouched.

```java
var w = app.newUser().newWindow();
var cart = w.navigate(CartView.class); // @PreserveOnRefresh

w.test(w.find(Button.class).withId("add").single()).click();

// Same instance and state: @PreserveOnRefresh survives the refresh
assertSame(cart, w.reload(CartView.class));
```

A view without `@PreserveOnRefresh` is recreated, so its state resets — the
same distinction a real browser refresh makes. The no-argument `reload()`
returns the resulting view as a `HasElement`; `reload(Class)` additionally
asserts the expected view type. Both are also available on `BrowserlessTest`
and on `BrowserlessExtension`.

### Capturing external navigation

When a view triggers `Page.setLocation()`, `Page.open()` or
`Page.openUnsafe()`, the URL is captured on the window's mock `Page` and can be asserted directly:

```java
var w = app.newUser().newWindow();
w.navigate(CheckoutView.class);

// Page.setLocation("https://vaadin.com/") — _self navigation
w.test(w.find(Button.class).withText("Go to Vaadin").single()).click();
assertEquals("https://vaadin.com/", w.getExternalNavigationURL());

// Page.open("https://payment.example.com/checkout?id=123") — _blank
w.test(w.find(Button.class).withText("Pay").single()).click();
assertEquals("https://payment.example.com/checkout?id=123",
        w.getExternalNavigationURL("_blank"));

// All windows opened by name (excluding _self / _parent / _top navigations)
Map<String, List<String>> opened = w.getOpenedWindows();
```

`getExternalNavigationURL()` (no argument) covers same-window navigations
(`_self`, `_parent`, `_top`, empty, or `null`);
`getExternalNavigationURL(name)` and `getOpenedWindows()` cover named windows
and `_blank`.
All three are also available on `BrowserlessTest` and on
`BrowserlessExtension`, for the current UI:

```java
test(anchor).click(); // <a href="https://vaadin.com/">

assertEquals("https://vaadin.com/", getExternalNavigationURL());
```

### Session locking

A user's `VaadinSession` is locked only while one of that user's windows is
active, the way a real request holds only its own session's lock. Application
code running in one user's window that changes another user's UI without
`UI.access()` therefore fails the test, as it fails with "Cannot access state
in VaadinSession or UI without locking the session" in a running application:

```java
try (var app = BrowserlessApplicationContext.create(DispatchView.class)) {
    var alice = app.newUser().newWindow();
    var bob = app.newUser().newWindow();
    alice.navigate(DispatchView.class);
    bob.navigate(DispatchView.class);

    // Fails if the click updates bob's UI without UI.access()
    alice.test(alice.find(Button.class).withText("New Assignment").single())
            .click();
}
```

In more detail:

- A `UI.access()` command for another user's UI runs at once, with that
  user's session and UI current, because no other thread holds that lock. As
  in a running application, an exception from such a command goes to that
  session's `ErrorHandler`, which only logs it by default, so it does not fail
  the test.
- Switching to another user's window, or closing the active window, releases
  the outgoing session's lock and runs the commands still queued for it.
  Switching then takes the incoming session's lock. Switching between windows
  of the same user keeps the lock. As with the commands run before a component
  lookup, an exception from a queued command fails the test; a close still
  completes before the exception is thrown.
- Switching to another user's window, or closing a window, a user or the
  application context, from inside a `UI.access()` command of the active user
  fails with an `IllegalStateException` and changes nothing.
- `session.hasLock()` is `true` only for the active user's session.
- To change another user's component directly from the test, activate one of
  that user's windows first, for example with `bob.activate()`, or use that
  window's DSL methods, which activate it.
- As in a development-mode server, the failure is an `IllegalStateException`,
  also when assertions are disabled.

If existing tests fail because of this, the deprecated
`withSessionLockIsolation(false)` on the builder makes the test thread hold
every user's session lock again, as in earlier versions. Use it only as a
temporary measure: fix the test or the application code, or report an issue if
the failure looks wrong.

### Notes

- `app.newUser(username, roles...)` requires the application context to be
  configured with a `SecurityContextHandler`; the Spring and Quarkus
  factories install one by default.
- The per-user security snapshot is captured at user-switch time (not on
  every activate), so mutations made while the user is active persist on the
  thread until you switch to a different user — at which point the live
  state is captured into that user's snapshot and restored on every
  subsequent activation.
- Same-user window switches don't touch the snapshot, so per-window UI state
  is preserved across interleaved operations within one user.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for how to build and test the project and
what a pull request is expected to look like, [CONVENTIONS.md](CONVENTIONS.md)
for the canonical list of conventions, and
[guidelines/](guidelines/overview.md) for the reasoning behind them — including
how a tester simulates the browser and the shared test contracts
(`ClearContract`, `ClearButtonContract`, `CommitsEmptyValueContract`) that
every value tester's test class implements.

## License

This project is licensed under the [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0).
