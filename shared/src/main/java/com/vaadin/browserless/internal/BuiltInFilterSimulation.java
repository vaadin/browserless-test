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
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;

import com.vaadin.flow.dom.DomEventFilter;
import com.vaadin.flow.js.JsCall;

/**
 * Simulates the filters built into Flow, created by the static factories of
 * {@link DomEventFilter} such as
 * {@link DomEventFilter#isClickCountBetween(int, int)}, which
 * {@code ClickNotifier} uses for its single click and double click listeners.
 * <p>
 * Flow declares the built-ins in a package-private interface, which can neither
 * be implemented here nor have its methods invoked through
 * {@link JsCall#invokeOn(Object)}. A built-in is therefore simulated by the
 * method name and arguments of its call, rather than by a
 * {@link DeclaredFunctionSimulation}. A built-in without a simulation here,
 * such as one that matches a CSS selector, is handled like any declared
 * function without a simulation.
 * <p>
 * For internal use only.
 */
final class BuiltInFilterSimulation {

    /**
     * The package-private interface that declares the built-ins.
     */
    private static final Class<?> DEFINITION_TYPE = DomEventFilter
            .isPrimaryButton().getDeclaredCall().definitionType();

    /**
     * The simulated filters, by the name of the method that declares them. A
     * comparison with an undefined property is false, as in JavaScript.
     */
    private static final Map<String, BiPredicate<ClientDomEvent, List<Object>>> FILTERS = Map
            .of(
                    // event.button === $0
                    "isButton",
                    (event, args) -> event
                            .property("button") instanceof Double button
                            && button == (int) args.get(0),
                    // $0.includes(event.key)
                    "isKey",
                    (event, args) -> Arrays.asList((String[]) args.get(0))
                            .contains(event.property("key")),
                    // $0.includes(event.code)
                    "isCode",
                    (event, args) -> Arrays.asList((String[]) args.get(0))
                            .contains(event.property("code")),
                    // event.detail >= $0 && event.detail <= $1
                    "isClickCountBetween",
                    (event, args) -> event
                            .property("detail") instanceof Double detail
                            && detail >= (Integer) args.get(0)
                            && detail <= (Integer) args.get(1),
                    // event.composedPath()[0] === element: the event is
                    // dispatched on the element that listens for it
                    "isTargetSelf", (event, args) -> true);

    private BuiltInFilterSimulation() {
    }

    /**
     * Finds the simulation of the built-in filter the given call declares.
     *
     * @param call
     *            the declared call of a filter or event data, not {@code null}
     * @return the simulation, taking the event and the arguments of the call,
     *         or {@code null} if the call is not of a simulated built-in filter
     */
    static BiPredicate<ClientDomEvent, List<Object>> findFilter(JsCall call) {
        return call.definitionType() == DEFINITION_TYPE
                ? FILTERS.get(call.methodName())
                : null;
    }
}
