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

import java.lang.invoke.MethodHandles;
import java.util.Objects;

import com.vaadin.browserless.BaseBrowserlessTest;
import com.vaadin.browserless.BrowserlessConfiguration;
import com.vaadin.browserless.ExecutedJavaScript;
import com.vaadin.browserless.TestSignalEnvironment;
import com.vaadin.flow.component.UI;

/**
 * Gives the other Browserless Test modules access to the members of
 * {@code com.vaadin.browserless} that are not public API.
 * <p>
 * The JUnit module declares classes in {@code com.vaadin.browserless} too, but
 * it cannot rely on package access to the classes of this module. A runtime
 * package is defined per class loader, and Quarkus can load this module and the
 * JUnit module with different class loaders, for example when a library outside
 * the build also depends on this module. Every package-private call between
 * them then fails with an {@link IllegalAccessError}. The JUnit module calls
 * the methods of this class instead, which the classes of
 * {@code com.vaadin.browserless} implement through {@link Access}.
 * <p>
 * For internal use only. May be renamed or removed in a future release.
 */
public final class BrowserlessInternals {

    private static volatile Access access;

    private BrowserlessInternals() {
    }

    /**
     * The members of {@code com.vaadin.browserless} that the other modules use,
     * implemented in that package.
     * <p>
     * For internal use only. May be renamed or removed in a future release.
     */
    public interface Access {

        /**
         * Sets the configuration resolved by a JUnit extension on a test.
         *
         * @param test
         *            the test, not {@literal null}
         * @param configuration
         *            the configuration, or {@literal null} to clear it
         * @param classScoped
         *            whether the configuration is scoped to the test class
         */
        void setResolvedConfiguration(BaseBrowserlessTest test,
                BrowserlessConfiguration configuration, boolean classScoped);

        /**
         * Sets up the mocked Vaadin environment of a test.
         *
         * @param test
         *            the test, not {@literal null}
         */
        void initVaadinEnvironment(BaseBrowserlessTest test);

        /**
         * Tears down the mocked Vaadin environment of a test.
         *
         * @param test
         *            the test, not {@literal null}
         */
        void cleanVaadinEnvironment(BaseBrowserlessTest test);

        /**
         * Runs the signal tasks that are still queued, before the UI closes.
         *
         * @param environment
         *            the signal environment, not {@literal null}
         */
        void runRemainingTasks(TestSignalEnvironment environment);

        /**
         * Gets the capture of everything sent to the browser of a UI created by
         * the mocked environment.
         *
         * @param ui
         *            the UI, not {@literal null}
         * @return the capture, not {@literal null}
         */
        ExecutedJavaScript getUICapture(UI ui);
    }

    /**
     * Installs the implementation of {@link Access}. Called once, by the class
     * of {@code com.vaadin.browserless} that implements it.
     *
     * @param implementation
     *            the implementation, not {@literal null}
     * @throws IllegalStateException
     *             if an implementation is installed already
     */
    public static synchronized void install(Access implementation) {
        Objects.requireNonNull(implementation, "implementation is null");
        if (access != null) {
            throw new IllegalStateException(
                    "BrowserlessInternals is already installed");
        }
        access = implementation;
    }

    /**
     * Gets the implementation of {@link Access}.
     *
     * @return the implementation, not {@literal null}
     */
    public static Access access() {
        Access current = access;
        if (current == null) {
            // BaseBrowserlessTest installs the implementation when it is
            // initialized, which has not happened yet when only an extension
            // uses the framework.
            try {
                MethodHandles.lookup()
                        .ensureInitialized(BaseBrowserlessTest.class);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
            current = access;
        }
        return current;
    }
}
