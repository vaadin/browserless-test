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
package com.vaadin.flow.component.html;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Optional;

import com.vaadin.browserless.ClientInitializers;
import com.vaadin.browserless.Tests;
import com.vaadin.browserless.internal.ClientDomEvent;
import com.vaadin.browserless.internal.Utils;
import com.vaadin.flow.component.HasElement;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.router.Location;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.RouteConfiguration;
import com.vaadin.flow.server.AbstractStreamResource;
import com.vaadin.flow.server.StreamResource;
import com.vaadin.flow.server.StreamResourceRegistry;
import com.vaadin.flow.server.VaadinRequest;
import com.vaadin.flow.server.VaadinResponse;
import com.vaadin.flow.server.VaadinSession;
import com.vaadin.flow.server.streams.DownloadEvent;
import com.vaadin.flow.server.streams.DownloadHandler;

/**
 * Tester for Anchor components.
 *
 * @since 1.0
 */
@Tests(Anchor.class)
public class AnchorTester extends HtmlContainerTester<Anchor> {
    /**
     * Wrap given component for testing.
     *
     * @param component
     *            target component
     */
    public AnchorTester(Anchor component) {
        super(component);
    }

    /**
     * Gets the URL that the anchor links to.
     *
     * @return the href value, or <code>""</code> if no href has been set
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
     * Navigate to the anchor target if it's a registered route in the
     * application.
     * <p>
     * The href is resolved against the application's base URL, as in the
     * browser. A relative link such as {@code ./view} or a fragment-only link
     * such as {@code #section} navigates to the route the browser would. This
     * always goes through the router. Unlike {@link #click()}, it fires no DOM
     * {@code click} event, so click listeners don't run and can't prevent the
     * navigation. It also ignores the anchor's target, router-ignore and
     * download setting.
     *
     * @return navigated view
     * @throws IllegalStateException
     *             if the anchor is not usable, if anchor href is not a String
     *             or not a route, or if it leaves the application, such as
     *             {@code https://example.com/path} or {@code mailto:...}
     * @throws IllegalArgumentException
     *             if the query string has a {@code %} that does not start an
     *             escape, such as {@code view?q=100%}. The browser's navigation
     *             fails the same way.
     */
    public HasElement navigate() {
        ensureComponentIsUsable();
        if (linksToResource()) {
            throw new IllegalStateException(
                    "Anchor target seems to be a resource");
        }
        return navigate(getComponent().getHref());
    }

    private HasElement navigate(String href) {
        String location = Utils.toApplicationLocation(href)
                .orElseThrow(() -> new IllegalStateException(
                        "Anchor leaves the application: " + href));
        if (RouteConfiguration.forSessionScope()
                .getRoute(new Location(location).getPath()).isEmpty()) {
            throw new IllegalStateException(
                    "Anchor is not for an application route");
        }
        UI.getCurrent().navigate(location);
        return UI.getCurrent().getInternals().getActiveRouterTargetsChain()
                .get(0);
    }

    /**
     * Click the anchor like a user would in the browser.
     * <p>
     * An href that stays in the application navigates there if it is a
     * registered route, as {@link #navigate()} does. The browser follows the
     * other links itself, outside the router, recorded as an external
     * navigation that leaves the current view as it is: an href that leaves the
     * application, such as {@code https://example.com/path} or
     * {@code mailto:...}, and a router-ignored anchor are loaded as a full
     * page, and an anchor with a target other than {@code _self}, such as
     * {@code _blank}, opens its href in that window. In the browser, an anchor
     * with the download attribute and an in-app href downloads the file. The
     * click keeps the current view and records no navigation.
     * <p>
     * The click is fired as a DOM {@code click} event with the left button on
     * the anchor first. The event bubbles, so the click listeners of the anchor
     * run, then those of its ancestors. The link is not followed if one of them
     * prevents the default action. A listener on an ancestor that cannot be run
     * without a browser is assumed not to prevent the default action or stop
     * the propagation, and a warning is logged. The link is followed as it was
     * when clicked, even if a click listener changes its href, target,
     * router-ignore or download setting, or disables, hides or removes the
     * anchor. The client-side click listeners of the anchor, such as a copy to
     * the clipboard, run too.
     * <p>
     * An anchor that links to a {@code StreamResource} or a
     * {@code DownloadHandler} fires the click event and does nothing else. Use
     * {@link #download(OutputStream)} to read the resource.
     * <p>
     * For cases where you need to access the navigated view, use
     * {@link #navigate()} instead as it returns the target view. It fires no
     * click event, so click listeners don't run. It also ignores the target,
     * router-ignore and download setting, so it routes an in-app href that a
     * click would not route because of them.
     *
     * @throws IllegalStateException
     *             if the anchor is not usable, if a click listener on the
     *             anchor has an expression or filter that may prevent the
     *             default action and cannot be run without a browser, or if the
     *             router has to handle it but it is not a route
     * @throws IllegalArgumentException
     *             if the router has to handle the href and its query string has
     *             a {@code %} that does not start an escape, such as
     *             {@code view?q=100%}. The browser's navigation fails the same
     *             way.
     */
    @Override
    public void click() {
        ensureComponentIsUsable();
        Anchor anchor = getComponent();
        // The browser follows the link as it was when clicked, so its
        // settings are read before the listeners run on the server and may
        // change, hide or remove the anchor
        String href = anchor.getHref();
        String target = anchor.getTarget().orElse(null);
        boolean routerIgnore = anchor.isRouterIgnore();
        boolean download = anchor.isDownload();
        boolean resource = linksToResource();
        Runnable settlePromises = ClientInitializers
                .fireDomEvent(anchor.getUI().orElseThrow(), anchor, "click");
        ClientDomEvent click = ClientDomEvent
                .dispatchClick(anchor.getElement());
        click.fire();
        settlePromises.run();
        if (click.isDefaultPrevented() || resource) {
            return;
        }
        // The browser ignores the download attribute of a cross-origin link
        // and follows it instead. A link outside the context path is
        // followed as well, as the tester treats it like another origin.
        if (download && Utils.toApplicationLocation(href).isPresent()) {
            return;
        }
        if (!Utils.handleExternalNavigation(href, target, routerIgnore)) {
            navigate(href);
        }
    }

    private boolean linksToResource() {
        // Anchor exposes a resource href only as its generated URL, with no
        // API telling it apart from a plain link
        try {
            return !(getField(Anchor.class, "href")
                    .get(getComponent()) instanceof String);
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Download the stream resource linked by the anchor.
     *
     * @param outputStream
     *            output stream to write the stream resource to
     * @throws IllegalStateException
     *             if the anchor does not link to a stream resource
     */
    public void download(OutputStream outputStream) {
        ensureComponentIsUsable();

        Anchor anchor = getComponent();
        VaadinSession session = VaadinSession.getCurrent();
        StreamResourceRegistry registry = session.getResourceRegistry();

        Optional<AbstractStreamResource> maybeResource = Optional.empty();
        try {
            maybeResource = registry.getResource(new URI(anchor.getHref()));
        } catch (URISyntaxException e) {
            // Ignore, throws below if resource is empty
        }

        AbstractStreamResource resource = maybeResource
                .filter(res -> res instanceof StreamResource
                        || (res instanceof StreamResourceRegistry.ElementStreamResource el
                                && el.getElementRequestHandler() instanceof DownloadHandler))
                .orElseThrow(() -> new IllegalStateException(
                        "Anchor target does not seem to be a resource"));
        if (resource instanceof StreamResource cast) {
            try {
                cast.getWriter().accept(outputStream, session);
            } catch (IOException e) {
                throw new RuntimeException("Download failed", e);
            }
        } else {
            StreamResourceRegistry.ElementStreamResource elementResource = (StreamResourceRegistry.ElementStreamResource) resource;
            DownloadHandler handler = (DownloadHandler) elementResource
                    .getElementRequestHandler();
            var event = new DownloadEvent(VaadinRequest.getCurrent(),
                    VaadinResponse.getCurrent(), session,
                    elementResource.getOwner()) {
                private boolean outputStreamCalled;
                private boolean writerCalled;

                @Override
                public OutputStream getOutputStream() {
                    if (writerCalled) {
                        throw new IllegalStateException(
                                "Cannot execute getOutputStream() after getWriter() has been called");
                    }
                    outputStreamCalled = true;
                    return outputStream;
                }

                @Override
                public PrintWriter getWriter() {
                    if (outputStreamCalled) {
                        throw new IllegalStateException(
                                "Cannot execute getWriter() after getOutputStream() has been called");
                    }
                    writerCalled = true;
                    return new PrintWriter(outputStream);
                }
            };
            try {
                handler.handleDownloadRequest(event);
            } catch (IOException e) {
                throw new RuntimeException("Download failed", e);
            }
        }
    }
}
