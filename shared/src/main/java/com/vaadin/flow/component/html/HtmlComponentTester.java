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

import com.vaadin.browserless.ComponentTester;
import com.vaadin.browserless.internal.ElementUtils;
import com.vaadin.flow.component.HtmlComponent;
import com.vaadin.flow.dom.Element;

/**
 * Tester for HtmlComponent components.
 *
 * @param <T>
 *            component type
 * @since 1.0
 */
public class HtmlComponentTester<T extends HtmlComponent>
        extends ComponentTester<T> {
    /**
     * Wrap given component for testing.
     *
     * @param component
     *            target component
     */
    public HtmlComponentTester(T component) {
        super(component);
    }

    /**
     * Get the title string set for the html component if available.
     *
     * @return title string
     * @throws IllegalStateException
     *             if the component is not visible to the user, or if not title
     *             has been set
     */
    public String getTitle() {
        ensureVisible();
        return getComponent().getTitle()
                .orElseThrow(() -> new IllegalStateException(
                        "No title set for " + getComponent().getClassName()));
    }

    /**
     * Get the text the component shows: its own text and the text of all of its
     * descendants, concatenated without separators.
     * <p>
     * The text of invisible components and of elements hidden with the
     * {@code hidden} attribute or an inline {@code display: none} is left out,
     * as a browser does not display it, and so is everything but the summary of
     * a closed {@code <details>}, such as a closed {@link NativeDetails}. A
     * component that is itself hidden with the {@code hidden} attribute or an
     * inline {@code display: none} shows an empty string. Hiding done by a
     * style sheet is not visible on the server and is not taken into account,
     * and neither is content a component hides through its own state, such as a
     * closed {@code Details}. An ancestor hidden with the {@code hidden}
     * attribute or an inline {@code display: none} is not taken into account
     * either.
     *
     * @return the text the component shows
     * @throws IllegalStateException
     *             if component not visible
     */
    public String getText() {
        ensureVisible();
        Element element = getComponent().getElement();
        return ElementUtils.isDisplayed(element)
                ? ElementUtils.getVisibleText(element)
                : "";
    }

}
