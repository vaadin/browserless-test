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
package com.vaadin.flow.component.routerlink;

import java.net.URI;
import java.util.Map;
import java.util.Optional;

import com.vaadin.browserless.ComponentTester;
import com.vaadin.browserless.Tests;
import com.vaadin.browserless.internal.ClientDomEvent;
import com.vaadin.browserless.internal.Utils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasElement;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.RouteConfiguration;
import com.vaadin.flow.router.RouterLink;

/**
 *
 * Tester for RouterLink components.
 *
 * @param <T>
 *            component type
 * @since 1.0
 */
@Tests(RouterLink.class)
public class RouterLinkTester<T extends RouterLink> extends ComponentTester<T> {

    // The native event properties of a plain left click, matching the data
    // Clickable.click() sends
    private static final Map<String, Object> LEFT_CLICK = Map.of("button", 0,
            "detail", 1, "screenX", 0, "screenY", 0, "clientX", 0, "clientY", 0,
            "ctrlKey", false, "shiftKey", false, "altKey", false, "metaKey",
            false);

    /**
     * Wrap given component for testing.
     *
     * @param component
     *            target component
     */
    public RouterLinkTester(T component) {
        super(component);
    }

    /**
     * Gets the URL that the router-link links to.
     *
     * @return the href value, or empty string if no href has been set
     */
    public String getHref() {
        ensureComponentIsUsable();

        return getComponent().getHref();
    }

    /**
     * Gets the path for the router-link. Returns an empty {@link String} if
     * there is no corresponding navigation target.
     *
     * @return a {@link String} containing the navigation target path or empty
     *         if not present
     */
    public String getPath() {
        return URI.create(getHref()).getPath();
    }

    /**
     * Gets the query parameters for the router-link.
     *
     * @return a {@link com.vaadin.flow.router.QueryParameters QueryParameters}
     *         containing the navigation target's query parameters
     */
    public QueryParameters getQueryParameters() {
        return QueryParameters.fromString(URI.create(getHref()).getRawQuery());
    }

    /**
     * Gets the registered route class for the router-link. Returns an empty
     * optional if there is no corresponding navigation target.
     *
     * @return an {@link java.util.Optional Optional} containing the navigation
     *         target class or empty if not found
     */
    public Optional<Class<? extends Component>> getRoute() {
        return RouteConfiguration.forSessionScope().getRoute(getPath());
    }

    /**
     * Navigate to the router-link target, through the router.
     * <p>
     * Unlike {@link #click()}, it fires no {@code click} event and ignores the
     * link's target, so it routes a link that a click opens in another window.
     *
     * @return navigated view
     * @throws IllegalStateException
     *             if the router-link is not usable, or if its href is not a
     *             route of the application
     */
    public HasElement navigate() {
        ensureComponentIsUsable();
        String path = getPath();
        if (getRoute().isEmpty()) {
            throw new IllegalStateException(
                    "Application route not found for path " + path);
        }

        UI.getCurrent().navigate(path, getQueryParameters());
        return UI.getCurrent().getInternals().getActiveRouterTargetsChain()
                .get(0);
    }

    /**
     * Click the router-link like a user would in the browser.
     * <p>
     * The click fires a DOM {@code click} event on the link first. If a
     * listener of the event prevents the default action, the link is not
     * followed and the current view stays. A link with a target other than
     * {@code _self}, such as {@code _blank}, opens its href in that window,
     * recorded as an external navigation, and the current view stays. Otherwise
     * the click navigates to the link's route, as {@link #navigate()} does.
     * <p>
     * For cases where you need to access the navigated view, use
     * {@link #navigate()} instead as it returns the target view.
     *
     * @throws IllegalStateException
     *             if the router-link is not usable, or if the router has to
     *             handle the link but its href is not a route of the
     *             application
     */
    @Override
    public void click() {
        ensureComponentIsUsable();
        // The browser dispatches the click to the link's listeners before the
        // router link handler sees it, so whether a listener prevented the
        // default action is settled before any listener runs on the server.
        ClientDomEvent click = ClientDomEvent
                .dispatch(getComponent().getElement(), "click", LEFT_CLICK);
        click.fire();
        if (click.isDefaultPrevented()) {
            return;
        }
        if (!Utils.handleExternalNavigation(getHref(),
                getComponent().getTarget(), false)) {
            navigate();
        }
    }
}
