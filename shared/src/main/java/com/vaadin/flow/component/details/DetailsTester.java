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
package com.vaadin.flow.component.details;

import com.vaadin.browserless.ComponentTester;
import com.vaadin.browserless.JavaScriptDispatcher;
import com.vaadin.browserless.Tests;

/**
 * Tester for Details components.
 *
 * @param <T>
 *            component type
 * @since 1.0
 */
@Tests(Details.class)
public class DetailsTester<T extends Details> extends ComponentTester<T> {

    /**
     * Wrap given component for testing.
     *
     * @param component
     *            target component
     */
    public DetailsTester(T component) {
        super(component);
    }

    /**
     * Shows contents as if the summary is clicked on the browser.
     *
     * An exception will be thrown if the details are already open.
     *
     * @throws IllegalStateException
     *             if the component is not usable or if the details are already
     *             open.
     */
    public void openDetails() {
        applyPendingResponse();
        ensureComponentIsUsable();
        setOpened(true);
    }

    /**
     * Hides contents as if the summary is clicked on the browser.
     *
     * An exception will be thrown if the details are not open.
     *
     * @throws IllegalStateException
     *             if the component is not usable or if the details are not
     *             open.
     */
    public void closeDetails() {
        applyPendingResponse();
        ensureComponentIsUsable();
        setOpened(false);
    }

    /**
     * Toggles details visibility, as if the summary is clicked on the browser.
     */
    public void toggleDetails() {
        applyPendingResponse();
        ensureComponentIsUsable();
        setOpened(!getComponent().isOpened());
    }

    /**
     * Checks if the details are open.
     *
     * @return {@literal true} if the details are open, otherwise
     *         {@literal false}.
     */
    public boolean isOpen() {
        applyPendingResponse();
        ensureComponentIsUsable();
        return getComponent().isOpened();
    }

    /**
     * The user sees the details as the last response left them, and the
     * client-side component may change the opened state when it applies a
     * response, as an accordion does for its panels.
     */
    private void applyPendingResponse() {
        getComponent().getUI().ifPresent(JavaScriptDispatcher::dispatch);
    }

    private void setOpened(boolean opened) {
        T component = getComponent();
        if (opened == component.isOpened()) {
            throw new IllegalStateException(
                    "Details are already " + (opened ? "open" : "close"));
        }
        // Simulate a user toggling the summary so that the resulting
        // OpenedChangeEvent reports isFromClient() == true, consistent with
        // AccordionTester and the other interaction testers.
        setPropertyAsUser("opened", opened);
    }

}
