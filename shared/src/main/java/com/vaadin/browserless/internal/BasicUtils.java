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

import java.util.function.Consumer;

import tools.jackson.databind.node.ObjectNode;

import com.vaadin.flow.component.BlurNotifier;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.FocusNotifier;
import com.vaadin.flow.component.Focusable;
import com.vaadin.flow.component.HasEnabled;
import com.vaadin.flow.component.HasValue;
import com.vaadin.flow.component.Text;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.dom.DomEvent;
import com.vaadin.flow.dom.Element;
import com.vaadin.flow.internal.JacksonUtils;

/**
 * Basic utilities for firing events on components and checking their state.
 * <p>
 * For internal use only. May be renamed or removed in a future release.
 * 
 * @since 25.4
 */
public final class BasicUtils {

    private BasicUtils() {
    }

    /**
     * Fires a DOM event on given component.
     *
     * @param component
     *            the component, not null.
     * @param eventType
     *            the event type, e.g. "click"
     * @param eventData
     *            the event data, not null.
     */
    public static void _fireDomEvent(Component component, String eventType,
            ObjectNode eventData) {
        Element element = component.getElement();
        ElementUtils._fireDomEvent(element,
                new DomEvent(element, eventType, eventData));
    }

    /**
     * Fires a DOM event with empty event data on given component.
     *
     * @param component
     *            the component, not null.
     * @param eventType
     *            the event type, e.g. "click"
     */
    public static void _fireDomEvent(Component component, String eventType) {
        _fireDomEvent(component, eventType, JacksonUtils.createObjectNode());
    }

    /**
     * Checks whether the component is visible by itself, ignoring its parents.
     * This is {@link Component#isVisible()}, except that a text node, such as a
     * {@link Text}, is always visible: it can't be hidden on its own, only
     * through its parents.
     *
     * @param component
     *            the component, not null.
     * @return true if the component is visible.
     */
    public static boolean _isVisible(Component component) {
        if (component.getElement().isTextNode()) {
            return true;
        }
        return component.isVisible();
    }

    /**
     * Checks that a component is actually editable by the user:
     * <ul>
     * <li>The component must be effectively visible: it itself must be visible,
     * its parent must be visible and all of its ascendants must be visible. For
     * the purpose of testing individual components not attached to the
     * {@link UI}, a component may be considered visible even though it's not
     * currently nested in a {@link UI}.</li>
     * <li>The component must be effectively enabled: it itself must be enabled,
     * its parent must be enabled and all of its ascendants must be
     * enabled.</li>
     * <li>If the component is {@link HasValue}, it must not be
     * {@link HasValue#isReadOnly()}.</li>
     * </ul>
     *
     * @param component
     *            the component, not null.
     * @throws IllegalStateException
     *             if any of the above doesn't hold.
     */
    public static void checkEditableByUser(Component component) {
        if (!isEffectivelyVisible(component)) {
            throw new IllegalStateException("The "
                    + PrettyPrintTree.toPrettyString(component)
                    + " is not effectively visible - either it is hidden, or its ascendant is hidden");
        }
        boolean parentNullOrEnabled = component.getParent().isEmpty()
                || isEffectivelyEnabled(component.getParent().get());
        if (parentNullOrEnabled && !component.getElement().isEnabled()) {
            throw new IllegalStateException(
                    "The " + PrettyPrintTree.toPrettyString(component)
                            + " is not enabled");
        }
        if (!isEffectivelyEnabled(component)) {
            throw new IllegalStateException(
                    "The " + PrettyPrintTree.toPrettyString(component)
                            + " is nested in a disabled component");
        }
        if (component instanceof HasValue<?, ?> hasValue
                && hasValue.isReadOnly()) {
            throw new IllegalStateException(
                    "The " + PrettyPrintTree.toPrettyString(component)
                            + " is read-only");
        }
        if (!component.isAttached()) {
            throw new IllegalStateException(
                    " The " + PrettyPrintTree.toPrettyString(component)
                            + " is not attached");
        }
    }

    /**
     * Fails if the component is editable. See
     * {@link #checkEditableByUser(Component)} for more details.
     *
     * @param component
     *            the component, not null.
     * @throws AssertionError
     *             if the component is editable.
     */
    public static void expectNotEditableByUser(Component component) {
        try {
            checkEditableByUser(component);
            throw new AssertionError(
                    "The " + PrettyPrintTree.toPrettyString(component)
                            + " is editable");
        } catch (IllegalStateException ex) {
            // okay
        }
    }

    /**
     * Computes whether this component and all of its parents are visible.
     *
     * @param component
     *            the component, not null.
     * @return true if the component and all of its ascendants are visible.
     */
    public static boolean isEffectivelyVisible(Component component) {
        return _isVisible(component) && (component.getParent().isEmpty()
                || isEffectivelyVisible(component.getParent().get()));
    }

    /**
     * Explains why {@link #isEffectivelyVisible(Component)} returns
     * {@code false} for the given component: it is either hidden itself, or one
     * of its parents is hidden. Reports nothing for an effectively visible
     * component.
     *
     * @param component
     *            the component, not null.
     * @param collector
     *            receives the reasons
     * @since 25.5
     */
    public static void collectNotVisibleReasons(Component component,
            Consumer<String> collector) {
        if (!_isVisible(component)) {
            collector.accept("not visible");
        } else if (!isEffectivelyVisible(component)) {
            collector.accept("part of a not visible subtree");
        }
    }

    /**
     * Computes whether this component and all of its parents are enabled.
     * <p>
     * Recursively checks that all ancestors are also enabled (the "implicitly
     * disabled" effect, see {@link HasEnabled#isEnabled()} javadoc for more
     * details).
     * <p>
     * Also check that the component is not inert due to there being a modal
     * component.
     *
     * @param component
     *            the component, not null.
     * @return false if this component or any of its parent is disabled or is
     *         inert.
     */
    public static boolean isEffectivelyEnabled(Component component) {
        return component.getElement().isEnabled()
                && !component.getElement().getNode().isInert();
    }

    /**
     * Checks whether this component matches given spec. All rules are matched
     * except the {@code count} rule. The rules are matched against given
     * component only (not against its children).
     *
     * @param component
     *            the component, not null.
     * @param spec
     *            configures the search spec, not null.
     * @return true if the component matches the spec.
     */
    public static boolean matches(Component component,
            Consumer<SearchSpec<Component>> spec) {
        SearchSpec<Component> searchSpec = new SearchSpec<>(Component.class);
        spec.accept(searchSpec);
        return searchSpec.toPredicate().test(component);
    }

    /**
     * Fires {@link FocusNotifier.FocusEvent} on the component, but only if it's
     * editable.
     *
     * @param component
     *            the component, not null.
     * @param <T>
     *            the component type
     */
    public static <T extends Component & Focusable<?>> void _focus(
            T component) {
        checkEditableByUser(component);
        ComponentUtil.fireEvent(component,
                new FocusNotifier.FocusEvent<T>(component, true, null));
    }

    /**
     * Fires {@link BlurNotifier.BlurEvent} on the component, but only if it's
     * editable.
     *
     * @param component
     *            the component, not null.
     * @param <T>
     *            the component type
     */
    public static <T extends Component & Focusable<?>> void _blur(T component) {
        checkEditableByUser(component);
        ComponentUtil.fireEvent(component,
                new BlurNotifier.BlurEvent<T>(component, true, null));
    }

    /**
     * Closes the UI and simulates the end of the request. The
     * {@link UI#close()} is called unless the UI is already closing, and then
     * the UI is removed from its session, which fires the detach listeners and
     * makes the UI and all of its components detached.
     *
     * @param ui
     *            the UI, not null.
     */
    public static void _close(UI ui) {
        if (!ui.isClosing()) {
            ui.close();
        }
        // Mock closing of UI after request handled.
        ui.getInternals().getSession().removeUI(ui);
    }

    /**
     * Returns a fetch limit that is safe to pass to data providers.
     *
     * @return the fetch limit.
     */
    public static int get_saneFetchLimit() {
        // don't use high value otherwise Vaadin 19+ will calculate negative
        // limit and will pass it to SizeVerifier, failing instantly.
        return Integer.MAX_VALUE / 1000;
    }
}
