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
package com.vaadin.browserless.internal;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import com.vaadin.browserless.ComponentQuery;
import com.vaadin.browserless.ExecutedJavaScript;
import com.vaadin.browserless.JavaScriptDispatcher;
import com.vaadin.browserless.TestSignalEnvironment;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasElement;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.KeyModifier;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.router.HasUrlParameter;
import com.vaadin.flow.router.NotFoundException;
import com.vaadin.flow.router.RouteParameters;

/**
 * Shared DSL logic for browserless testing. All methods are static utilities
 * that take a {@link UI} parameter, so callers can supply the UI from
 * thread-locals or from a stored reference as appropriate.
 * <p>
 * For internal use only. May be renamed or removed in a future release.
 */
public final class BrowserlessDSL {

    private BrowserlessDSL() {
    }

    /**
     * Navigates the UI to the given view class.
     *
     * @param <T>
     *            the view type
     * @param ui
     *            the UI to navigate, not {@literal null}
     * @param target
     *            the view class to navigate to
     * @return the view the UI navigated to
     * @throws IllegalArgumentException
     *             if the navigation ended up in another view
     */
    public static <T extends Component> T navigate(UI ui, Class<T> target) {
        ui.navigate(target);
        return validateNavigationTarget(ui, target);
    }

    /**
     * Navigates the UI to the given view class with a URL parameter.
     *
     * @param <C>
     *            the URL parameter type
     * @param <T>
     *            the view type
     * @param ui
     *            the UI to navigate, not {@literal null}
     * @param target
     *            the view class to navigate to
     * @param parameter
     *            the URL parameter of the view
     * @return the view the UI navigated to
     * @throws IllegalArgumentException
     *             if the navigation ended up in another view
     */
    public static <C, T extends Component & HasUrlParameter<C>> T navigate(
            UI ui, Class<T> target, C parameter) {
        ui.navigate(target, parameter);
        return validateNavigationTarget(ui, target);
    }

    /**
     * Navigates the UI to the given view class with route parameters.
     *
     * @param <T>
     *            the view type
     * @param ui
     *            the UI to navigate, not {@literal null}
     * @param target
     *            the view class to navigate to
     * @param parameters
     *            the route parameters of the view
     * @return the view the UI navigated to
     * @throws IllegalArgumentException
     *             if the navigation ended up in another view
     */
    public static <T extends Component> T navigate(UI ui, Class<T> target,
            Map<String, String> parameters) {
        ui.navigate(target, new RouteParameters(parameters));
        return validateNavigationTarget(ui, target);
    }

    /**
     * Navigates the UI to the given location.
     *
     * @param <T>
     *            the expected view type
     * @param ui
     *            the UI to navigate, not {@literal null}
     * @param location
     *            the location, which may carry a query string or a fragment
     * @param expectedTarget
     *            the view class the location is expected to lead to
     * @return the view the UI navigated to
     * @throws IllegalArgumentException
     *             if the navigation ended up in another view
     */
    public static <T extends Component> T navigate(UI ui, String location,
            Class<T> expectedTarget) {
        // UI.navigate parses a location that carries a query string or a
        // fragment, so a test can spell it the way the address bar does
        ui.navigate(location);
        return validateNavigationTarget(ui, expectedTarget);
    }

    // The reload recreates the UI on the current thread-locals, so the mock
    // page rejects a UI that is not the current one; the entry points activate
    // their window before getting here. The UI that replaces the reloaded one
    // is only reachable as the new current UI.
    /**
     * Reloads the page of the UI, which replaces the UI with a new one.
     *
     * @param ui
     *            the UI to reload, which has to be the current UI
     * @return the view of the new UI
     */
    public static HasElement reload(UI ui) {
        ui.getPage().reload();
        UI reloaded = UI.getCurrent();
        JavaScriptDispatcher.dispatch(reloaded);
        return getCurrentView(reloaded);
    }

    /**
     * Reloads the page of the UI, which replaces the UI with a new one, and
     * checks the view the new UI shows.
     *
     * @param <T>
     *            the expected view type
     * @param ui
     *            the UI to reload, which has to be the current UI
     * @param expectedTarget
     *            the view class the new UI is expected to show
     * @return the view of the new UI
     * @throws IllegalArgumentException
     *             if the new UI shows another view
     */
    public static <T extends Component> T reload(UI ui,
            Class<T> expectedTarget) {
        ui.getPage().reload();
        return validateNavigationTarget(UI.getCurrent(), expectedTarget);
    }

    /**
     * Finishes a navigation of the UI and checks the view it ended up in.
     *
     * @param <T>
     *            the expected view type
     * @param ui
     *            the UI that navigated, not {@literal null}
     * @param target
     *            the view class the navigation is expected to lead to
     * @return the view the UI shows
     * @throws IllegalArgumentException
     *             if the UI shows another view
     */
    public static <T extends Component> T validateNavigationTarget(UI ui,
            Class<T> target) {
        // A navigation ends with a response to the browser, which runs the
        // JavaScript the new view scheduled while it was built
        JavaScriptDispatcher.dispatch(ui);
        HasElement currentView = getCurrentView(ui);
        if (!target.isAssignableFrom(currentView.getClass())) {
            if (currentView instanceof MockInternalSeverError) {
                System.err.println(
                        currentView.getElement().getProperty("stackTrace"));
            }
            String message = "Navigation resulted in unexpected class "
                    + currentView.getClass().getName() + " instead of "
                    + target.getName();
            if (currentView instanceof MockRouteNotFoundError notFound
                    && notFound.getCause() != null) {
                throw new IllegalArgumentException(
                        message + "\n" + describeRouteNotFound(notFound),
                        notFound.getCause());
            }
            throw new IllegalArgumentException(message);
        }
        return target.cast(currentView);
    }

    // Flow routes a NotFoundException thrown while creating the view, such as
    // the one a RouterLink to an unregistered target throws, to the same error
    // view as a missing route. The exception Flow caught then wraps the
    // view's own failure, which is dug out to name the actual missing target.
    private static String describeRouteNotFound(
            MockRouteNotFoundError notFound) {
        Throwable caught = notFound.getCause().getCause();
        NotFoundException innermost = null;
        Set<Throwable> visited = Collections
                .newSetFromMap(new IdentityHashMap<>());
        Throwable t = caught == null ? null : caught.getCause();
        while (t != null && visited.add(t)) {
            if (t instanceof NotFoundException nfe) {
                innermost = nfe;
            }
            t = t.getCause();
        }
        if (innermost == null) {
            return notFound.getCause().getMessage();
        }
        return "The view threw " + innermost.getClass().getName() + ": "
                + innermost.getMessage()
                + "\nIf a RouterLink or another route lookup in the view threw"
                + " it, its target is not a registered route. Make sure the"
                + " test discovers the target, for example by adding its"
                + " package to @ViewPackages.";
    }

    /**
     * Gets everything sent to the browser of the UI since it was created.
     *
     * @param ui
     *            the UI, created by the mocked environment
     * @return the capture of the UI, not {@literal null}
     * @throws IllegalStateException
     *             if the UI was not created by the mocked environment
     */
    public static ExecutedJavaScript getExecutedJavaScript(UI ui) {
        return BrowserlessInternals.access().getUICapture(ui);
    }

    /**
     * Gets the view the UI shows.
     *
     * @param ui
     *            the UI, not {@literal null}
     * @return the current view
     */
    public static HasElement getCurrentView(UI ui) {
        return ui.getInternals().getActiveRouterTargetsChain().get(0);
    }

    /**
     * Starts a query for components of the given type in the UI.
     *
     * @param <T>
     *            the component type
     * @param ui
     *            the UI to search
     * @param componentType
     *            the component type to look for
     * @return the query
     */
    public static <T extends Component> ComponentQuery<T> find(UI ui,
            Class<T> componentType) {
        return new ComponentQuery<>(componentType);
    }

    /**
     * Starts a query for components of the given type inside a component.
     *
     * @param <T>
     *            the component type
     * @param ui
     *            the UI to search
     * @param componentType
     *            the component type to look for
     * @param fromThis
     *            the component to search inside
     * @return the query
     */
    public static <T extends Component> ComponentQuery<T> find(UI ui,
            Class<T> componentType, Component fromThis) {
        return new ComponentQuery<>(componentType).from(fromThis);
    }

    /**
     * Starts a query for components of the given type inside the view the UI
     * shows.
     *
     * @param <T>
     *            the component type
     * @param ui
     *            the UI to search
     * @param componentType
     *            the component type to look for
     * @return the query
     */
    public static <T extends Component> ComponentQuery<T> findView(UI ui,
            Class<T> componentType) {
        Component viewComponent = getCurrentView(ui).getElement().getComponent()
                .orElseThrow(() -> new AssertionError(
                        "Cannot get Component instance for current view"));
        return new ComponentQuery<>(componentType).from(viewComponent);
    }

    /**
     * Fires a keyboard shortcut in the UI, on the modal component when the UI
     * has one.
     *
     * @param ui
     *            the UI, not {@literal null}
     * @param key
     *            the key of the shortcut
     * @param modifiers
     *            the modifier keys of the shortcut
     */
    public static void fireShortcut(UI ui, Key key, KeyModifier... modifiers) {
        if (ui.hasModalComponent()) {
            Shortcuts._fireShortcut(ui.getInternals().getActiveModalComponent(),
                    key, modifiers);
        } else {
            Shortcuts.fireShortcut(key, modifiers);
        }
    }

    /**
     * Simulates a round trip to the browser of the UI.
     *
     * @param ui
     *            the UI, not {@literal null}
     */
    public static void roundTrip(UI ui) {
        // Runs the UI.access() queue, the beforeClientResponse callbacks and
        // the closed dialog cleanup, the same round trip a component lookup
        // performs before it searches the tree
        MockVaadin.clientRoundtrip();
        ui.getInternals().getStateTree().collectChanges(nodeChange -> {
        });
        JavaScriptDispatcher.dispatch(ui);
    }

    /**
     * Runs the pending signal tasks, until no new task arrives within 100
     * milliseconds.
     *
     * @param signalsTestEnvironment
     *            the signal environment, or {@literal null} when none is
     *            registered
     * @return whether any task ran
     */
    public static boolean runPendingSignalsTasks(
            TestSignalEnvironment signalsTestEnvironment) {
        return runPendingSignalsTasks(signalsTestEnvironment, 100,
                TimeUnit.MILLISECONDS);
    }

    /**
     * Runs the pending signal tasks, until no new task arrives within the given
     * time.
     *
     * @param signalsTestEnvironment
     *            the signal environment, or {@literal null} when none is
     *            registered
     * @param maxWaitTime
     *            the longest time to wait for the next task
     * @param unit
     *            the unit of the wait time
     * @return whether any task ran
     */
    public static boolean runPendingSignalsTasks(
            TestSignalEnvironment signalsTestEnvironment, long maxWaitTime,
            TimeUnit unit) {
        if (signalsTestEnvironment != null) {
            return signalsTestEnvironment.runPendingTasks(maxWaitTime, unit);
        }
        return false;
    }
}
