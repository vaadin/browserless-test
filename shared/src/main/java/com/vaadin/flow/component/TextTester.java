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
package com.vaadin.flow.component;

import com.vaadin.browserless.ComponentTester;
import com.vaadin.browserless.Tests;

/**
 * Tester for Text components.
 * <p>
 * {@link Text} renders as a text node rather than an HTML element, so it can't
 * be hidden or disabled on its own ({@link Text#setVisible(boolean)} throws).
 * It takes both states from its parents: it is visible to the user when it is
 * attached and its parent subtree is visible, and, like any component, it is
 * usable only when it is also enabled (not inside a disabled container) and not
 * behind a modal component.
 *
 * @param <T>
 *            component type
 * @since 1.1.2
 */
@Tests(Text.class)
public class TextTester<T extends Text> extends ComponentTester<T> {

    /**
     * Wrap given component for testing.
     *
     * @param component
     *            target component
     */
    public TextTester(T component) {
        super(component);
    }

    /**
     * Gets the text of the component.
     * <p>
     * Like the other text readers, this only requires the text to be on screen,
     * so it also works inside a disabled container or behind a modal component.
     *
     * @return the text, never {@code null}
     * @throws IllegalStateException
     *             if the component is not attached, or one of its parents is
     *             not visible
     */
    public String getText() {
        ensureVisible();
        return getComponent().getText();
    }

}
