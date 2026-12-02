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

import java.util.function.Consumer;

import com.vaadin.browserless.ComponentTester;
import com.vaadin.browserless.Tests;
import com.vaadin.browserless.internal.BasicUtils;

/**
 * Tester for Text components.
 * <p>
 * {@link Text} renders as a text node rather than an HTML element, so it has no
 * visibility or enabled state of its own ({@link Text#isVisible()} throws, and
 * a text node cannot be disabled). Usability is therefore derived from the
 * component being attached and from the effective visibility of its parent
 * subtree.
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
     *
     * @return the text, never {@code null}
     * @throws IllegalStateException
     *             if the component is not usable
     */
    public String getText() {
        ensureComponentIsUsable();
        return getComponent().getText();
    }

    // isUsable/notUsableReasons are overridden because the ComponentTester
    // defaults use BasicUtils.isEffectivelyVisible, which counts a blank Text
    // as not visible, so getText() would throw on an empty Text. A text node
    // can't be hidden by itself, so only its parent subtree's effective
    // visibility is checked.
    @Override
    public boolean isUsable() {
        T text = getComponent();
        return text.isAttached() && isParentEffectivelyVisible(text)
                && !text.getElement().getNode().isInert();
    }

    @Override
    protected void notUsableReasons(Consumer<String> collector) {
        T text = getComponent();
        if (!text.isAttached()) {
            collector.accept("not attached");
        }
        if (!isParentEffectivelyVisible(text)) {
            collector.accept("part of a not visible subtree");
        }
        if (text.getElement().getNode().isInert()) {
            collector.accept("behind a modality curtain");
        }
    }

    private static boolean isParentEffectivelyVisible(Component component) {
        return component.getParent().map(BasicUtils::isEffectivelyVisible)
                .orElse(true);
    }

}
