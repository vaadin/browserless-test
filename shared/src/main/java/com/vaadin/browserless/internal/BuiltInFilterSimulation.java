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

import com.vaadin.flow.component.ClickNotifier.ClickFiltersJs;
import com.vaadin.flow.dom.BuiltInDomEventJs;
import com.vaadin.flow.dom.DomEventData;
import com.vaadin.flow.dom.DomEventFilter;

/**
 * Simulates the built-in filters that the static methods of
 * {@link DomEventFilter} create, such as
 * {@link DomEventFilter#isClickCountBetween(int, int)} that the single click
 * and double click listeners of {@code ClickNotifier} use.
 * <p>
 * The built-in filters that need a browser, such as
 * {@link DomEventFilter#isTargetMatching(String)}, and the built-in event data
 * are not simulated.
 * <p>
 * The deprecated {@code ClickNotifier.ClickFiltersJs} declares the same
 * {@code isClickCountBetween} method, so this class simulates it too.
 * <p>
 * For internal use only.
 */
final class BuiltInFilterSimulation extends DeclaredFunctionSimulation
        implements BuiltInDomEventJs, ClickFiltersJs {

    BuiltInFilterSimulation(ClientDomEvent event) {
        super(event);
    }

    @Override
    public DomEventFilter isButton(int button) {
        // event.button === button
        return answer(
                Double.valueOf(button).equals(event().property("button")));
    }

    @Override
    public DomEventFilter isKey(String... keys) {
        // keys.includes(event.key)
        return answer(Arrays.asList(keys).contains(event().property("key")));
    }

    @Override
    public DomEventFilter isCode(String... codes) {
        // codes.includes(event.code)
        return answer(Arrays.asList(codes).contains(event().property("code")));
    }

    @Override
    public DomEventFilter isClickCountBetween(int min, int max) {
        // event.detail >= min && event.detail <= max, where a comparison with
        // undefined is false
        return answer(event().property("detail") instanceof Double detail
                && detail >= min && detail <= max);
    }

    @Override
    public DomEventFilter isTargetSelf() {
        // The event is dispatched on the element that listens for it, so the
        // element is always the target
        return answer(true);
    }

    @Override
    public DomEventFilter isTargetMatching(String selector) {
        return unsupported();
    }

    @Override
    public DomEventFilter isOutsideEditableField() {
        return unsupported();
    }

    @Override
    public DomEventData<String> closestAttribute(String selector,
            String attribute) {
        return unsupported();
    }

    @Override
    public DomEventData<String> clipboardData(String mimeType) {
        return unsupported();
    }
}
