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

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import com.vaadin.browserless.internal.MockVaadin;
import com.vaadin.browserless.internal.RouteDiscovery;
import com.vaadin.browserless.internal.Routes;
import com.vaadin.browserless.internal.TesterRegistry;
import com.vaadin.browserless.internal.UIFactory;
import com.vaadin.browserless.mocks.MockVaadinServlet;
import com.vaadin.browserless.mocks.MockedUI;
import com.vaadin.experimental.Feature;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.server.VaadinRequest;
import com.vaadin.flow.server.VaadinService;
import com.vaadin.flow.server.VaadinServlet;
import com.vaadin.flow.server.VaadinServletService;
import com.vaadin.flow.server.VaadinSession;

/**
 * Application-level context for multi-user browserless testing.
 * <p>
 * Manages a shared {@link VaadinServletService} and servlet that are shared
 * across all users and their windows. This models the application level of the
 * Vaadin hierarchy: one application contains multiple user sessions, each with
 * multiple UI instances (browser windows).
 * <p>
 * Instances of this class are <strong>thread-affine</strong>: they must be
 * created, used, and closed on the same thread. The active context is held in a
 * {@link ThreadLocal} and is not visible to other threads. This class is not
 * safe for concurrent access from multiple threads; driving the same context
 * from parallel test threads is unsupported.
 * <p>
 * This base class is unsecured: it has no {@link SecurityContextHandler}. For
 * multi-user security isolation, configure a handler via
 * {@link Builder#withSecurityContextHandler(SecurityContextHandler)} — the
 * builder transitions to {@link SecuredBrowserlessApplicationContext.Builder}
 * and {@link SecuredBrowserlessApplicationContext.Builder#build() build()}
 * returns the typed {@link SecuredBrowserlessApplicationContext}, which exposes
 * credential-aware {@code newUser(...)} overloads. Framework-specific modules
 * (Spring, Quarkus) provide convenience factory methods for both paths.
 * <p>
 * <strong>Session locking.</strong> A user's
 * {@link com.vaadin.flow.server.VaadinSession} lock is held only while one of
 * that user's windows is active, the way a real request holds only the lock of
 * its own session:
 * <ul>
 * <li>Application code running in one user's window that changes another user's
 * UI directly fails, as it does in a running application. Use
 * {@link com.vaadin.flow.component.UI#access(com.vaadin.flow.server.Command)
 * UI.access()} for such changes. As in a development-mode server, the failure
 * is an {@link IllegalStateException} with the message "Cannot access state in
 * VaadinSession or UI without locking the session".</li>
 * <li>A {@code UI.access()} command for another user's UI runs at once on the
 * calling thread, with that user's session and UI current, because nothing else
 * holds that session's lock. As in a running application, an exception thrown
 * by such a command goes to that session's
 * {@link com.vaadin.flow.server.ErrorHandler} and is only logged by the default
 * one; it does not fail the test.</li>
 * <li>Switching to another user's window, or closing the active window,
 * releases the outgoing session's lock and runs the commands still queued for
 * it. Switching then takes the incoming session's lock. Switching between
 * windows of the same user keeps the lock. As with the commands run before a
 * component lookup, an exception thrown by a queued command fails the test. A
 * switch rethrows it at once and leaves the outgoing session locked; a close
 * completes first and then rethrows it.</li>
 * <li>Switching to another user's window, or closing a window, a user or the
 * application context, from inside a {@code UI.access()} command of the active
 * user fails with an {@link IllegalStateException} and changes nothing, because
 * Flow still holds that session's lock while the command runs. If the test
 * itself locks the active user's session once more, a switch releases only its
 * own hold, and the queued commands run when the test releases its. An
 * exception from them then goes to the session's
 * {@link com.vaadin.flow.server.ErrorHandler}, as with any plain
 * {@code unlock()}. To have it fail the test, call
 * {@link MockVaadin#runUIQueue(boolean, com.vaadin.flow.server.VaadinSession)
 * MockVaadin.runUIQueue(false, session)} for that session after the switch,
 * before releasing the extra hold.</li>
 * <li>A test that changes a component of another user directly has to activate
 * one of that user's windows first, for example with
 * {@link BrowserlessUIContext#activate()}.</li>
 * </ul>
 *
 * <pre>
 * var app = BrowserlessApplicationContext.create(MyView.class);
 * var user1 = app.newUser();
 * var window1 = user1.newWindow();
 * window1.navigate(MyView.class);
 * // ...
 * app.close();
 * </pre>
 *
 * @see BrowserlessUserContext
 * @see BrowserlessUIContext
 * @see SecuredBrowserlessApplicationContext
 * @since 1.1
 */
public class BrowserlessApplicationContext implements AutoCloseable {

    private final VaadinServletService service;
    private final UIFactory uiFactory;
    private final List<Runnable> closeHooks;
    private final List<BrowserlessUserContext> users = new ArrayList<>();
    private TestSignalEnvironment signalsTestEnvironment;
    private RequestContextHandler requestContextHandler;
    private boolean sessionLockIsolation = true;
    private BrowserlessUserContext sessionLockHolder;
    private int closeDepth;
    private Throwable deferredCloseFailure;
    private boolean closed;
    // Set for forComponent(...) contexts, which BrowserlessUIContext.close()
    // tears down together with their window.
    private boolean closesWithWindow;

    BrowserlessApplicationContext(VaadinServletService service,
            UIFactory uiFactory, List<Runnable> closeHooks) {
        this.service = service;
        this.uiFactory = uiFactory;
        this.closeHooks = closeHooks;
        // Always-on Signals support, mirroring BaseBrowserlessTest. Registered
        // here so it covers session-init listeners fired by
        // BrowserlessUserContext.
        this.signalsTestEnvironment = TestSignalEnvironment.register();
    }

    /**
     * Creates a plain Java application context, scanning the given packages for
     * {@code @Route}-annotated views.
     *
     * @param viewPackages
     *            package names to scan for views; an empty array falls back to
     *            a full classpath scan
     * @return a new application context
     */
    public static BrowserlessApplicationContext create(String... viewPackages) {
        return new Builder().withViewPackages(viewPackages).build();
    }

    /**
     * Creates a plain Java application context, scanning the packages of the
     * given classes for {@code @Route}-annotated views.
     *
     * @param viewPackageClasses
     *            classes whose packages should be scanned for views
     * @return a new application context
     */
    public static BrowserlessApplicationContext create(
            Class<?>... viewPackageClasses) {
        return new Builder().withViewPackages(viewPackageClasses).build();
    }

    /**
     * Creates a plain Java application context, applying the given configurer
     * to a fresh builder before {@link Builder#build() building} it. The
     * configurer cannot be {@code null}; pass {@link UnaryOperator#identity()}
     * to accept all defaults.
     *
     * @param configurer
     *            builder configurer
     * @return a new application context
     */
    public static BrowserlessApplicationContext create(
            UnaryOperator<Builder> configurer) {
        Objects.requireNonNull(configurer, "configurer must not be null");
        return configurer.apply(new Builder()).build();
    }

    /**
     * Creates a credential-typed application context. The configurer must call
     * {@link Builder#withSecurityContextHandler(SecurityContextHandler)} on the
     * supplied builder so that it returns a
     * {@link SecuredBrowserlessApplicationContext.Builder} carrying the
     * required handler.
     * <p>
     * Using a separate method name rather than an overload of
     * {@link #create(UnaryOperator)} is intentional: Java overload resolution
     * cannot disambiguate two lambdas whose parameter types share the
     * {@link Function} erasure.
     *
     * @param <C>
     *            the credentials type
     * @param configurer
     *            builder configurer that installs a security handler and
     *            returns the resulting secured builder
     * @return a new credential-aware application context
     */
    public static <C> SecuredBrowserlessApplicationContext<C> createSecured(
            Function<Builder, SecuredBrowserlessApplicationContext.Builder<C>> configurer) {
        Objects.requireNonNull(configurer, "configurer must not be null");
        return configurer.apply(new Builder()).build();
    }

    /**
     * Creates a self-contained application context for ad-hoc testing of a
     * single component, without requiring a {@code @Route} view. No route
     * discovery is performed (see {@link Builder#withoutRoutes()}), so creation
     * skips the classpath scan and the component is the sole content of each
     * window's UI.
     * <p>
     * The given factory is invoked <strong>once per window</strong>: each
     * {@code newUser().newWindow()} call attaches a freshly produced component
     * to that window's UI. The factory runs from {@code UI.init()}, after the
     * Vaadin thread-locals ({@link com.vaadin.flow.component.UI}, session,
     * security context) are installed, so a component whose constructor reads
     * {@code UI.getCurrent()} observes the live environment. Supply a factory
     * that returns a new instance per call if you intend to open more than one
     * window; reusing a single instance across windows re-parents it and leaves
     * the earlier window empty.
     * <p>
     * The returned context closes itself when one of its windows is closed, so
     * a single try-with-resources — on the returned context, or on the window
     * via {@link BrowserlessUIContext#forComponent(Component)} — tears
     * everything down.
     *
     * @param componentFactory
     *            supplies the component to attach to each window; must not be
     *            {@code null}
     * @return a new self-closing application context with no routes
     * @throws NullPointerException
     *             if {@code componentFactory} is {@code null}
     */
    public static BrowserlessApplicationContext forComponent(
            Supplier<Component> componentFactory) {
        return forComponent(BrowserlessConfiguration.empty(), componentFactory);
    }

    /**
     * Creates a self-contained application context for ad-hoc testing of a
     * single component, applying the given custom Vaadin configuration
     * (application properties, feature flags, lookup services) to the mocked
     * environment. Behaves like {@link #forComponent(Supplier)} otherwise.
     *
     * <pre>
     * var configuration = BrowserlessConfiguration.builder()
     *         .withFeatureFlags("myExperimentalFeature").build();
     * try (var app = BrowserlessApplicationContext.forComponent(configuration,
     *         MyForm::new)) {
     *     var window = app.newUser().newWindow();
     *     // ...
     * }
     * </pre>
     *
     * @param configuration
     *            the configuration to apply; must not be {@code null}
     * @param componentFactory
     *            supplies the component to attach to each window; must not be
     *            {@code null}
     * @return a new self-closing application context with no routes
     * @throws NullPointerException
     *             if {@code configuration} or {@code componentFactory} is
     *             {@code null}
     * @see Builder#withConfiguration(BrowserlessConfiguration)
     * @since 25.4
     */
    public static BrowserlessApplicationContext forComponent(
            BrowserlessConfiguration configuration,
            Supplier<Component> componentFactory) {
        Objects.requireNonNull(componentFactory,
                "componentFactory must not be null");
        Objects.requireNonNull(configuration, "configuration must not be null");
        UIFactory uiFactory = () -> new MockedUI() {
            // Build the component from UI.init() rather than an attach
            // listener: init() runs from UI.doInit() after the current
            // UI/session are set, so a component whose constructor reads
            // UI.getCurrent() observes the live instance. withoutRoutes()
            // guarantees no initial navigate("") will later replace it.
            @Override
            protected void init(VaadinRequest request) {
                add(componentFactory.get());
            }
        };
        BrowserlessApplicationContext app = create(b -> b.withoutRoutes()
                .withConfiguration(configuration).withUIFactory(uiFactory));
        app.closesWithWindow = true;
        return app;
    }

    /**
     * Creates a new user context representing an anonymous user session.
     * <p>
     * When a {@link SecurityContextHandler} is configured (on a
     * {@link SecuredBrowserlessApplicationContext}), the handler is asked to
     * install its anonymous-equivalent state (e.g. Spring sets an
     * {@code AnonymousAuthenticationToken}). On this unsecured base class no
     * security setup is performed.
     *
     * @return the new user context
     * @throws IllegalStateException
     *             if this context has been closed
     */
    public BrowserlessUserContext newUser() {
        return newUserInternal(null);
    }

    BrowserlessUserContext newUserInternal(Object credentials) {
        checkNotClosed();
        var user = new BrowserlessUserContext(this, credentials);
        users.add(user);
        return user;
    }

    /**
     * Closes this application context and all its user contexts.
     * <p>
     * Closes every {@link BrowserlessUserContext} created by this application
     * (which in turn closes their windows), fires service destroy listeners,
     * and resets the {@link VaadinService} thread-local. This method is
     * idempotent: subsequent invocations have no effect.
     */
    @Override
    public void close() {
        runClose(this::closeNow);
    }

    private void closeNow() {
        if (closed) {
            return;
        }
        checkNotRunningQueuedCommand();
        closed = true;
        // A user's close fails when a UI.access() command queued for its
        // session throws. The global state below must still be released, or
        // e.g. the signals test environment stays registered for later tests.
        Throwable usersFailure = null;
        try {
            // Pending effects run while the windows are still open
            if (signalsTestEnvironment != null) {
                // Run the queued commands before the signal tasks do: these
                // release the session lock with a plain unlock(), which only
                // logs a failing command.
                if (sessionLockHolder != null) {
                    runQueuedCommands(sessionLockHolder.getSession());
                }
                signalsTestEnvironment.runRemainingTasks();
            }
            // Every user is closed even when one fails, so that no session
            // is left undestroyed or locked
            Throwable userFailure = null;
            for (var user : users) {
                try {
                    user.close();
                } catch (Throwable t) {
                    if (userFailure == null) {
                        userFailure = t;
                    } else {
                        userFailure.addSuppressed(t);
                    }
                }
            }
            if (userFailure != null) {
                BrowserlessApplicationContext
                        .<RuntimeException> sneakyThrow(userFailure);
            }
        } catch (Throwable t) {
            usersFailure = t;
            throw t;
        } finally {
            users.clear();
            try {
                MockVaadin.fireServiceDestroy(service);
            } finally {
                // Unregistering runs what the windows and the destroy
                // listeners queued while closing, on this thread
                if (signalsTestEnvironment != null) {
                    signalsTestEnvironment.unregister();
                    signalsTestEnvironment = null;
                }
            }
            VaadinService.setCurrent(null);
            List<RuntimeException> hookFailures = new ArrayList<>();
            for (Runnable hook : closeHooks) {
                try {
                    hook.run();
                } catch (RuntimeException e) {
                    hookFailures.add(e);
                }
            }
            if (usersFailure != null) {
                hookFailures.forEach(usersFailure::addSuppressed);
            } else if (!hookFailures.isEmpty()) {
                RuntimeException aggregate = new RuntimeException(
                        "One or more close hooks failed");
                hookFailures.forEach(aggregate::addSuppressed);
                throw aggregate;
            }
        }
    }

    VaadinServletService getService() {
        return service;
    }

    UIFactory getUIFactory() {
        return uiFactory;
    }

    boolean closesWithWindow() {
        return closesWithWindow;
    }

    TestSignalEnvironment getSignalsTestEnvironment() {
        return signalsTestEnvironment;
    }

    /**
     * Returns the configured security context handler, or {@code null} when
     * unsecured. Overridden by {@link SecuredBrowserlessApplicationContext} to
     * return its typed, non-null handler.
     */
    SecurityContextHandler<?> getSecurityContextHandler() {
        return null;
    }

    /**
     * Returns the configured request context handler, or {@code null} when none
     * is wired. Set by the framework integration (e.g. Spring) so that
     * framework-managed request/session scopes resolve per user.
     */
    RequestContextHandler getRequestContextHandler() {
        return requestContextHandler;
    }

    void setRequestContextHandler(RequestContextHandler handler) {
        this.requestContextHandler = handler;
    }

    boolean isSessionLockIsolation() {
        return sessionLockIsolation;
    }

    void setSessionLockIsolation(boolean sessionLockIsolation) {
        this.sessionLockIsolation = sessionLockIsolation;
    }

    /**
     * Makes the given user's session the only one whose lock the current thread
     * holds, as if a request for that user had started. Releasing the
     * previously held lock runs the commands queued for that session with
     * {@code UI.access()}, like the end of a real request does; if one of them
     * throws, the exception is rethrown and the previously held lock is kept.
     * Passing {@code null} releases the held lock without taking another one.
     * Does nothing when session lock isolation has been turned off, because
     * then every session stays locked for its whole lifetime.
     *
     * @param user
     *            the user whose session lock to hold, or {@code null} to hold
     *            none
     * @throws IllegalStateException
     *             if called from a {@code UI.access()} command of the
     *             previously held session, see
     *             {@link #checkNotRunningQueuedCommand()}
     */
    void holdSessionLock(BrowserlessUserContext user) {
        if (!sessionLockIsolation || sessionLockHolder == user) {
            return;
        }
        BrowserlessUserContext previous = sessionLockHolder;
        if (previous != null) {
            VaadinSession outgoing = previous.getSession();
            checkNotRunningQueuedCommand();
            // If test code holds the lock once more, unlock() below releases
            // only this method's hold, and the commands run when the test
            // releases its own.
            runQueuedCommands(outgoing);
        }
        sessionLockHolder = null;
        try {
            if (previous != null) {
                previous.getSession().unlock();
            }
        } finally {
            if (user != null) {
                user.getSession().lock();
                sessionLockHolder = user;
            }
        }
    }

    /**
     * Runs the {@code UI.access()} commands queued for the given session, so
     * that a failing command fails the test. A plain unlock(), or Flow's
     * {@code UI.close()}, would hand it to the session's ErrorHandler, which
     * only logs it. Does nothing unless the calling thread holds the session's
     * lock exactly once, as the commands can only run when it is released.
     * Within a close, a failure is rethrown when the outermost close ends.
     *
     * @param session
     *            the session whose queued commands to run
     */
    void runQueuedCommands(VaadinSession session) {
        if (((ReentrantLock) session.getLockInstance()).getHoldCount() != 1) {
            return;
        }
        try {
            MockVaadin.runUIQueue(false, session);
        } catch (Throwable t) {
            handleQueuedCommandFailure(t);
        }
    }

    /**
     * Fails if the current thread runs a {@code UI.access()} command of the
     * session whose lock is held. Flow runs such commands while it still holds
     * that lock, so it cannot be handed over to another user, and a close would
     * be left half done.
     *
     * @throws IllegalStateException
     *             if called from such a command
     */
    void checkNotRunningQueuedCommand() {
        if (sessionLockIsolation && sessionLockHolder != null && MockVaadin
                .isRunningUIQueue(sessionLockHolder.getSession())) {
            throw new IllegalStateException(
                    "Cannot switch to another user's window or close a "
                            + "window, user or application context from a "
                            + "UI.access() command. Do it after the command "
                            + "has run.");
        }
    }

    private void handleQueuedCommandFailure(Throwable failure) {
        if (closeDepth == 0) {
            BrowserlessApplicationContext
                    .<RuntimeException> sneakyThrow(failure);
        }
        // Finish the close first, so that no window or session is left half
        // closed, and rethrow when the outermost close ends.
        if (deferredCloseFailure == null) {
            deferredCloseFailure = failure;
        } else {
            deferredCloseFailure.addSuppressed(failure);
        }
    }

    /**
     * Runs a close of this application context, one of its users or one of
     * their windows. An exception from a {@code UI.access()} command that runs
     * while a session lock is released during the close does not stop it; it is
     * rethrown once the outermost close has completed.
     *
     * @param close
     *            the close to run
     */
    void runClose(Runnable close) {
        closeDepth++;
        Throwable failure = null;
        try {
            close.run();
        } catch (Throwable t) {
            failure = t;
            throw t;
        } finally {
            closeDepth--;
            if (closeDepth == 0 && deferredCloseFailure != null) {
                Throwable deferred = deferredCloseFailure;
                deferredCloseFailure = null;
                if (failure != null) {
                    failure.addSuppressed(deferred);
                } else {
                    BrowserlessApplicationContext
                            .<RuntimeException> sneakyThrow(deferred);
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> void sneakyThrow(Throwable t)
            throws T {
        throw (T) t;
    }

    void checkNotClosed() {
        if (closed) {
            throw new IllegalStateException(
                    "BrowserlessApplicationContext is already closed");
        }
    }

    /**
     * Builder for creating a customized {@link BrowserlessApplicationContext}.
     * <p>
     * Calling {@link #withSecurityContextHandler(SecurityContextHandler)}
     * transitions to a {@link SecuredBrowserlessApplicationContext.Builder}
     * whose {@link SecuredBrowserlessApplicationContext.Builder#build()
     * build()} returns the credential-typed
     * {@link SecuredBrowserlessApplicationContext}.
     */
    public static class Builder {

        private Routes routes;
        private BiFunction<Routes, UIFactory, VaadinServlet> servletFactory;
        private UIFactory uiFactory = () -> new MockedUI();
        private final BrowserlessConfiguration.Builder configuration = BrowserlessConfiguration
                .builder();
        private final Set<String> viewPackages = new LinkedHashSet<>();
        private final Set<String> componentTesterPackages = new LinkedHashSet<>();
        private final List<Runnable> closeHooks = new ArrayList<>();
        private RequestContextHandler requestContextHandler;
        private boolean sessionLockIsolation = true;

        /**
         * Creates a builder with no pre-seeded routes. Routes are derived from
         * the view packages configured on this builder (or from a full
         * classpath scan when none are configured) at {@link #build()} time.
         */
        public Builder() {
            this(null);
        }

        Builder(Routes routes) {
            this.routes = routes;
        }

        /**
         * Disables {@code @Route} discovery for this builder by seeding an
         * empty {@link Routes} instance. {@link #build()} then skips the
         * classpath scan entirely, which is the desired behaviour for ad-hoc
         * component testing where no routed views are needed. Any view packages
         * configured via {@link #withViewPackages} are ignored once this is set
         * (an explicit {@link Routes} instance always wins).
         *
         * @return this builder
         */
        public Builder withoutRoutes() {
            this.routes = new Routes();
            return this;
        }

        /**
         * Adds packages to scan for {@code @Route}-annotated views. Successive
         * calls accumulate. Ignored when this builder was created with an
         * explicit {@link Routes} instance.
         *
         * @param packages
         *            package names to scan
         * @return this builder
         * @throws NullPointerException
         *             if {@code packages} or any element is {@code null}
         */
        public Builder withViewPackages(String... packages) {
            Objects.requireNonNull(packages, "packages must not be null");
            for (String pkg : packages) {
                viewPackages.add(Objects.requireNonNull(pkg,
                        "package name must not be null"));
            }
            return this;
        }

        /**
         * Adds the packages of the given classes to the set of packages to scan
         * for {@code @Route}-annotated views. Successive calls accumulate.
         * Ignored when this builder was created with an explicit {@link Routes}
         * instance.
         *
         * @param classes
         *            classes whose packages should be scanned
         * @return this builder
         * @throws NullPointerException
         *             if {@code classes} or any element is {@code null}
         */
        public Builder withViewPackages(Class<?>... classes) {
            Objects.requireNonNull(classes, "classes must not be null");
            Stream.of(classes)
                    .map(c -> Objects
                            .requireNonNull(c, "class must not be null")
                            .getPackageName())
                    .forEach(viewPackages::add);
            return this;
        }

        /**
         * Adds packages to scan for {@link ComponentTester} implementations
         * annotated with {@link Tests}. Successive calls accumulate. Each
         * package is scanned at most once per JVM (see {@link TesterRegistry}).
         *
         * @param packages
         *            package names to scan for testers
         * @return this builder
         * @throws NullPointerException
         *             if {@code packages} or any element is {@code null}
         */
        public Builder withComponentTesterPackages(String... packages) {
            Objects.requireNonNull(packages, "packages must not be null");
            for (String pkg : packages) {
                componentTesterPackages.add(Objects.requireNonNull(pkg,
                        "package name must not be null"));
            }
            return this;
        }

        /**
         * Adds the packages of the given classes to the set of packages to scan
         * for {@link ComponentTester} implementations annotated with
         * {@link Tests}. Successive calls accumulate.
         *
         * @param classes
         *            classes whose packages should be scanned for testers
         * @return this builder
         * @throws NullPointerException
         *             if {@code classes} or any element is {@code null}
         */
        public Builder withComponentTesterPackages(Class<?>... classes) {
            Objects.requireNonNull(classes, "classes must not be null");
            Stream.of(classes)
                    .map(c -> Objects
                            .requireNonNull(c, "class must not be null")
                            .getPackageName())
                    .forEach(componentTesterPackages::add);
            return this;
        }

        /**
         * Sets the security context handler for multi-user auth isolation and
         * transitions to a credential-typed
         * {@link SecuredBrowserlessApplicationContext.Builder}. The base
         * builder's accumulated state (servlet factory, UI factory, lookup
         * services, close hooks) is carried over.
         *
         * @param <C>
         *            the credentials type accepted by the handler
         * @param handler
         *            the handler; must not be {@code null}
         * @return a secured builder configured with the given handler
         * @throws NullPointerException
         *             if {@code handler} is {@code null}
         */
        public <C> SecuredBrowserlessApplicationContext.Builder<C> withSecurityContextHandler(
                SecurityContextHandler<C> handler) {
            Objects.requireNonNull(handler, "handler must not be null");
            return new SecuredBrowserlessApplicationContext.Builder<>(this,
                    handler);
        }

        /**
         * Sets a custom servlet factory. The factory receives the routes and
         * the {@link UIFactory} configured via
         * {@link #withUIFactory(UIFactory)} (or its default), and must return a
         * fully configured {@link VaadinServlet}. Wiring the {@code UIFactory}
         * through the builder ensures the servlet uses the same factory as
         * {@link BrowserlessUIContext} window creation, so paths like the
         * legacy {@code afterSessionClose} session-recreation hook don't end up
         * producing UIs of a different type. When unset, a default servlet that
         * uses the configured {@code UIFactory} is created by {@link #build()}.
         *
         * @param factory
         *            the servlet factory
         * @return this builder
         * @throws NullPointerException
         *             if {@code factory} is {@code null}
         */
        public Builder withServletFactory(
                BiFunction<Routes, UIFactory, VaadinServlet> factory) {
            this.servletFactory = Objects.requireNonNull(factory);
            return this;
        }

        /**
         * Sets the UI factory used when creating UI instances for this
         * application's windows. Defaults to a factory producing
         * {@link MockedUI} instances.
         *
         * @param uiFactory
         *            the UI factory
         * @return this builder
         * @throws NullPointerException
         *             if {@code uiFactory} is {@code null}
         */
        public Builder withUIFactory(UIFactory uiFactory) {
            this.uiFactory = Objects.requireNonNull(uiFactory);
            return this;
        }

        /**
         * Adds the given Vaadin Lookup service classes to the set configured
         * for this builder. Successive calls accumulate; the builder starts
         * with an empty set. Calling with no arguments is a no-op.
         *
         * @param services
         *            the service implementation classes to add
         * @return this builder
         * @throws NullPointerException
         *             if {@code services} or any of its elements is
         *             {@code null}
         */
        public Builder withLookupServices(Class<?>... services) {
            configuration.withLookupServices(services);
            return this;
        }

        Set<Class<?>> getLookupServices() {
            return configuration.build().getLookupServices();
        }

        /**
         * Sets a Vaadin application property (init parameter) for this
         * application. A previously set value for the same name is replaced.
         *
         * @param name
         *            the property name; must not be {@code null}
         * @param value
         *            the property value; must not be {@code null}
         * @return this builder
         * @throws IllegalArgumentException
         *             if the name is blank or reserved by the browserless
         *             environment
         * @since 25.3
         */
        public Builder withApplicationProperty(String name, String value) {
            configuration.withApplicationProperty(name, value);
            return this;
        }

        /**
         * Sets Vaadin application properties (init parameters) for this
         * application. Previously set values for the same names are replaced.
         *
         * @param properties
         *            the properties to set; must not be {@code null}
         * @return this builder
         * @throws IllegalArgumentException
         *             if a name is blank or reserved by the browserless
         *             environment
         * @since 25.3
         */
        public Builder withApplicationProperties(
                Map<String, String> properties) {
            configuration.withApplicationProperties(properties);
            return this;
        }

        /**
         * Enables the given Vaadin feature flags for this application,
         * overriding the values potentially defined in the
         * {@literal vaadin-featureflags.properties} file or in system
         * properties.
         *
         * @param featureIds
         *            the identifiers of the features to enable; must not be
         *            {@code null}
         * @return this builder
         * @since 25.3
         */
        public Builder withFeatureFlags(String... featureIds) {
            configuration.withFeatureFlags(featureIds);
            return this;
        }

        /**
         * Enables the given Vaadin feature flags for this application,
         * overriding the values potentially defined in the
         * {@literal vaadin-featureflags.properties} file or in system
         * properties.
         *
         * @param features
         *            the features to enable; must not be {@code null}
         * @return this builder
         * @since 25.3
         */
        public Builder withFeatureFlags(Feature... features) {
            configuration.withFeatureFlags(features);
            return this;
        }

        /**
         * Enables or disables the given Vaadin feature flag for this
         * application, overriding the value potentially defined in the
         * {@literal vaadin-featureflags.properties} file or in system
         * properties.
         *
         * @param featureId
         *            the identifier of the feature; must not be {@code null}
         * @param enabled
         *            {@code true} to enable the feature, {@code false} to
         *            disable it
         * @return this builder
         * @since 25.3
         */
        public Builder withFeatureFlag(String featureId, boolean enabled) {
            configuration.withFeatureFlag(featureId, enabled);
            return this;
        }

        /**
         * Enables or disables the given Vaadin feature flag for this
         * application, overriding the value potentially defined in the
         * {@literal vaadin-featureflags.properties} file or in system
         * properties.
         *
         * @param feature
         *            the feature; must not be {@code null}
         * @param enabled
         *            {@code true} to enable the feature, {@code false} to
         *            disable it
         * @return this builder
         * @since 25.3
         */
        public Builder withFeatureFlag(Feature feature, boolean enabled) {
            configuration.withFeatureFlag(feature, enabled);
            return this;
        }

        /**
         * Applies the given custom Vaadin configuration to this builder,
         * replacing previously set entries with the same names.
         * <p>
         * Useful to reuse a configuration declared with
         * {@link BrowserlessTestConfig} on a test class:
         *
         * <pre>
         * BrowserlessApplicationContext.create(b -&gt; b.withViewPackages(MyView.class)
         *         .withConfiguration(BrowserlessConfiguration.from(getClass())));
         * </pre>
         *
         * @param testConfiguration
         *            the configuration to apply; must not be {@code null}
         * @return this builder
         * @since 25.3
         */
        public Builder withConfiguration(
                BrowserlessConfiguration testConfiguration) {
            configuration.withConfiguration(testConfiguration);
            return this;
        }

        /**
         * Sets the request context handler used to bind each user's request as
         * the active framework request context (e.g. Spring's
         * {@code RequestContextHolder}) so request/session-scoped beans resolve
         * per user. Wired automatically by framework integrations; not part of
         * the public configuration surface.
         */
        Builder withRequestContextHandler(RequestContextHandler handler) {
            this.requestContextHandler = handler;
            return this;
        }

        RequestContextHandler requestContextHandler() {
            return requestContextHandler;
        }

        /**
         * Sets whether a user's {@link com.vaadin.flow.server.VaadinSession}
         * lock is held only while one of that user's windows is active, as
         * described in {@link BrowserlessApplicationContext}. Enabled by
         * default. Passing {@code false} makes the test thread hold the lock of
         * every user's session for the session's whole lifetime, so application
         * code that changes another user's UI without
         * {@link com.vaadin.flow.component.UI#access(com.vaadin.flow.server.Command)
         * UI.access()} passes in a test even though it fails in a running
         * application.
         *
         * @param sessionLockIsolation
         *            {@code true} to hold a session lock only while one of its
         *            user's windows is active, {@code false} to keep every
         *            session locked
         * @return this builder
         * @deprecated session lock isolation is enabled by default and
         *             disabling it is meant only as a temporary way to keep
         *             existing tests running. A test that fails with it enabled
         *             usually changes another user's UI without
         *             {@code UI.access()}: fix the application code, or
         *             activate that user's window first if the test changes it
         *             directly. If the failure looks wrong, report an issue.
         * @since 25.4
         */
        @Deprecated(since = "25.4")
        public Builder withSessionLockIsolation(boolean sessionLockIsolation) {
            this.sessionLockIsolation = sessionLockIsolation;
            return this;
        }

        boolean sessionLockIsolation() {
            return sessionLockIsolation;
        }

        /**
         * Registers a hook to be invoked when the built application context is
         * closed.
         * <p>
         * Hooks run in registration order, after users and the Vaadin service
         * have been torn down, exactly once (subsequent {@code close()} calls
         * are no-ops). They are intended for releasing framework-specific state
         * attached during context creation — for example, Spring's
         * lookup-initializer ThreadLocal. A throwing hook does not prevent the
         * remaining hooks from running; any thrown {@link RuntimeException}s
         * are collected and surfaced from {@code close()} as a single
         * {@link RuntimeException} with the originals attached as suppressed
         * exceptions.
         *
         * @param hook
         *            the hook to register; must not be {@code null}
         * @return this builder
         * @throws NullPointerException
         *             if {@code hook} is {@code null}
         */
        public Builder withCloseHook(Runnable hook) {
            this.closeHooks.add(Objects.requireNonNull(hook));
            return this;
        }

        /**
         * Builds the application context.
         *
         * @return a new application context
         */
        public BrowserlessApplicationContext build() {
            BrowserlessApplicationContext context = new BrowserlessApplicationContext(
                    buildService(), uiFactory, buildCloseHooks());
            context.setRequestContextHandler(requestContextHandler);
            context.setSessionLockIsolation(sessionLockIsolation);
            return context;
        }

        VaadinServletService buildService() {
            if (!componentTesterPackages.isEmpty()) {
                TesterRegistry.registerPackages(
                        componentTesterPackages.toArray(String[]::new));
            }
            Routes resolvedRoutes = routes != null ? routes
                    : RouteDiscovery.discover(viewPackages);
            VaadinServlet servlet = servletFactory != null
                    ? servletFactory.apply(resolvedRoutes, uiFactory)
                    : new MockVaadinServlet(resolvedRoutes, uiFactory);
            return MockVaadin.setupServlet(servlet, Set.of(),
                    configuration.build());
        }

        UIFactory uiFactory() {
            return uiFactory;
        }

        List<Runnable> buildCloseHooks() {
            return List.copyOf(closeHooks);
        }
    }
}
