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
package com.vaadin.flow.component.masterdetaillayout;

import org.jspecify.annotations.Nullable;

import com.vaadin.browserless.ComponentTester;
import com.vaadin.browserless.Tests;
import com.vaadin.browserless.internal.Locator;
import com.vaadin.flow.component.Component;

/**
 * Tester for MasterDetailLayout components.
 * <p>
 * Provides access to the state of the layout as a user would observe it: the
 * component shown in the master area, the component shown in the detail area,
 * and the detail placeholder that is displayed when no detail content is set.
 * It also simulates the ways a user dismisses the detail: pressing Escape in
 * the detail area and clicking the backdrop of the overlay.
 *
 * @param <T>
 *            component type
 * @since 1.1
 */
@Tests(MasterDetailLayout.class)
public class MasterDetailLayoutTester<T extends MasterDetailLayout>
        extends ComponentTester<T> {

    /**
     * Wrap given component for testing.
     *
     * @param component
     *            target component
     */
    public MasterDetailLayoutTester(T component) {
        super(component);
    }

    /**
     * Gets the component currently shown in the master area.
     *
     * @return the component in the master area, or {@code null} if there is no
     *         component in the master area
     * @throws IllegalStateException
     *             if the layout is not visible to the user
     */
    public @Nullable Component getMaster() {
        ensureVisible();
        return getComponent().getMaster();
    }

    /**
     * Gets the component currently shown in the detail area.
     *
     * @return the component in the detail area, or {@code null} if no detail
     *         content is set
     * @throws IllegalStateException
     *             if the layout is not visible to the user
     */
    public @Nullable Component getDetail() {
        ensureVisible();
        return getComponent().getDetail();
    }

    /**
     * Gets the placeholder component currently shown in the detail area. The
     * placeholder is only shown to the user while no detail content is set.
     *
     * @return the placeholder component shown in the detail area, or
     *         {@code null} if no placeholder is set
     * @throws IllegalStateException
     *             if the layout is not visible to the user, or if detail
     *             content is set so the placeholder is not shown
     */
    public @Nullable Component getDetailPlaceholder() {
        ensureVisible();
        if (getComponent().getDetail() != null) {
            throw new IllegalStateException(
                    "Detail content is set so the placeholder is not shown to the user");
        }
        return getComponent().getDetailPlaceholder();
    }

    /**
     * Checks whether the detail placeholder is currently shown to the user. A
     * placeholder is shown when one is set and there is no detail content.
     *
     * @return {@code true} if the placeholder is shown, {@code false} otherwise
     * @throws IllegalStateException
     *             if the layout is not visible to the user
     */
    public boolean isDetailPlaceholderVisible() {
        ensureVisible();
        return getComponent().getDetail() == null
                && getComponent().getDetailPlaceholder() != null;
    }

    /**
     * Simulates the user pressing Escape while focus is in the detail area.
     * This fires a {@link MasterDetailLayout.DetailEscapePressEvent} as coming
     * from the client. The layout itself does not close the detail; that is up
     * to the application's listener.
     *
     * @throws IllegalStateException
     *             if the layout is not usable, or if no detail content is set
     *             so there is no detail area to press Escape in
     */
    public void pressEscapeOnDetail() {
        ensureComponentIsUsable();
        ensureDetailShown("press Escape in the detail area");
        fireDomEvent("detail-escape-press");
        roundTrip();
    }

    /**
     * Simulates the user clicking the backdrop that covers the master area
     * while the detail is shown as an overlay. This fires a
     * {@link MasterDetailLayout.BackdropClickEvent} as coming from the client.
     * Like any click on something that cannot take focus, it blurs the
     * component that had focus, unless that component can no longer be blurred
     * because it is disabled, hidden or behind a modal. The layout itself does
     * not close the detail; that is up to the application's listener.
     * <p>
     * Whether the detail is shown as an overlay depends on the space available
     * in the browser, which is not known on the server. This method therefore
     * only requires detail content to be set, and leaves it to the test to put
     * the layout in a state where the detail would be an overlay, for example
     * with {@link MasterDetailLayout#setForceOverlay(boolean)}.
     *
     * @throws IllegalStateException
     *             if the layout is not usable, or if no detail content is set
     *             so there is no backdrop to click
     */
    public void clickBackdrop() {
        ensureComponentIsUsable();
        ensureDetailShown("click the backdrop");
        // The backdrop cannot take focus, so the click blurs whatever was
        // focused, typically a field in the detail
        blurFocusedComponent();
        fireDomEvent("backdrop-click");
        roundTrip();
    }

    private void blurFocusedComponent() {
        getComponent().getUI().ifPresent(ui -> {
            for (Component component : Locator._walkAll(ui)) {
                ComponentTester<Component> tester = new ComponentTester<>(
                        component);
                if (tester.isFocused()) {
                    // blur() refuses a disabled, hidden or inert component,
                    // which can still be tracked as focused. Unlike
                    // tester.isUsable(), this check accepts a read-only
                    // field, which is blurred like any other field
                    if (isUsable(component)) {
                        tester.blur();
                    }
                    return;
                }
            }
        });
    }

    private void ensureDetailShown(String action) {
        if (getComponent().getDetail() == null) {
            throw new IllegalStateException(
                    "No detail content is set, so the user cannot " + action);
        }
    }
}
