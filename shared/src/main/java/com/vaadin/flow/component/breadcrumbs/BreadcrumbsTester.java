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
package com.vaadin.flow.component.breadcrumbs;

import java.util.List;
import java.util.stream.Stream;

import com.vaadin.browserless.ClientInitializers;
import com.vaadin.browserless.ComponentTester;
import com.vaadin.browserless.Tests;
import com.vaadin.browserless.internal.ClientDomEvent;
import com.vaadin.browserless.internal.Utils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;

/**
 * Tester for Breadcrumbs components.
 *
 * @param <T>
 *            component type
 * @since 1.1
 */
@Tests(Breadcrumbs.class)
public class BreadcrumbsTester<T extends Breadcrumbs>
        extends ComponentTester<T> {

    /**
     * Wrap given component for testing.
     *
     * @param component
     *            target component
     */
    public BreadcrumbsTester(T component) {
        super(component);
    }

    /**
     * Gets the labels of the breadcrumb items, in trail order.
     *
     * @return the item labels
     */
    public List<String> getItemTexts() {
        ensureComponentIsUsable();
        return items().map(BreadcrumbsItem::getText).toList();
    }

    /**
     * Gets the resolved navigation path (href) of each breadcrumb item, in
     * trail order. An item that has no navigable path (such as the current-page
     * item) is represented by {@code null}; note that {@code null} is distinct
     * from an empty string, which is the path of the application root.
     *
     * @return the item paths, with {@code null} for items that have no path
     * @since 1.1.2
     */
    public List<String> getItemPaths() {
        ensureComponentIsUsable();
        return items().map(BreadcrumbsItem::getPath).toList();
    }

    /**
     * Simulates a click on the item that matches the given label.
     * <p>
     * The click is fired as a DOM {@code click} event with the left button on
     * the item. The event bubbles, so the click listeners of the item run, then
     * those of its ancestors. The client-side click listeners of the item, such
     * as a copy to the clipboard, run too. Then, as in the browser, the item
     * navigates to its path unless one of them prevents the default action. A
     * listener on an ancestor that cannot be run without a browser is assumed
     * not to prevent the default action or stop the propagation, and a warning
     * is logged. The item is followed as it was when clicked, even if a click
     * listener changes its path, or disables, hides or removes it. An item
     * whose path leaves the application, such as
     * {@code https://example.com/path}, navigates outside the router, recorded
     * as an external navigation. An item without a path, such as the
     * current-page item, fires the click event and does nothing else.
     *
     * @param text
     *            the label of the breadcrumb item, not {@literal null}
     * @throws IllegalArgumentException
     *             if no item matches the label, or if the item's path stays in
     *             the application and its query string has a {@code %} that
     *             does not start an escape, such as {@code view?q=100%}. The
     *             browser's navigation fails the same way.
     * @throws IllegalStateException
     *             if more than one item matches, or if a click listener on the
     *             item has an expression or filter that may prevent the default
     *             action and cannot be run without a browser
     */
    public void clickItem(String text) {
        ensureComponentIsUsable();
        click(findItemByText(text));
    }

    /**
     * Simulates a click on the item at the given position in the trail.
     * <p>
     * The click is fired as a DOM {@code click} event with the left button on
     * the item. The event bubbles, so the click listeners of the item run, then
     * those of its ancestors. The client-side click listeners of the item, such
     * as a copy to the clipboard, run too. Then, as in the browser, the item
     * navigates to its path unless one of them prevents the default action. A
     * listener on an ancestor that cannot be run without a browser is assumed
     * not to prevent the default action or stop the propagation, and a warning
     * is logged. The item is followed as it was when clicked, even if a click
     * listener changes its path, or disables, hides or removes it. An item
     * whose path leaves the application, such as
     * {@code https://example.com/path}, navigates outside the router, recorded
     * as an external navigation. An item without a path, such as the
     * current-page item, fires the click event and does nothing else.
     *
     * @param index
     *            the zero-based position of the item in the trail
     * @throws IllegalArgumentException
     *             if there is no item at the given index, or if the item's path
     *             stays in the application and its query string has a {@code %}
     *             that does not start an escape, such as {@code view?q=100%}.
     *             The browser's navigation fails the same way.
     * @throws IllegalStateException
     *             if a click listener on the item has an expression or filter
     *             that may prevent the default action and cannot be run without
     *             a browser
     */
    public void clickItem(int index) {
        ensureComponentIsUsable();
        List<BreadcrumbsItem> all = items().toList();
        if (index < 0 || index >= all.size()) {
            throw new IllegalArgumentException(
                    "Breadcrumbs has no item at index " + index);
        }
        click(all.get(index));
    }

    private void click(BreadcrumbsItem item) {
        ensureComponentIsUsable(item, ComponentTester::isUsable);
        // The browser follows the link as it was when clicked, so the path is
        // read before the listeners run on the server and may change, hide
        // or remove the item
        String path = item.getPath();
        Runnable settlePromises = ClientInitializers.fireDomEvent(
                getComponent().getUI().orElseThrow(), item, "click");
        ClientDomEvent click = ClientDomEvent.dispatchClick(item.getElement());
        click.fire();
        settlePromises.run();
        if (path != null && !click.isDefaultPrevented()
                && !Utils.handleExternalNavigation(path, null, false)) {
            UI.getCurrent()
                    .navigate(Utils.toApplicationLocation(path).orElseThrow());
        }
    }

    private BreadcrumbsItem findItemByText(String text) {
        List<BreadcrumbsItem> matches = items()
                .filter(item -> text.equals(item.getText())).toList();
        if (matches.isEmpty()) {
            throw new IllegalArgumentException(
                    "Cannot find Breadcrumbs item '" + text + "'");
        } else if (matches.size() > 1) {
            throw new IllegalStateException("Found " + matches.size()
                    + " Breadcrumbs items with label '" + text + "'");
        }
        return matches.get(0);
    }

    private Stream<BreadcrumbsItem> items() {
        return getComponent().getChildren().filter(Component::isVisible)
                .filter(BreadcrumbsItem.class::isInstance)
                .map(BreadcrumbsItem.class::cast);
    }
}
