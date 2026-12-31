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

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.vaadin.browserless.internal.MockVaadin;
import com.vaadin.browserless.internal.Routes;
import com.vaadin.browserless.mocks.MockedUI;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasElement;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.KeyModifier;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.router.HasUrlParameter;
import com.vaadin.flow.server.VaadinSession;

/**
 * Base class for browserless tests.
 *
 * Provides methods to set up and clean a mocked Vaadin environment.
 *
 * The class allows scan classpath for routes and error views. Subclasses should
 * typically restrict classpath scanning to a specific packages for faster
 * bootstrap, by using {@link ViewPackages} annotation. If the annotation is not
 * present a full classpath scan is performed
 *
 * For internal use only. May be renamed or removed in a future release.
 *
 * @see ViewPackages
 * @since 1.0
 */
public abstract class BaseBrowserlessTest {

    /**
     * Creates the test base; subclasses are instantiated by the test engine.
     */
    protected BaseBrowserlessTest() {
    }

    private TestSignalEnvironment signalsTestEnvironment;
    private BrowserlessConfiguration resolvedConfiguration;
    private boolean classScopedConfiguration;

    /**
     * Equivalent to {@code discoverRoutes(scanPackages())}.
     *
     * @return the routes found in the scanned packages
     */
    protected synchronized Routes discoverRoutes() {
        return discoverRoutes(scanPackages());
    }

    /**
     * Discover and return Routes for mocked Vaadin core system.
     *
     * @param packageNames
     *            the packages to scan for routes
     * @see #initVaadinEnvironment()
     * @return Routes
     */
    // Protected for access by adapter subclass in legacy module
    protected static Routes discoverRoutes(Set<String> packageNames) {
        return RouteDiscovery.discover(packageNames);
    }

    /**
     * Create mocked Vaadin core obects, such as session, servlet populated with
     * Routes, UI etc. for testing and find testers for the components.
     */
    protected void initVaadinEnvironment() {
        scanTesters();
        BrowserlessConfiguration configuration = testConfiguration();
        MockVaadin.setup(discoverRoutes(), MockedUI::new,
                allLookupServices(configuration), configuration);
        initSignalsSupport();
    }

    /**
     * Gets the lookup services to register, combining the ones required by the
     * framework integration, the ones provided by the deprecated
     * {@link #lookupServices()} hook, and the ones declared by the test
     * configuration.
     *
     * For internal use only.
     *
     * @return the set of services implementation classes, never
     *         {@literal null}.
     * @since 25.3
     */
    protected final Set<Class<?>> allLookupServices() {
        return allLookupServices(testConfiguration());
    }

    /**
     * Same as {@link #allLookupServices()}, but for a configuration that has
     * already been resolved.
     *
     * {@link #testConfiguration()} is an overridable hook, so an override
     * rebuilding the configuration on every call would otherwise do the work
     * twice, and a non deterministic one could register services that do not
     * belong to the configuration actually applied to the environment. Resolve
     * the configuration once and pass it to both this method and
     * {@code MockVaadin.setup()}.
     *
     * For internal use only.
     *
     * @param configuration
     *            the configuration to read the lookup services from, not
     *            {@literal null}
     * @return the set of services implementation classes, never
     *         {@literal null}.
     * @since 25.3
     */
    @SuppressWarnings("deprecation")
    protected final Set<Class<?>> allLookupServices(
            BrowserlessConfiguration configuration) {
        Set<Class<?>> services = new LinkedHashSet<>(frameworkLookupServices());
        services.addAll(lookupServices());
        services.addAll(configuration.getLookupServices());
        return services;
    }

    /**
     * Registers the signals test environment, so that signal-backed components
     * work inside the mocked environment.
     */
    protected void initSignalsSupport() {
        signalsTestEnvironment = TestSignalEnvironment.register();
    }

    /**
     * Scan testers and populate testers map with them. The test method can find
     * appropriate test based on testers map.
     *
     * @see #test(Component)
     */
    protected void scanTesters() {
        if (getClass().isAnnotationPresent(ComponentTesterPackages.class)) {
            TesterRegistry.registerPackages(getClass()
                    .getAnnotation(ComponentTesterPackages.class).value());
        }
    }

    /**
     * Collects the packages to scan for routes, from the {@code @ViewPackages}
     * annotation on the test class.
     *
     * @return the packages to scan, empty to scan the whole classpath
     */
    protected Set<String> scanPackages() {
        Set<String> packagesToScan = new HashSet<>();

        if (getClass().isAnnotationPresent(ViewPackages.class)) {
            ViewPackages packages = getClass()
                    .getAnnotation(ViewPackages.class);
            Stream.of(packages.classes()).map(Class::getPackageName)
                    .collect(Collectors.toCollection(() -> packagesToScan));
            packagesToScan.addAll(Set.of(packages.packages()));
            // Assume current class package scan if annotation exist but does
            // not provide any restriction
            if (packagesToScan.isEmpty()) {
                packagesToScan.add(getClass().getPackageName());
            }
        }
        packagesToScan.removeIf(Objects::isNull);
        return packagesToScan;
    }

    /**
     * Tears down mocked Vaadin.
     */
    protected void cleanVaadinEnvironment() {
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

    /**
     * Gets the services implementations to be used to initialized Vaadin
     * {@link com.vaadin.flow.di.Lookup}.
     *
     * Default implementation returns an empty Set. Override this method to
     * provide custom Vaadin services, such as
     * {@link com.vaadin.flow.di.InstantiatorFactory},
     * {@link com.vaadin.flow.di.ResourceProvider}, etc.
     *
     * Since 25.3 the services required by the Spring and Quarkus integrations
     * are contributed by {@link #frameworkLookupServices()} instead, and are
     * always registered. An override of this method therefore adds to them and
     * can no longer replace one of them, for example to swap the Spring
     * {@code SpringSecurityRequestCustomizer}; override
     * {@link #frameworkLookupServices()} in a framework specific base class for
     * that.
     *
     * @return set of services implementation classes, never {@literal null}.
     * @deprecated since 25.3, declare the services with
     *             {@link BrowserlessTestConfig#lookupServices()} or by
     *             overriding {@link #testConfiguration()} instead. Overrides of
     *             this method are still honored.
     */
    @Deprecated(since = "25.3")
    protected Set<Class<?>> lookupServices() {
        return Collections.emptySet();
    }

    /**
     * Gets the services implementations required by the framework integration
     * to initialize the Vaadin {@link com.vaadin.flow.di.Lookup}, for example
     * the Spring or Quarkus lookup initializers.
     *
     * These services are always registered, regardless of the test
     * configuration, so that a test customizing {@link #testConfiguration()}
     * cannot accidentally break the framework integration.
     *
     * Meant to be overridden by framework specific base classes only; tests
     * should declare their own services with
     * {@link BrowserlessTestConfig#lookupServices()}.
     *
     * @return set of services implementation classes, never {@literal null}.
     * @since 25.3
     */
    protected Set<Class<?>> frameworkLookupServices() {
        return Collections.emptySet();
    }

    /**
     * Gets the custom Vaadin configuration, such as application properties and
     * feature flags, to apply to the mock Vaadin environment.
     *
     * Default implementation returns the configuration declared by the
     * {@link BrowserlessTestConfig} annotations present on the test class and
     * on the current test method, if any. Override this method to provide the
     * configuration programmatically, potentially on top of the declared one.
     *
     * <pre>
     * &#64;Override
     * protected BrowserlessConfiguration testConfiguration() {
     *     return BrowserlessConfiguration.builder()
     *             .withConfiguration(super.testConfiguration())
     *             .withFeatureFlags("myExperimentalFeature").build();
     * }
     * </pre>
     *
     * @return the configuration to apply, never {@literal null}.
     * @see BrowserlessTestConfig
     * @since 25.3
     */
    protected BrowserlessConfiguration testConfiguration() {
        if (resolvedConfiguration != null) {
            return resolvedConfiguration;
        }
        return BrowserlessConfiguration.from(getClass());
    }

    /**
     * Sets the configuration resolved by the JUnit extension that handles
     * {@link BrowserlessTestConfig} annotations, so that annotations on the
     * current test method are taken into account as well.
     */
    void setResolvedConfiguration(BrowserlessConfiguration configuration) {
        setResolvedConfiguration(configuration, false);
    }

    /**
     * Same as {@link #setResolvedConfiguration(BrowserlessConfiguration)}, but
     * telling whether the configuration is scoped to the whole test class.
     *
     * A class scoped configuration is installed once, before the shared Vaadin
     * environment is created, and owns the field until it is cleared. Per
     * method resolution, which runs later and knows nothing about the
     * programmatic configuration of the class scoped extension, must not
     * replace nor clear it while that environment is alive.
     */
    void setResolvedConfiguration(BrowserlessConfiguration configuration,
            boolean classScoped) {
        if (classScopedConfiguration && !classScoped) {
            return;
        }
        this.resolvedConfiguration = configuration;
        this.classScopedConfiguration = classScoped && configuration != null;
    }

    /**
     * Navigate to the given view class if it is registered.
     *
     * @param <T>
     *            view type
     * @param navigationTarget
     *            view class to navigate to
     * @return instantiated view
     */
    public <T extends Component> T navigate(Class<T> navigationTarget) {
        return BrowserlessDSL.navigate(verifyAndGetUI(), navigationTarget);
    }

    /**
     * Navigate to view with url parameter.
     *
     * @param <C>
     *            parameter type
     * @param <T>
     *            view type
     * @param navigationTarget
     *            view class to navigate to
     * @param parameter
     *            parameter to send to view
     * @return instantiated view
     */
    public <C, T extends Component & HasUrlParameter<C>> T navigate(
            Class<T> navigationTarget, C parameter) {
        return BrowserlessDSL.navigate(verifyAndGetUI(), navigationTarget,
                parameter);
    }

    /**
     * Navigate to view corresponding to the given navigation target with the
     * specified route parameters.
     * <p>
     * These are the parameters of the route template, such as {@code orderId}
     * of {@code @Route("order/:orderId")} — not query parameters. To navigate
     * with a query string, write it into the location given to
     * {@link #navigate(String, Class)}.
     *
     * @param <T>
     *            view type
     * @param navigationTarget
     *            view class to navigate to
     * @param parameters
     *            route parameters of the target's route template, keyed by
     *            parameter name
     * @return instantiated view
     */
    public <T extends Component> T navigate(Class<T> navigationTarget,
            Map<String, String> parameters) {
        return BrowserlessDSL.navigate(verifyAndGetUI(), navigationTarget,
                parameters);
    }

    /**
     * Navigate to given location string. Check that location navigated to is
     * the expected view or throw exception.
     * <p>
     * The location is written the way it appears in the browser's address bar,
     * so it may carry a query string and a fragment — for example
     * {@code "order/ORD-1?tab=history"}, whose query parameters the view reads
     * from the navigation event.
     *
     * @param <T>
     *            view type
     * @param location
     *            location string for navigating, optionally with a query string
     *            and a fragment
     * @param expectedTarget
     *            class that is expected for navigation
     * @return instantiated view
     */
    public <T extends Component> T navigate(String location,
            Class<T> expectedTarget) {
        return BrowserlessDSL.navigate(verifyAndGetUI(), location,
                expectedTarget);
    }

    /**
     * Simulates the user reloading the page (pressing F5): the current UI is
     * detached and a fresh one is created in the same Vaadin session, then the
     * current location is rendered again. Session-scoped state (session
     * attributes, security context) survives. Views annotated with
     * {@link com.vaadin.flow.router.PreserveOnRefresh @PreserveOnRefresh} keep
     * their component instance and state; other views are recreated.
     *
     * @return the view shown after the reload
     * @since 25.4
     */
    public HasElement reload() {
        return BrowserlessDSL.reload(verifyAndGetUI());
    }

    /**
     * Simulates a page reload (see {@link #reload()}) and verifies the
     * resulting view is of the expected type.
     *
     * @param <T>
     *            the view type
     * @param expectedTarget
     *            the expected view class after reload
     * @return the view shown after the reload
     * @since 25.4
     */
    public <T extends Component> T reload(Class<T> expectedTarget) {
        return BrowserlessDSL.reload(verifyAndGetUI(), expectedTarget);
    }

    /**
     * Simulates a keyboard shortcut performed on the browser.
     *
     * @param key
     *            Primary key of the shortcut. This must not be a
     *            {@link KeyModifier}.
     * @param modifiers
     *            Key modifiers. Can be empty.
     */
    public void fireShortcut(Key key, KeyModifier... modifiers) {
        BrowserlessDSL.fireShortcut(verifyAndGetUI(), key, modifiers);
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
     * @since 25.4
     */
    public ExecutedJavaScript getExecutedJavaScript() {
        return BrowserlessDSL.getExecutedJavaScript(verifyAndGetUI());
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
        return BrowserlessDSL.getExternalNavigationURL(verifyAndGetUI());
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
        return BrowserlessDSL.getExternalNavigationURL(verifyAndGetUI(),
                windowName);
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
        return BrowserlessDSL.getOpenedWindows(verifyAndGetUI());
    }

    /**
     * Get the current view instance that is shown on the ui.
     *
     * @return current view
     */
    public HasElement getCurrentView() {
        return BrowserlessDSL.getCurrentView(verifyAndGetUI());
    }

    // Protected for access by adapter subclass in legacy module
    /**
     * Equivalent to {@code TesterRegistry.wrap(component)}.
     *
     * @param <T>
     *            the item type
     * @param component
     *            the component to wrap
     * @return a tester for the given component
     * @param <Y>
     *            the component type
     */
    protected static <T extends ComponentTester<Y>, Y extends Component> T internalWrap(
            Y component) {
        return TesterRegistry.wrap(component);
    }

    /**
     * Wraps the component in the given tester type, preferring a more specific
     * tester registered through {@code @Tests} when one exists.
     *
     * @param <T>
     *            the tester type
     * @param <Y>
     *            the component type
     * @param wrap
     *            the tester type the caller asked for
     * @param component
     *            the component to wrap
     * @return a tester for the given component
     */
    @SuppressWarnings({ "unchecked", "rawtypes" })
    protected static <T extends ComponentTester<Y>, Y extends Component> T internalWrap(
            Class<T> wrap, Y component) {
        // The generated typed overloads in TesterWrappers pass the built-in
        // tester for the declared parameter type. Prefer a more specific tester
        // registered via @Tests when one is available, so that a custom tester
        // for a component subclass is returned instead of the built-in base
        // tester. Fall back to the requested type when no compatible tester is
        // registered.
        Class<? extends ComponentTester> resolved = TesterRegistry
                .resolve(component.getClass());
        if (wrap.isAssignableFrom(resolved)) {
            return (T) TesterRegistry.instantiate(resolved, component);
        }
        return TesterRegistry.instantiate(wrap, component);
    }

    /**
     * Wrap component with ComponentTester best matching component type.
     *
     * @param component
     *            component to get test wrapper for
     * @param <T>
     *            tester type
     * @param <Y>
     *            component type
     * @return component in wrapper with test helpers
     */
    public <T extends ComponentTester<Y>, Y extends Component> T test(
            Y component) {
        verifyAndGetUI();
        return internalWrap(component);
    }

    /**
     * Wrap component in given ComponentTester.
     *
     * @param tester
     *            test wrapper to use
     * @param component
     *            component to wrap
     * @param <T>
     *            tester type
     * @param <Y>
     *            component type
     * @return initialized test wrapper for component
     */
    public <T extends ComponentTester<Y>, Y extends Component> T test(
            Class<T> tester, Y component) {
        verifyAndGetUI();
        return TesterRegistry.instantiate(tester, component);
    }

    /**
     * Gets a query object for finding a component inside the UI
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
     * @param <T>
     *            the type of the component(s) to search for
     * @param componentType
     *            the type of the component(s) to search for
     * @return a query object for finding components
     * @since 1.1
     */
    public <T extends Component> ComponentQuery<T> find(
            Class<T> componentType) {
        return BrowserlessDSL.find(verifyAndGetUI(), componentType);
    }

    /**
     * Gets a query object for finding a component nested inside the given
     * component.
     *
     * <p>
     * Searches the same server-side component tree as {@link #find(Class)}, see
     * there for what that tree does not contain.
     *
     * @param <T>
     *            the type of the component(s) to search for
     * @param componentType
     *            the type of the component(s) to search for
     * @param fromThis
     *            component used as starting element for search.
     * @return a query object for finding components
     * @since 1.1
     */
    public <T extends Component> ComponentQuery<T> find(Class<T> componentType,
            Component fromThis) {
        return BrowserlessDSL.find(verifyAndGetUI(), componentType, fromThis);
    }

    /**
     * Gets a query object for finding a component inside the current view
     *
     * <p>
     * Searches the same server-side component tree as {@link #find(Class)}, see
     * there for what that tree does not contain.
     *
     * @param <T>
     *            the type of the component(s) to search for
     * @param componentType
     *            the type of the component(s) to search for
     * @return a query object for finding components
     * @since 1.1
     */
    public <T extends Component> ComponentQuery<T> findInView(
            Class<T> componentType) {
        return BrowserlessDSL.findView(verifyAndGetUI(), componentType);
    }

    /**
     * Gets a query object for finding a component inside the UI.
     *
     * @param <T>
     *            the type of the component(s) to search for
     * @param componentType
     *            the type of the component(s) to search for
     * @return a query object for finding components
     * @deprecated since 1.1, for removal in 26.0; use {@link #find(Class)}
     *             instead.
     */
    @Deprecated(since = "1.1", forRemoval = true)
    public <T extends Component> ComponentQuery<T> $(Class<T> componentType) {
        return find(componentType);
    }

    /**
     * Gets a query object for finding a component nested inside the given
     * component.
     *
     * @param <T>
     *            the type of the component(s) to search for
     * @param componentType
     *            the type of the component(s) to search for
     * @param fromThis
     *            component used as starting element for search.
     * @return a query object for finding components
     * @deprecated since 1.1, for removal in 26.0; use
     *             {@link #find(Class, Component)} instead.
     */
    @Deprecated(since = "1.1", forRemoval = true)
    public <T extends Component> ComponentQuery<T> $(Class<T> componentType,
            Component fromThis) {
        return find(componentType, fromThis);
    }

    /**
     * Gets a query object for finding a component inside the current view.
     *
     * @param <T>
     *            the type of the component(s) to search for
     * @param componentType
     *            the type of the component(s) to search for
     * @return a query object for finding components
     * @deprecated since 1.1, for removal in 26.0; use
     *             {@link #findInView(Class)} instead.
     */
    @Deprecated(since = "1.1", forRemoval = true)
    public <T extends Component> ComponentQuery<T> $view(
            Class<T> componentType) {
        return findInView(componentType);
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
    protected static void roundTrip() {
        BrowserlessDSL.roundTrip(UI.getCurrent());
    }

    /**
     * Processes all pending Signals tasks with a default max wait time of 100
     * milliseconds. This is a convenience method for tests that need to wait
     * for asynchronous Signal effects to complete.
     *
     * <p>
     * When Signals are triggered from background threads or non-UI contexts,
     * their effects are enqueued to simulate asynchronous processing. This
     * method allows tests to flush and execute all such pending tasks
     * synchronously, ensuring deterministic behavior in unit tests. Tasks that
     * are already queued are also run by every round trip, such as
     * {@link #roundTrip()} or a component lookup; this method is needed to wait
     * for tasks of background work that has not finished yet, or to run the
     * queue without a round trip.
     *
     * <p>
     * If any {@link VaadinSession} lock is held by the current thread, it is
     * temporarily released during the wait to allow background threads to
     * acquire the lock and enqueue tasks.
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
     * runPendingSignalsTasks();
     * assertTrue(operation.result().join().successful());
     * }</pre>
     *
     * @return {@code true} if any pending Signals tasks were processed.
     * @see #runPendingSignalsTasks(long, TimeUnit)
     * @see TestSignalEnvironment#runPendingTasks(long, TimeUnit)
     */
    protected final boolean runPendingSignalsTasks() {
        return BrowserlessDSL.runPendingSignalsTasks(signalsTestEnvironment);
    }

    /**
     * Processes all pending Signals tasks, waiting up to the specified timeout
     * for tasks to arrive. This method is essential for testing asynchronous
     * Signal effects triggered from background threads or non-UI contexts.
     *
     * <p>
     * When Signals are triggered from background threads or non-UI contexts,
     * their effects are enqueued to simulate asynchronous processing. This
     * method allows tests to flush and execute all such pending tasks
     * synchronously, ensuring deterministic behavior in unit tests.
     *
     * <p>
     * The timeout applies only to waiting for the first task to arrive. Once
     * the first task is found, all remaining tasks in the queue are processed
     * immediately without additional waiting. If any {@link VaadinSession} lock
     * is held by the current thread, it is temporarily released during the wait
     * to allow background threads to acquire the lock and enqueue tasks.
     *
     * @param maxWaitTime
     *            the maximum time to wait for the first task to arrive in the
     *            given time unit. If &lt;= 0, returns immediately if no tasks
     *            are available.
     * @param unit
     *            the time unit of the timeout value
     * @return {@code true} if any pending Signals tasks were processed.
     * @see TestSignalEnvironment#runPendingTasks(long, TimeUnit)
     */
    protected final boolean runPendingSignalsTasks(long maxWaitTime,
            TimeUnit unit) {
        return BrowserlessDSL.runPendingSignalsTasks(signalsTestEnvironment,
                maxWaitTime, unit);
    }

    /*
     * Checks that the mock UI is available, otherwise fails fast with an
     * exception giving advices on possible causes of the problem.
     *
     * Principal cause for having a null UI is that the test extends the wrong
     * base class for the current configuration.
     *
     */
    private UI verifyAndGetUI() {
        UI ui = UI.getCurrent();
        if (ui == null) {
            String message = "Test Vaadin environment is not initialized correctly. "
                    + "This may happen when the test is extending the wrong base class for the testing engine in use. "
                    + "Current test class is expected to run with "
                    + testingEngine() + ".";
            throw new BrowserlessTestSetupException(message);
        }
        return ui;
    }

    /**
     * Gets the name of the Test Engine that is able to run the base class
     * implementation.
     *
     * The Test Engine name is reported in the exception thrown when the Vaadin
     * environment is not set up correctly.
     *
     * @return name of the Test Engine.
     */
    protected abstract String testingEngine();

}
