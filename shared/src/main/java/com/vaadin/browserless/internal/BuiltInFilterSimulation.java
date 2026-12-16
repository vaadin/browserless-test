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

import java.util.Arrays;

import com.vaadin.flow.dom.DomEventFilter;

/**
 * Simulates the built-in filters that the static methods of
 * {@link DomEventFilter} create, such as
 * {@link DomEventFilter#isClickCountBetween(int, int)} that the single click
 * and double click listeners of {@code ClickNotifier} use.
 * <p>
 * The filters are declared by {@code BuiltInDomEventJs}, an interface of Flow
 * that is not public, so this class cannot implement it. It declares public
 * methods with the same names and parameters instead, which
 * {@link DeclaredFunctionSimulation#run} finds by name. Once that interface is
 * public in {@code vaadin/flow}, this class should implement it, so that a
 * changed method fails to compile here. A built-in filter without such a
 * method, such as {@link DomEventFilter#isTargetMatching(String)}, is not
 * simulated.
 * <p>
 * The deprecated {@code ClickNotifier.ClickFiltersJs} declares the same
 * {@code isClickCountBetween} method, so this class simulates it too.
 * <p>
 * For internal use only.
 */
final class BuiltInFilterSimulation extends DeclaredFunctionSimulation {

    /**
     * The Flow interface that declares the built-in filters. It is not public,
     * so it is taken from the filter that {@link DomEventFilter#isTargetSelf()}
     * creates.
     */
    static final Class<?> DEFINITION_TYPE = DomEventFilter.isTargetSelf()
            .getDeclaredCall().definitionType();

    BuiltInFilterSimulation(ClientDomEvent event) {
        super(event);
    }

    /**
     * Simulates {@link DomEventFilter#isButton(int)}.
     *
     * @param button
     *            the button to pass events for
     * @return {@code null}, see {@link #answer(Object)}
     */
    public DomEventFilter isButton(int button) {
        // event.button === button
        return answer(
                Double.valueOf(button).equals(event().property("button")));
    }

    /**
     * Simulates {@link DomEventFilter#isKey(String...)}.
     *
     * @param keys
     *            the key values to pass events for
     * @return {@code null}, see {@link #answer(Object)}
     */
    public DomEventFilter isKey(String... keys) {
        // keys.includes(event.key)
        return answer(Arrays.asList(keys).contains(event().property("key")));
    }

    /**
     * Simulates {@link DomEventFilter#isCode(String...)}.
     *
     * @param codes
     *            the key codes to pass events for
     * @return {@code null}, see {@link #answer(Object)}
     */
    public DomEventFilter isCode(String... codes) {
        // codes.includes(event.code)
        return answer(Arrays.asList(codes).contains(event().property("code")));
    }

    /**
     * Simulates {@link DomEventFilter#isClickCountBetween(int, int)}.
     *
     * @param min
     *            the lowest click count to pass
     * @param max
     *            the highest click count to pass
     * @return {@code null}, see {@link #answer(Object)}
     */
    public DomEventFilter isClickCountBetween(int min, int max) {
        // event.detail >= min && event.detail <= max, where a comparison with
        // undefined is false
        return answer(event().property("detail") instanceof Double detail
                && detail >= min && detail <= max);
    }

    /**
     * Simulates {@link DomEventFilter#isTargetSelf()}.
     *
     * @return {@code null}, see {@link #answer(Object)}
     */
    public DomEventFilter isTargetSelf() {
        // The event is dispatched on the element that listens for it, so the
        // element is always the target
        return answer(true);
    }
}
