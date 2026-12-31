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

import java.util.Collection;
import java.util.List;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.data.provider.DataProvider;

/**
 * Teaches the mocked environment about specific component types, so the
 * environment itself only depends on Flow.
 * <p>
 * The component tree walk, the pretty printer, the dialog clean-up and the
 * label, caption and data provider lookups ask every registered implementation
 * before falling back to what Flow alone can tell. The label lookup is the
 * exception: a component's own {@link com.vaadin.flow.component.HasLabel} label
 * wins, so {@link #getLabel(Component)} is only asked for components that don't
 * implement it. An implementation is registered with
 * {@link java.util.ServiceLoader}, in
 * {@code META-INF/services/com.vaadin.browserless.internal.ComponentSupport}.
 * Every method has a default that handles nothing, so an implementation only
 * overrides what its components need.
 * <p>
 * Implementations are consulted in {@link java.util.ServiceLoader} order. For
 * {@link #getAllChildren(Component)}, {@link #getDataProvider(Component)},
 * {@link #getLabel(Component)} and {@link #getCaption(Component)} the first
 * implementation that handles the component wins. The other methods combine the
 * answers of all implementations: {@link #isClosedDialog(Component)} and
 * {@link #firesClosedEvent(Component)} apply if any implementation returns
 * true, {@link #getDialogTypes()} uses the types of all implementations
 * together, and {@link #describe(Component, List)} and
 * {@link #applyResponse(Component)} ask every implementation.
 * <p>
 * This is an internal extension point and may change without notice.
 * 
 * @since 25.4
 */
public interface ComponentSupport {

    /**
     * Returns all children of the component as seen by component lookups,
     * including the ones that are not part of the regular component hierarchy,
     * such as a Grid's header components.
     *
     * @param component
     *            the component, not null.
     * @return the children, or {@code null} if this implementation doesn't
     *         handle the component.
     */
    default List<Component> getAllChildren(Component component) {
        return null;
    }

    /**
     * Checks whether the component is a closed dialog that a browser would have
     * removed from the DOM after closing it. Such components are removed from
     * the UI after every round trip. The component is removed if any
     * implementation returns true.
     *
     * @param component
     *            the component, not null.
     * @return true if the component should be removed.
     */
    default boolean isClosedDialog(Component component) {
        return false;
    }

    /**
     * Returns the dialog types that {@link Locator#_expectNoDialogs()} checks
     * for. The types of all implementations are checked together.
     *
     * @return the dialog types, not null.
     */
    default Collection<Class<? extends Component>> getDialogTypes() {
        return List.of();
    }

    /**
     * Checks whether the component is an overlay whose client-side part fires a
     * {@code closed} DOM event once it has closed, which the mocked environment
     * then simulates. The event is simulated if any implementation returns
     * true.
     *
     * @param component
     *            the component, not null.
     * @return true if the {@code closed} event should be simulated.
     */
    default boolean firesClosedEvent(Component component) {
        return false;
    }

    /**
     * Does what the client-side part of the component does when the browser
     * gets a response from the server, such as keeping the state of the
     * component's parts in step. Called for every component attached to the UI
     * each time the simulated client gets a response, before the JavaScript in
     * the response runs. Every implementation is asked, in order.
     *
     * @param component
     *            the component, not null.
     */
    default void applyResponse(Component component) {
    }

    /**
     * Adds component-specific details to the one-line description produced by
     * {@link PrettyPrintTree#toPrettyString(Component)}. Every implementation
     * is asked, in order.
     *
     * @param component
     *            the component, not null.
     * @param description
     *            the description parts collected so far, to add to.
     */
    default void describe(Component component, List<String> description) {
    }

    /**
     * Returns the data provider currently set to the component.
     *
     * @param component
     *            the component, not null.
     * @return the data provider, or {@code null} if this implementation doesn't
     *         handle the component or none is set.
     */
    default DataProvider<?, ?> getDataProvider(Component component) {
        return null;
    }

    /**
     * Returns the label of a component that doesn't implement
     * {@link com.vaadin.flow.component.HasLabel}.
     *
     * @param component
     *            the component, not null.
     * @return the label, an empty string if the component has none, or
     *         {@code null} if this implementation doesn't handle the component.
     */
    default String getLabel(Component component) {
        return null;
    }

    /**
     * Returns the caption of a component that shows it directly on itself, such
     * as a button's text.
     *
     * @param component
     *            the component, not null.
     * @return the caption, or {@code null} if this implementation doesn't
     *         handle the component.
     */
    default String getCaption(Component component) {
        return null;
    }
}
