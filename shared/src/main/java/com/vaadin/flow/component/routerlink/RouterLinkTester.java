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
import java.util.Optional;

import com.vaadin.browserless.ClientInitializers;
import com.vaadin.browserless.ComponentTester;
import com.vaadin.browserless.Tests;
import com.vaadin.browserless.internal.ClientDomEvent;
import com.vaadin.browserless.internal.Utils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasElement;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.dom.Element;
import com.vaadin.flow.router.Location;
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
     * link's target and its {@code router-ignore} and {@code download}
     * attributes, so it routes a link that a click loads outside the router or
     * downloads.
     *
     * @return navigated view
     * @throws IllegalStateException
     *             if the router-link is not usable, or if its href is not a
     *             route of the application
     */
    public HasElement navigate() {
        ensureComponentIsUsable();
        return navigateTo(getHref());
    }

    /**
     * Click the router-link like a user would in the browser.
     * <p>
     * The click fires a DOM {@code click} event on the link first. The event
     * bubbles, so the click listeners of the link run, then those of its
     * ancestors. If one of them prevents the default action, the link is not
     * followed and the current view stays. The client-side click listeners of
     * the link, such as a copy to the clipboard, run too. A listener on an
     * ancestor that cannot be run without a browser is assumed not to prevent
     * the default action or stop the propagation, and a warning is logged. A
     * link without a route has no href, so it is not followed either. A link
     * with the {@code download} attribute is downloaded in the browser, so the
     * current view stays and no navigation is recorded. A link with a target
     * other than {@code _self} opens its href in that window, and the current
     * view stays: {@code _blank} or a named window is recorded as an opened
     * window, {@code _parent} or {@code _top} as an external navigation of the
     * current window. A link with the {@code router-ignore} attribute is loaded
     * as a full page, recorded as an external navigation of the current window,
     * and the current view stays. Otherwise the click navigates to the link's
     * route, as {@link #navigate()} does. The link is followed as it was when
     * clicked, even if a click listener changes, hides or removes it.
     * <p>
     * For cases where you need to access the navigated view, use
     * {@link #navigate()} instead as it returns the target view.
     *
     * @throws IllegalStateException
     *             if the router-link is not usable, if a click listener on the
     *             link has an expression or filter that may prevent the default
     *             action and cannot be run without a browser, or if the router
     *             has to handle the link but its href is not a route of the
     *             application
     */
    @Override
    public void click() {
        ensureComponentIsUsable();
        // The browser follows the link as it is at click time. The click
        // listeners run on the server only afterwards, and whether one
        // prevented the default action is settled before they run.
        Element element = getComponent().getElement();
        String href = getHref();
        String target = getComponent().getTarget();
        boolean hasHref = element.hasAttribute("href");
        // RouterLink has no API for these attributes, unlike Anchor
        boolean routerIgnore = element.hasAttribute("router-ignore");
        boolean download = element.hasAttribute("download");
        Runnable settlePromises = ClientInitializers.fireDomEvent(
                getComponent().getUI().orElseThrow(), getComponent(), "click");
        ClientDomEvent click = ClientDomEvent.dispatchClick(element);
        click.fire();
        settlePromises.run();
        if (click.isDefaultPrevented() || !hasHref) {
            return;
        }
        // A RouterLink always links to a route of the application, so the
        // browser downloads it rather than following it
        if (download) {
            return;
        }
        if (!Utils.handleExternalNavigation(href, target, routerIgnore)) {
            navigateTo(href);
        }
    }

    private static HasElement navigateTo(String href) {
        // Navigate to the location as the href has it: the router decodes it
        // once, as it does for a link the browser follows
        String location = Utils.toApplicationLocation(href)
                .orElseThrow(() -> new IllegalStateException(
                        "Router-link leaves the application: " + href));
        String path = new Location(location).getPath();
        if (RouteConfiguration.forSessionScope().getRoute(path).isEmpty()) {
            throw new IllegalStateException(
                    "Application route not found for path " + path);
        }

        UI.getCurrent().navigate(location);
        return UI.getCurrent().getInternals().getActiveRouterTargetsChain()
                .get(0);
    }
}
