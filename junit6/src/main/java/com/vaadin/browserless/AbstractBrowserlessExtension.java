/*
 * Copyright 2000-2026 Vaadin Ltd.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not
 * use this file except in compliance with the License. You may obtain a copy of
 * the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations under
 * the License.
 */
package com.vaadin.browserless;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import org.junit.jupiter.api.extension.ExtensionContext;

import com.vaadin.browserless.internal.MockVaadin;
import com.vaadin.browserless.internal.Routes;
import com.vaadin.browserless.locator.Locators;
import com.vaadin.browserless.mocks.MockedUI;
import com.vaadin.experimental.Feature;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasElement;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.KeyModifier;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.router.HasUrlParameter;

/**
 * Abstract base for browserless JUnit 5 extensions. Holds all shared state and
 * logic; concrete subclasses implement only the lifecycle callbacks they need.
 */
abstract class AbstractBrowserlessExtension
        implements TesterWrappers, Locators {

    // Programmatic config (builder-style)
    private final Set<String> viewPackages = new HashSet<>();
    private final Set<String> componentTesterPackages = new HashSet<>();
    private final BrowserlessConfiguration.Builder configuration = BrowserlessConfiguration
            .builder();

    // Runtime state
    private TestSignalEnvironment signalsTestEnvironment;
    private Runnable cleanupAction;

    // --- Protected builder helpers ---

    /**
     * Adds packages to scan for {@code @Route}-annotated views, derived from
     * the given classes' packages.
     *
     * @param classes
     *            classes whose packages should be scanned
     */
    protected void addViewPackages(Class<?>... classes) {
        Stream.of(classes).map(Class::getPackageName)
                .forEach(viewPackages::add);
    }

    /**
     * Adds packages to scan for {@code @Route}-annotated views.
     *
     * @param packages
     *            package names to scan
     */
    protected void addViewPackages(String... packages) {
        viewPackages.addAll(Arrays.asList(packages));
    }

    /**
     * Adds Vaadin {@link com.vaadin.flow.di.Lookup} service implementation
     * classes.
     *
     * @param serviceClasses
     *            service implementation classes to register
     */
    protected void addServices(Class<?>... serviceClasses) {
        configuration.withLookupServices(serviceClasses);
    }

    /**
     * Adds extra packages to scan for {@link ComponentTester} implementations.
     *
     * @param packages
     *            package names to scan for testers
     */
    protected void addComponentTesterPackages(String... packages) {
        componentTesterPackages.addAll(Arrays.asList(packages));
    }

    /**
     * Adds the packages of the given classes to the set of packages to scan for
     * {@link ComponentTester} implementations.
     *
     * @param classes
     *            classes whose packages should be scanned for testers
     */
    protected void addComponentTesterPackages(Class<?>... classes) {
        Stream.of(classes).map(Class::getPackageName)
                .forEach(componentTesterPackages::add);
    }

    /**
     * Sets a Vaadin application property (init parameter) for the tests using
     * this extension.
     *
     * @param name
     *            the property name
     * @param value
     *            the property value
     */
    protected void addApplicationProperty(String name, String value) {
        configuration.withApplicationProperty(name, value);
    }

    /**
     * Sets Vaadin application properties (init parameters) for the tests using
     * this extension.
     *
     * @param properties
     *            the properties to set
     */
    protected void addApplicationProperties(Map<String, String> properties) {
        configuration.withApplicationProperties(properties);
    }

    /**
     * Enables the given Vaadin feature flags for the tests using this
     * extension.
     *
     * @param featureIds
     *            the identifiers of the features to enable
     */
    protected void addFeatureFlags(String... featureIds) {
        configuration.withFeatureFlags(featureIds);
    }

    /**
     * Enables the given Vaadin feature flags for the tests using this
     * extension.
     *
     * @param features
     *            the features to enable
     */
    protected void addFeatureFlags(Feature... features) {
        configuration.withFeatureFlags(features);
    }

    /**
     * Enables or disables the given Vaadin feature flag for the tests using
     * this extension.
     *
     * @param featureId
     *            the identifier of the feature
     * @param enabled
     *            {@code true} to enable the feature, {@code false} to disable
     *            it
     */
    protected void addFeatureFlag(String featureId, boolean enabled) {
        configuration.withFeatureFlag(featureId, enabled);
    }

    /**
     * Enables or disables the given Vaadin feature flag for the tests using
     * this extension.
     *
     * @param feature
     *            the feature
     * @param enabled
     *            {@code true} to enable the feature, {@code false} to disable
     *            it
     */
    protected void addFeatureFlag(Feature feature, boolean enabled) {
        configuration.withFeatureFlag(feature, enabled);
    }

    /**
     * Applies the given configuration on top of the one built so far for the
     * tests using this extension.
     * <p>
     * The configuration wins over the one declared by a
     * {@link BrowserlessTestConfig} annotation on the test class, but loses
     * against the one declared on the test method.
     *
     * @param configuration
     *            the configuration to apply
     */
    protected void addConfiguration(BrowserlessConfiguration configuration) {
        this.configuration.withConfiguration(configuration);
    }

    // --- Lifecycle callbacks ---

    /**
     * Sets up the mocked Vaadin environment for a test, with the configuration
     * built by this extension merged with the {@link BrowserlessTestConfig}
     * annotations of the test.
     * <p>
     * When the test instance is a {@link BaseBrowserlessTest}, the environment
     * is initialized through it; otherwise this extension sets it up on its
     * own. Call {@link #doCleanup()} afterwards to tear it down, also when this
     * method throws.
     *
     * @param testInstance
     *            the test instance, or {@literal null} when the extension runs
     *            without one
     * @param ctx
     *            the JUnit extension context of the test or test class
     */
    protected void doInit(Object testInstance, ExtensionContext ctx) {
        BrowserlessConfiguration effectiveConfiguration = BrowserlessTestConfigExtension
                .resolveConfiguration(ctx, configuration.build());
        // The cleanup action is armed before the environment is created, so
        // that a setup failing halfway through, for example on an unknown
        // feature flag, does not leave Vaadin thread locals behind for the
        // next test to trip over.
        if (testInstance instanceof BaseBrowserlessTest base) {
            boolean classScoped = isClassScoped();
            cleanupAction = () -> {
                base.cleanVaadinEnvironment();
                base.setResolvedConfiguration(null, classScoped);
            };
            base.setResolvedConfiguration(effectiveConfiguration, classScoped);
            base.initVaadinEnvironment();
        } else {
            cleanupAction = this::standaloneCleanup;
            standaloneInit(ctx.getRequiredTestClass(), effectiveConfiguration);
        }
    }

    /**
     * Tells whether this extension creates a single Vaadin environment shared
     * by all the tests in the class, rather than one per test method.
     *
     * @return {@literal true} if the Vaadin environment is scoped to the test
     *         class, {@literal false} otherwise
     */
    protected boolean isClassScoped() {
        return false;
    }

    /**
     * Tears down the mocked Vaadin environment set up by
     * {@code doInit(Object, ExtensionContext)}. Does nothing when there is
     * nothing to tear down.
     */
    protected void doCleanup() {
        if (cleanupAction != null) {
            cleanupAction.run();
            cleanupAction = null;
        }
    }

    private void standaloneCleanup() {
        try {
            // Pending effects run while the UI is still open
            if (signalsTestEnvironment != null) {
                signalsTestEnvironment.runRemainingTasks();
            }
            MockVaadin.tearDown();
        } finally {
            // Unregistering runs what the UI and the destroy listeners queued
            // while closing, on this thread
            if (signalsTestEnvironment != null) {
                signalsTestEnvironment.unregister();
                signalsTestEnvironment = null;
            }
        }
    }

    private void standaloneInit(Class<?> testClass,
            BrowserlessConfiguration configuration) {
        // Scan for additional component testers
        Set<String> testerPkgs = new HashSet<>(componentTesterPackages);
        ComponentTesterPackages testerAnnotation = testClass
                .getAnnotation(ComponentTesterPackages.class);
        if (testerAnnotation != null) {
            testerPkgs.addAll(Arrays.asList(testerAnnotation.value()));
        }
        if (!testerPkgs.isEmpty()) {
            TesterRegistry.registerPackages(testerPkgs.toArray(String[]::new));
        }

        // Resolve view packages from annotation and programmatic config
        Set<String> packages = new HashSet<>(viewPackages);
        ViewPackages vpAnnotation = testClass.getAnnotation(ViewPackages.class);
        if (vpAnnotation != null) {
            Stream.of(vpAnnotation.classes()).map(Class::getPackageName)
                    .forEach(packages::add);
            packages.addAll(Arrays.asList(vpAnnotation.packages()));
            // If annotation is present but empty, default to test class package
            if (packages.isEmpty()) {
                packages.add(testClass.getPackageName());
            }
        }
        packages.removeIf(Objects::isNull);

        Routes routes = RouteDiscovery.discover(packages);
        MockVaadin.setup(routes, MockedUI::new, Set.of(), configuration);
        signalsTestEnvironment = TestSignalEnvironment.register();
    }

    // --- Testing DSL ---

    /**
     * Navigates to the given view class.
     *
     * @param target
     *            view class to navigate to
     * @param <T>
     *            view type
     * @return the instantiated view
     */
    public <T extends Component> T navigate(Class<T> target) {
        return BrowserlessDSL.navigate(getUI(), target);
    }

    /**
     * Navigates to the given view class with a URL parameter.
     *
     * @param target
     *            view class to navigate to
     * @param parameter
     *            URL parameter
     * @param <T>
     *            view type
     * @param <C>
     *            parameter type
     * @return the instantiated view
     */
    public <C, T extends Component & HasUrlParameter<C>> T navigate(
            Class<T> target, C parameter) {
        return BrowserlessDSL.navigate(getUI(), target, parameter);
    }

    /**
     * Navigates to the given view class with route parameters.
     * <p>
     * These are the parameters of the route template, such as {@code orderId}
     * of {@code @Route("order/:orderId")} — not query parameters. To navigate
     * with a query string, write it into the location given to
     * {@link #navigate(String, Class)}.
     *
     * @param target
     *            view class to navigate to
     * @param parameters
     *            route parameters of the target's route template, keyed by
     *            parameter name
     * @param <T>
     *            view type
     * @return the instantiated view
     */
    public <T extends Component> T navigate(Class<T> target,
            Map<String, String> parameters) {
        return BrowserlessDSL.navigate(getUI(), target, parameters);
    }

    /**
     * Navigates to the given location string and verifies the expected target.
     * <p>
     * The location is written the way it appears in the browser's address bar,
     * so it may carry a query string and a fragment — for example
     * {@code "order/ORD-1?tab=history"}, whose query parameters the view reads
     * from the navigation event.
     *
     * @param location
     *            navigation location string, optionally with a query string and
     *            a fragment
     * @param expectedTarget
     *            expected view class
     * @param <T>
     *            view type
     * @return the instantiated view
     */
    public <T extends Component> T navigate(String location,
            Class<T> expectedTarget) {
        return BrowserlessDSL.navigate(getUI(), location, expectedTarget);
    }

    /**
     * Gets a query object for finding components of the given type in the UI.
     *
     * <p>
     * The query walks the server-side component tree. A component that another
     * component renders per item, such as the component a
     * {@code ComponentRenderer} column renders for a grid row, is rendered into
     * the column and not into the tree, and the content of an overlay, such as
     * a context menu, is attached only while the overlay is open. Neither is
     * reachable this way, and the lookup returns an empty result rather than
     * failing, so reach those components through the owning component tester
     * instead: {@code GridTester.getCellComponent(row, column)} for grid cells,
     * {@code ContextMenuTester.open()} and then {@code clickItem(...)} for a
     * context menu, and {@code GridTester.contextMenu(row).open()} for a grid
     * context menu.
     *
     * @param type
     *            component type to search for
     * @param <T>
     *            component type
     * @return a component query
     */
    public <T extends Component> ComponentQuery<T> find(Class<T> type) {
        return BrowserlessDSL.find(getUI(), type);
    }

    /**
     * Gets a query object for finding components nested inside a given
     * component.
     *
     * <p>
     * Searches the same server-side component tree as {@link #find(Class)}, see
     * there for what that tree does not contain.
     *
     * @param type
     *            component type to search for
     * @param fromThis
     *            starting component for search
     * @param <T>
     *            component type
     * @return a component query scoped to the given component
     */
    public <T extends Component> ComponentQuery<T> find(Class<T> type,
            Component fromThis) {
        return BrowserlessDSL.find(getUI(), type, fromThis);
    }

    /**
     * Gets a query object for finding components inside the current view.
     *
     * <p>
     * Searches the same server-side component tree as {@link #find(Class)}, see
     * there for what that tree does not contain.
     *
     * @param type
     *            component type to search for
     * @param <T>
     *            component type
     * @return a component query scoped to the current view
     */
    public <T extends Component> ComponentQuery<T> findInView(Class<T> type) {
        return BrowserlessDSL.findView(getUI(), type);
    }

    /**
     * Gets the JavaScript sent to the browser of the current UI since the UI
     * was created, including what the first view sent while it was navigated
     * to. Each UI has its own capture: after {@link #reload()}, or in a new
     * window, this returns the capture of the new UI, which starts empty. Like
     * any {@link ExecutedJavaScript}, querying it sends whatever is still
     * pending first. To look at the JavaScript of a single step, start a
     * separate capture with {@link ExecutedJavaScript#capture()} before it.
     * This capture runs for as long as the UI lives and is read-only: it cannot
     * be stopped.
     *
     * @return the JavaScript sent to the browser of the UI, not null
     */
    public ExecutedJavaScript getExecutedJavaScript() {
        return BrowserlessDSL.getExecutedJavaScript(getUI());
    }

    /**
     * Returns the URL from the last external navigation of the current UI
     * triggered by
     * {@link com.vaadin.flow.component.page.Page#setLocation(String)},
     * {@link com.vaadin.flow.component.page.Page#open(String, String)} or
     * {@link com.vaadin.flow.component.page.Page#openUnsafe(String, String)}.
     * <p>
     * This captures URLs where the window name is {@code _self},
     * {@code _parent}, {@code _top}, empty, or {@code null} (all of which
     * navigate the current window). To query URLs opened in other windows, use
     * {@link #getExternalNavigationURL(String)} or {@link #getOpenedWindows()}.
     *
     * @return the external navigation URL, or {@code null} if no external
     *         navigation has occurred
     */
    public String getExternalNavigationURL() {
        return BrowserlessDSL.getExternalNavigationURL(getUI());
    }

    /**
     * Returns the last URL the current UI opened with the given window name.
     * <p>
     * For {@code _blank}, returns the URL from the most recent call. For named
     * windows, returns the last URL that targeted that name.
     *
     * @param windowName
     *            the window name to look up
     * @return the last URL for the given window name, or {@code null} if none
     */
    public String getExternalNavigationURL(String windowName) {
        return BrowserlessDSL.getExternalNavigationURL(getUI(), windowName);
    }

    /**
     * Returns all windows the current UI opened via
     * {@link com.vaadin.flow.component.page.Page#open(String, String)} or
     * {@link com.vaadin.flow.component.page.Page#openUnsafe(String, String)}
     * and their single-argument overloads, excluding navigations that target
     * the current window ({@code _self}, {@code _parent}, {@code _top}, empty,
     * or {@code null}).
     * <p>
     * The map keys are window names, and values are lists of URLs opened under
     * that name. For {@code _blank}, the list contains all URLs (each call
     * opens a new window). For named windows, the list contains the last URL.
     *
     * @return the URLs opened in other windows, by window name, not null
     */
    public Map<String, List<String>> getOpenedWindows() {
        return BrowserlessDSL.getOpenedWindows(getUI());
    }

    /**
     * Gets the current view instance shown in the UI.
     *
     * @return the current view
     */
    public HasElement getCurrentView() {
        return BrowserlessDSL.getCurrentView(getUI());
    }

    /**
     * Simulates the user reloading the page (pressing F5): the current UI is
     * detached and a fresh one is created in the same Vaadin session, then the
     * current location is rendered again. Session-scoped state survives. Views
     * annotated with
     * {@link com.vaadin.flow.router.PreserveOnRefresh @PreserveOnRefresh} keep
     * their component instance and state; other views are recreated.
     *
     * @return the view shown after the reload
     */
    public HasElement reload() {
        return BrowserlessDSL.reload(getUI());
    }

    /**
     * Simulates a page reload (see {@code reload()}) and verifies the resulting
     * view is of the expected type.
     *
     * @param expectedTarget
     *            the expected view class after reload
     * @param <T>
     *            the view type
     * @return the view shown after the reload
     */
    public <T extends Component> T reload(Class<T> expectedTarget) {
        return BrowserlessDSL.reload(getUI(), expectedTarget);
    }

    /**
     * Simulates a server round-trip: runs the tasks queued with
     * {@link com.vaadin.flow.component.UI#access(com.vaadin.flow.server.Command)
     * UI.access()} and the queued Signals effects, such as those of a signal
     * changed on another thread, runs the {@code beforeClientResponse}
     * callbacks and flushes pending component changes, as a real client
     * response would. Dialogs that are no longer opened are removed from the
     * UI, as after a lookup.
     * <p>
     * Only tasks that are already queued are run, so a test of a background
     * thread must first wait for that thread to call {@code access()} or to
     * change the signal; {@code runPendingSignalsTasks(long, TimeUnit)} waits
     * for Signals tasks that have not arrived yet. If a queued
     * {@code UI.access()} task fails, its exception is rethrown wrapped in an
     * {@link java.util.concurrent.ExecutionException}. If a Signals task fails,
     * its exception is thrown as is and the round trip stops there, leaving the
     * remaining tasks queued, as with {@code runPendingSignalsTasks()}.
     */
    public void roundTrip() {
        BrowserlessDSL.roundTrip(getUI());
    }

    /**
     * Processes all pending Signals tasks with a default max wait of 100
     * milliseconds. Tasks that are already queued are also run by every round
     * trip, such as {@link #roundTrip()} or a component lookup; this method is
     * needed to wait for tasks of background work that has not finished yet, or
     * to run the queue without a round trip.
     *
     * <p>
     * Confirmation of a write to a shared signal (for example
     * {@code SharedValueSignal} or {@code SharedListSignal}) is dispatched
     * through the same queue. The new value is visible immediately through
     * {@code peek()}, but the {@code SignalOperation} returned by the write
     * only completes once the queued confirmation task has been run, by this
     * method or by the next round trip. Blocking on
     * {@code operation.result().get()} without draining the queue first never
     * completes, because the confirmation task can only run on the test thread
     * that drains the queue:
     *
     * <pre>{@code
     * var operation = tickets.insertLast("a ticket");
     * extension.runPendingSignalsTasks();
     * assertTrue(operation.result().join().successful());
     * }</pre>
     *
     * @return {@code true} if any pending Signals tasks were processed
     */
    public boolean runPendingSignalsTasks() {
        return BrowserlessDSL.runPendingSignalsTasks(signalsTestEnvironment);
    }

    /**
     * Processes all pending Signals tasks, waiting up to the specified timeout
     * for tasks to arrive.
     *
     * @param maxWaitTime
     *            maximum time to wait for the first task
     * @param unit
     *            time unit for the timeout
     * @return {@code true} if any pending Signals tasks were processed
     */
    public boolean runPendingSignalsTasks(long maxWaitTime, TimeUnit unit) {
        return BrowserlessDSL.runPendingSignalsTasks(signalsTestEnvironment,
                maxWaitTime, unit);
    }

    /**
     * Simulates a keyboard shortcut performed on the browser.
     *
     * @param key
     *            primary key of the shortcut
     * @param modifiers
     *            key modifiers
     */
    public void fireShortcut(Key key, KeyModifier... modifiers) {
        BrowserlessDSL.fireShortcut(getUI(), key, modifiers);
    }

    @Override
    public void activateLocatorContext() {
        getUI();
    }

    private UI getUI() {
        UI ui = UI.getCurrent();
        if (ui == null) {
            throw new BrowserlessTestSetupException(
                    "Test Vaadin environment is not initialized. "
                            + "Make sure BrowserlessExtension is registered and active "
                            + "before calling test DSL methods.");
        }
        return ui;
    }

}
