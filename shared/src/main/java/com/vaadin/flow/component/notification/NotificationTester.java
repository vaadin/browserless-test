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
package com.vaadin.flow.component.notification;

import java.util.function.Consumer;

import com.vaadin.browserless.ComponentTester;
import com.vaadin.browserless.Tests;
import com.vaadin.browserless.internal.BasicUtils;
import com.vaadin.browserless.internal.ElementUtils;

/**
 * Tester for Notification components.
 *
 * @param <T>
 *            component type
 * @since 1.0
 */
@Tests(Notification.class)
public class NotificationTester<T extends Notification>
        extends ComponentTester<T> {

    /**
     * Wrap given component for testing.
     *
     * @param component
     *            target component
     */
    public NotificationTester(T component) {
        super(component);
    }

    /**
     * Gets the text the user sees in the notification.
     *
     * This is the text set with {@link Notification#setText(String)}, or, when
     * the notification shows components instead, the text content of those
     * components. Text from nested elements is concatenated without space
     * separators, so it can differ from the rendered layout. The text of
     * invisible components, of elements hidden with the {@code hidden}
     * attribute or an inline {@code display: none}, and of the content of a
     * closed {@code <details>} apart from its summary is left out; hiding done
     * by a style sheet is not visible on the server and is not taken into
     * account, and neither is content a component hides through its own state,
     * such as a closed {@code Details}.
     *
     * If the notification is not usable (not attached or not open, or hidden
     * itself or by a parent) an IllegalStateException will be thrown as the end
     * user would not be able to see the contents.
     *
     * @return the text of the notification, or an empty string if it shows
     *         neither text nor text content; never {@code null}
     * @throws IllegalStateException
     *             if the notification is not attached or not open, or it or one
     *             of its parents is not visible
     */
    public String getText() {
        ensureComponentIsUsable();
        String text = getComponent().getText();
        if (text.isEmpty()) {
            return ElementUtils.getVisibleText(getComponent().getElement());
        }
        return text;
    }

    /**
     * Simulates auto-close of the notification, because of show duration
     * timeout.
     *
     * If the notification is not usable (not attached or not open, or hidden
     * itself or by a parent) or auto-close is disabled setting duration to 0 or
     * negative, an {@link IllegalStateException} is thrown.
     *
     * @throws IllegalStateException
     *             if the notification is not attached or not open, it or one of
     *             its parents is not visible, or it has auto-close disabled.
     */
    public void autoClose() {
        ensureComponentIsUsable();
        if (getComponent().getDuration() <= 0) {
            throw new IllegalStateException("Auto-close is not enabled");
        }
        getComponent().close();
    }

    // The parent chain counts even though the overlay renders outside it:
    // Flow stops syncing a component inside a hidden parent, so the browser
    // never shows one opened there and gets no further updates for one that
    // was already open. DialogTester applies the same rule.
    @Override
    public boolean isUsable() {
        T component = getComponent();
        return BasicUtils.isEffectivelyVisible(component)
                && component.isAttached() && component.isOpened();
    }

    @Override
    protected void notUsableReasons(Consumer<String> collector) {
        T component = getComponent();
        if (!component.isAttached()) {
            collector.accept("not attached");
        }
        BasicUtils.collectNotVisibleReasons(component, collector);
        if (!component.isOpened()) {
            collector.accept("not opened");
        }
    }
}
