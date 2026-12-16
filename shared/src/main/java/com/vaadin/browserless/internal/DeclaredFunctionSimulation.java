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

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Optional;

import com.vaadin.flow.dom.DomEventData;
import com.vaadin.flow.dom.DomEventFilter;
import com.vaadin.flow.js.JsCall;

/**
 * A Java simulation of a JavaScript function that a {@code @JsDefinition}
 * interface declares as a filter or as event data of a DOM event listener,
 * which the browser runs when the event occurs.
 * <p>
 * A simulation implements the definition interface and runs the declared
 * function against one {@link ClientDomEvent}. The methods of the interface
 * return the {@link DomEventFilter} or {@link DomEventData} that the server
 * registers, not the value the function returns in the browser, so a method
 * hands that value to {@link #answer(Object)} instead and returns what it
 * returns:
 *
 * <pre>
 * public DomEventFilter isButton(int button) {
 *     return answer(Double.valueOf(button).equals(event().property("button")));
 * }
 * </pre>
 * <p>
 * A definition interface that is not public cannot be implemented. A simulation
 * of it declares public methods with the same names and parameters instead, see
 * {@link #run(JsCall)}.
 * <p>
 * Simulations are registered in {@link ClientDomEvent}, by the definition
 * interface they simulate.
 * <p>
 * For internal use only.
 */
abstract class DeclaredFunctionSimulation {

    private final ClientDomEvent event;
    private Object value;

    /**
     * Creates a simulation that runs against the given event.
     *
     * @param event
     *            the event the declared function runs for, not {@code null}
     */
    protected DeclaredFunctionSimulation(ClientDomEvent event) {
        this.event = event;
    }

    /**
     * Gets the event the declared function runs for.
     *
     * @return the event, not {@code null}
     */
    protected final ClientDomEvent event() {
        return event;
    }

    /**
     * Records the value that the declared function returns in the browser.
     *
     * @param value
     *            the value, a {@link Boolean}, {@link Double} or
     *            {@link String}, or {@code null} for {@code undefined}
     * @param <T>
     *            the return type of the simulated method
     * @return {@code null}, to be returned by the simulated method
     */
    protected final <T> T answer(Object value) {
        this.value = value;
        return null;
    }

    /**
     * Runs a call of the simulated definition interface on this simulation. A
     * simulation that implements the interface runs the called method. Any
     * other simulation runs its public method that has the name and the
     * parameter count of the called method, if it has one.
     *
     * @param call
     *            the call of the declared function, not {@code null}
     * @return {@code true} if the call was run, {@code false} if this
     *         simulation has no method for it
     */
    final boolean run(JsCall call) {
        if (call.definitionType().isInstance(this)) {
            call.invokeOn(this);
            return true;
        }
        Optional<Method> method = Arrays.stream(getClass().getMethods()).filter(
                candidate -> candidate.getName().equals(call.methodName())
                        && candidate.getParameterCount() == call.arguments()
                                .size()
                        && !Modifier.isStatic(candidate.getModifiers()))
                .findFirst();
        if (method.isEmpty()) {
            return false;
        }
        try {
            method.get().invoke(this, call.arguments().toArray());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new IllegalStateException(e.getCause());
        }
        return true;
    }

    /**
     * Gets the value recorded with {@link #answer(Object)}.
     *
     * @return the value, or {@code null} for {@code undefined}
     */
    final Object value() {
        return value;
    }
}
