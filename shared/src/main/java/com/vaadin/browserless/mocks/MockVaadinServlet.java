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
package com.vaadin.browserless.mocks;

import jakarta.servlet.ServletException;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

import com.vaadin.browserless.internal.Routes;
import com.vaadin.browserless.internal.UIFactory;
import com.vaadin.flow.function.DeploymentConfiguration;
import com.vaadin.flow.server.ServiceException;
import com.vaadin.flow.server.VaadinRequest;
import com.vaadin.flow.server.VaadinService;
import com.vaadin.flow.server.VaadinServlet;
import com.vaadin.flow.server.VaadinServletContext;
import com.vaadin.flow.server.VaadinServletService;
import com.vaadin.flow.server.VaadinSession;
import com.vaadin.flow.server.WebBrowser;

/**
 * The {@link VaadinServlet} of the mocked environment.
 * <p>
 * It registers the routes it was given into the route registry, which a
 * deployment would otherwise populate by classpath scanning at startup, and it
 * creates a {@link MockService} in place of a vanilla
 * {@link VaadinServletService}.
 * <p>
 * It also carries the static helpers that reach into Flow for things a test
 * cannot construct directly — a {@link WebBrowser} or a {@link VaadinSession}.
 * <p>
 * To use a custom servlet instead of this one, pass it to
 * {@link com.vaadin.browserless.internal.MockVaadin#setup}.
 * <p>
 * For internal use only. May be renamed or removed in a future release.
 * 
 * @since 25.4
 */
public class MockVaadinServlet extends VaadinServlet {

    /**
     * The routes registered when the service is created.
     */
    private final Routes routes;

    /**
     * Creates the UI of the session that replaces a closed session of this
     * servlet.
     */
    private final UIFactory uiFactory;

    /**
     * Creates a servlet with no routes, producing {@link MockedUI} instances.
     */
    public MockVaadinServlet() {
        this(new Routes(), MockedUI::new);
    }

    /**
     * Creates a servlet serving the given routes, producing {@link MockedUI}
     * instances.
     *
     * @param routes
     *            the routes to register
     */
    public MockVaadinServlet(Routes routes) {
        this(routes, MockedUI::new);
    }

    /**
     * Creates a servlet serving the given routes, producing UIs from the given
     * factory.
     *
     * @param routes
     *            the routes to register
     * @param uiFactory
     *            creates the UI of the session that replaces a closed session;
     *            it must return a fresh instance every time
     */
    public MockVaadinServlet(Routes routes, UIFactory uiFactory) {
        this.routes = routes;
        this.uiFactory = uiFactory;
    }

    /**
     * Returns the routes this servlet registers.
     *
     * @return the routes
     */
    public Routes getRoutes() {
        return routes;
    }

    /**
     * Returns the factory creating the {@link com.vaadin.flow.component.UI} of
     * the session that replaces a closed session of this servlet.
     *
     * @return the UI factory
     */
    public UIFactory getUiFactory() {
        return uiFactory;
    }

    @Override
    protected DeploymentConfiguration createDeploymentConfiguration()
            throws ServletException {
        MockVaadinHelper.mockFlowBuildInfo(this);
        return super.createDeploymentConfiguration();
    }

    @Override
    protected VaadinServletService createServletService(
            DeploymentConfiguration deploymentConfiguration)
            throws ServiceException {
        VaadinServletService service = new MockService(this,
                deploymentConfiguration, uiFactory);
        service.init();
        routes.register((VaadinServletContext) service.getContext());
        return service;
    }

    private static final Constructor<WebBrowser> _WebBrowser_constructor;
    private static final Method _VaadinService_createVaadinSession;
    // Protected in VaadinService, and the service may be a Spring or Quarkus
    // one that the mock does not subclass, so it is called the same way as
    // createVaadinSession.
    private static final Method _VaadinService_applySessionLockCheckStrategy;

    static {
        try {
            _WebBrowser_constructor = WebBrowser.class
                    .getDeclaredConstructor(VaadinRequest.class);
            _WebBrowser_constructor.setAccessible(true);
            _VaadinService_createVaadinSession = VaadinService.class
                    .getDeclaredMethod("createVaadinSession",
                            VaadinRequest.class);
            _VaadinService_createVaadinSession.setAccessible(true);
            _VaadinService_applySessionLockCheckStrategy = VaadinService.class
                    .getDeclaredMethod("applySessionLockCheckStrategy",
                            VaadinSession.class);
            _VaadinService_applySessionLockCheckStrategy.setAccessible(true);
        } catch (NoSuchMethodException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    /**
     * Creates the browser details the session reports. They are derived from
     * the request's {@code User-Agent} header.
     *
     * @param request
     *            the request the browser details are taken from
     * @return the browser details
     */
    public static WebBrowser createWebBrowser(VaadinRequest request) {
        try {
            return _WebBrowser_constructor.newInstance(request);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Creates a session by calling the protected
     * {@code VaadinService.createVaadinSession(VaadinRequest)}. The session is
     * only constructed: locking it and storing it in the HTTP session are left
     * to the caller.
     *
     * @param service
     *            the service the session belongs to
     * @param request
     *            the request the session is created for
     * @return the new session
     */
    public static VaadinSession createVaadinSession(VaadinService service,
            VaadinRequest request) {
        try {
            return (VaadinSession) _VaadinService_createVaadinSession
                    .invoke(service, request);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Applies the service's session lock check strategy to the given session,
     * as Flow does for a session it creates itself.
     *
     * @param service
     *            the service the session belongs to
     * @param session
     *            the session to apply the strategy to
     */
    public static void applySessionLockCheckStrategy(VaadinService service,
            VaadinSession session) {
        try {
            _VaadinService_applySessionLockCheckStrategy.invoke(service,
                    session);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }
}
