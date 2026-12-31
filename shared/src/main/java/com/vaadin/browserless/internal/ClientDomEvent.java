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

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.LoggerFactory;
import tools.jackson.databind.node.ObjectNode;

import com.vaadin.flow.component.ClickNotifier.ClickFiltersJs;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.KeyModifier;
import com.vaadin.flow.component.ShortcutRegistration.ShortcutFilterJs;
import com.vaadin.flow.dom.BuiltInDomEventJs;
import com.vaadin.flow.dom.DomEvent;
import com.vaadin.flow.dom.Element;
import com.vaadin.flow.dom.Node;
import com.vaadin.flow.dom.ShadowRoot;
import com.vaadin.flow.internal.JacksonUtils;
import com.vaadin.flow.internal.JavaScriptSemantics;
import com.vaadin.flow.internal.nodefeature.ElementListenerMap;
import com.vaadin.flow.internal.nodefeature.ElementListenerMap.SnippetEntry;
import com.vaadin.flow.js.JsCall;
import com.vaadin.flow.shared.JsonConstants;

/**
 * A DOM event as the browser dispatches it to the Flow client.
 * <p>
 * When the browser dispatches an event, the Flow client evaluates every
 * JavaScript expression the server registered for that event type — event data
 * expressions, listener filters and the {@code event.preventDefault()} calls
 * added by {@code DomListenerRegistration.preventDefault()} — against the
 * native event object, and sends the results to the server as the event data.
 * This class does the same for a simulated event, so that filtered listeners
 * see the same data as in the browser, and whether a listener prevented the
 * default action is known when the event is dispatched, as in the browser.
 * <p>
 * A mouse, keyboard or input event, such as {@code click} or {@code keydown},
 * bubbles like a native one: it is dispatched on the target element first, then
 * on each of its ancestors. A shadow root is crossed to its host. The ancestors
 * are collected before any expression is evaluated. Calling
 * {@code stopPropagation()} on the event stops it from reaching the next
 * ancestor. The expressions of every element on the way are evaluated when the
 * event is dispatched, before any listener runs on the server, so a listener
 * cannot change whether the default action is prevented. An event of any other
 * type, such as {@code focus} or {@code change}, reaches only the target.
 * <p>
 * Only the subset of JavaScript that such expressions use is supported:
 * property reads and the {@code preventDefault()}, {@code stopPropagation()}
 * and {@code getModifierState()} calls on {@code event}, literals, {@code !},
 * {@code &&}, {@code ||}, comparisons and parentheses. Filters and event data
 * declared as JavaScript functions of the bundle, rather than as expressions,
 * are run by a {@link DeclaredFunctionSimulation} of the declared function,
 * registered by its {@code @JsDefinition} interface.
 * <p>
 * An expression outside that subset, or a declared function without a
 * simulation, cannot be run without a browser:
 * <ul>
 * <li>Event data is left out, as if it were undefined.</li>
 * <li>A declared filter does not match, so its listener is not called, and a
 * warning is logged. This includes Flow's own built-in filters that are not
 * simulated, such as {@code DomEventFilter.isTargetMatching(String)}.</li>
 * <li>If it may prevent the default action on the target element,
 * {@link #isDefaultPrevented()} fails. The event can still be fired, for
 * callers that don't need to know. On an ancestor, the default action is
 * assumed not to be prevented, and a warning is logged.</li>
 * <li>If it may stop the propagation on an element that has ancestors, it is
 * assumed not to stop it: the event bubbles on, and a warning is logged.</li>
 * </ul>
 * An expression may prevent the default action or stop the propagation if it
 * calls {@code preventDefault()} or {@code stopPropagation()}. A declared
 * filter may do either, as its body cannot be inspected. Flow's built-in
 * filters only decide whether the listener is called. A
 * {@code preventDefault()} on the registration makes it unknown whether the
 * default action is prevented. A {@code stopPropagation()} on it makes it
 * unknown whether the propagation is stopped. A warning names the event type,
 * the element, the expression or filter and what is assumed.
 * <p>
 * For internal use only.
 * 
 * @since 25.4
 */
public final class ClientDomEvent {

    /**
     * The simulations of declared functions, by the {@code @JsDefinition}
     * interface that declares them.
     */
    private static final Map<Class<?>, Function<ClientDomEvent, DeclaredFunctionSimulation>> SIMULATIONS = Map
            .of(ShortcutFilterJs.class, KeydownFilterSimulation::new,
                    BuiltInDomEventJs.class, BuiltInFilterSimulation::new,
                    ClickFiltersJs.class, BuiltInFilterSimulation::new);

    /**
     * The properties of the event object that report a modifier, by the name
     * {@code getModifierState()} takes.
     */
    private static final Map<String, String> MODIFIER_PROPERTIES = Map.of(
            "Control", "ctrlKey", "Shift", "shiftKey", "Alt", "altKey", "Meta",
            "metaKey");

    /**
     * The event types that bubble and cross shadow roots in the browser.
     */
    private static final Set<String> BUBBLING_TYPES = Set.of("click",
            "dblclick", "auxclick", "contextmenu", "mousedown", "mouseup",
            "pointerdown", "pointerup", "keydown", "keyup", "keypress", "input",
            "beforeinput");

    /**
     * The properties of the event object of a plain left click, matching the
     * data {@code Clickable.click()} sends.
     */
    private static final Map<String, Object> LEFT_CLICK = Map.of("button", 0,
            "detail", 1, "screenX", 0, "screenY", 0, "clientX", 0, "clientY", 0,
            "ctrlKey", false, "shiftKey", false, "altKey", false, "metaKey",
            false);

    private final String type;
    private final Map<String, Object> properties;
    private final Set<String> modifierState;
    /**
     * The elements the event reached, the target first, with the event data
     * evaluated for each.
     */
    private final List<Dispatch> dispatches = new ArrayList<>();
    private Dispatch current;
    private boolean defaultPrevented;
    private boolean propagationStopped;
    private boolean ancestorsLeft;
    private String unknownPreventDefault;

    private ClientDomEvent(String type, Map<String, Object> properties,
            Set<String> modifierState) {
        this.type = type;
        this.properties = properties;
        this.modifierState = modifierState;
    }

    /**
     * Dispatches an event of the given type on the given element, the way the
     * browser does: a mouse, keyboard or input event bubbles from the element
     * through its ancestors, and the expressions registered on each element it
     * reaches are evaluated against an event object with the given properties,
     * giving the event data and whether the default action was prevented.
     * <p>
     * The event is not yet sent to the server, see {@link #fire()}.
     *
     * @param element
     *            the element the event is dispatched on, not {@code null}
     * @param type
     *            the event type, e.g. {@code click}, not {@code null}
     * @param properties
     *            the properties of the native event object, e.g.
     *            {@code button}; values are {@link Boolean}, {@link Number} or
     *            {@link String}
     * @return the dispatched event
     */
    public static ClientDomEvent dispatch(Element element, String type,
            Map<String, ?> properties) {
        return dispatch(element, type, properties, Set.of());
    }

    /**
     * Dispatches the {@code click} event of a plain left click on the given
     * element, without modifiers, the way the browser does when the user clicks
     * it once. See {@link #dispatch(Element, String, Map)}.
     *
     * @param element
     *            the element the event is dispatched on, not {@code null}
     * @return the dispatched event
     */
    public static ClientDomEvent dispatchClick(Element element) {
        return dispatch(element, "click", LEFT_CLICK);
    }

    /**
     * Dispatches a {@code keydown} event of the given key on the given element,
     * with the given modifiers pressed, the way the browser does when the user
     * presses the keys. The event has both the {@code key} and the {@code code}
     * of the key, see {@link KeyboardKey}. See
     * {@link #dispatch(Element, String, Map)}.
     *
     * @param element
     *            the element the event is dispatched on, not {@code null}
     * @param key
     *            the pressed key, not {@code null}
     * @param modifiers
     *            the modifiers held down while the key is pressed, not
     *            {@code null}
     * @return the dispatched event
     */
    public static ClientDomEvent dispatchKeyDown(Element element, Key key,
            Collection<? extends Key> modifiers) {
        Set<String> modifierState = modifiers.stream()
                .map(modifier -> modifier.getKeys().getFirst())
                .collect(Collectors.toUnmodifiableSet());
        KeyboardKey keyboardKey = KeyboardKey.of(key);
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("key", keyboardKey.key());
        properties.put("code", keyboardKey.code());
        properties.put("shiftKey",
                modifierState.contains(KeyModifier.SHIFT.getKeys().getFirst()));
        properties.put("ctrlKey", modifierState
                .contains(KeyModifier.CONTROL.getKeys().getFirst()));
        properties.put("altKey",
                modifierState.contains(KeyModifier.ALT.getKeys().getFirst()));
        properties.put("metaKey",
                modifierState.contains(KeyModifier.META.getKeys().getFirst()));
        return dispatch(element, "keydown", properties, modifierState);
    }

    private static ClientDomEvent dispatch(Element element, String type,
            Map<String, ?> properties, Set<String> modifierState) {
        Map<String, Object> eventProperties = new LinkedHashMap<>(properties);
        eventProperties.putIfAbsent("type", type);
        ClientDomEvent event = new ClientDomEvent(type, eventProperties,
                modifierState);
        List<Element> path = propagationPath(element, type);
        for (int i = 0; i < path.size(); i++) {
            event.ancestorsLeft = i < path.size() - 1;
            event.dispatchOn(path.get(i));
            if (event.propagationStopped) {
                break;
            }
        }
        return event;
    }

    private static List<Element> propagationPath(Element target, String type) {
        if (!BUBBLING_TYPES.contains(type)) {
            return List.of(target);
        }
        List<Element> path = new ArrayList<>();
        Node<?> node = target;
        while (node != null) {
            if (node instanceof ShadowRoot shadowRoot) {
                node = shadowRoot.getHost();
            } else {
                Element element = (Element) node;
                path.add(element);
                node = element.getParentNode();
            }
        }
        return path;
    }

    private void dispatchOn(Element element) {
        current = new Dispatch(element, receivesEvents(element),
                JacksonUtils.createObjectNode());
        dispatches.add(current);
        ElementListenerMap listeners = element.getNode()
                .getFeature(ElementListenerMap.class);
        for (String expression : listeners.getExpressions(type)) {
            // Property synchronization and event target mapping are resolved
            // by the client itself, they are not simulated
            if (!expression.startsWith(JsonConstants.SYNCHRONIZE_PROPERTY_TOKEN)
                    && !expression.startsWith(
                            JsonConstants.MAP_STATE_NODE_EVENT_DATA)) {
                evaluate(expression);
            }
        }
        for (SnippetEntry snippet : listeners.getSnippetEntries(type)) {
            run(snippet);
        }
    }

    /**
     * Gets whether an expression called {@code event.preventDefault()} while
     * the event was dispatched.
     *
     * @return {@code true} if the default action of the event was prevented
     * @throws IllegalStateException
     *             if an expression or a declared filter on the target element
     *             may prevent the default action and cannot be run without a
     *             browser
     */
    public boolean isDefaultPrevented() {
        if (unknownPreventDefault != null) {
            throw new IllegalStateException(unknownPreventDefault);
        }
        return defaultPrevented;
    }

    /**
     * Sends the event to the server, running the listeners whose filter
     * matched, on the target element first and then on the ancestors the event
     * reached. An element that can no longer receive events from the client
     * when its turn comes, such as one a listener detached, is skipped, as the
     * server ignores an event for it.
     */
    public void fire() {
        for (Dispatch dispatch : dispatches) {
            Element element = dispatch.element();
            if (dispatch.receivedEvents() && !receivesEvents(element)) {
                continue;
            }
            element.getNode().getFeature(ElementListenerMap.class).fireEvent(
                    new DomEvent(element, type, dispatch.eventData()));
        }
    }

    private static boolean receivesEvents(Element element) {
        return element.getNode().isAttached()
                && !element.getNode().isInactive();
    }

    private void evaluate(String expression) {
        Object value;
        try {
            value = new Parser(this, expression).parse();
        } catch (UnsupportedExpressionException e) {
            String message = "Cannot evaluate the" + " expression '"
                    + expression + "' of a DOM event"
                    + " listener without a browser. Only property reads"
                    + " and preventDefault(), stopPropagation() or"
                    + " getModifierState() calls"
                    + " on 'event', literals, '!', '&&', '||',"
                    + " comparisons and parentheses are supported.";
            // Event data that needs a browser to compute is left out, as an
            // undefined value would be, without a warning as that is common
            List<String> assumptions = new ArrayList<>();
            if (expression.contains("preventDefault")) {
                unknownPreventDefault(message, assumptions);
            }
            if (expression.contains("stopPropagation")) {
                unknownPropagation(assumptions);
            }
            warn("the expression '" + expression + "'", assumptions);
            return;
        }
        putEventData(expression, value);
    }

    private void run(SnippetEntry snippet) {
        JsCall call = snippet.call();
        Function<ClientDomEvent, DeclaredFunctionSimulation> simulationFactory = SIMULATIONS
                .get(call.definitionType());
        DeclaredFunctionSimulation simulation = simulationFactory != null
                ? simulationFactory.apply(this)
                : null;
        Object value;
        if (simulation != null && simulation.run(call)) {
            value = simulation.value();
        } else if (snippet.filter() || snippet.sideEffect() != null) {
            List<String> assumptions = new ArrayList<>();
            boolean builtIn = call.definitionType() == BuiltInDomEventJs.class;
            if (snippet.filter()) {
                assumptions.add("the listener is not called");
            }
            if (builtIn) {
                // Flow's own filters only tell whether the listener is called,
                // so only a side effect of the registration, run when the
                // filter passes, makes the outcome it names unknown
                if ("stopPropagation".equals(snippet.sideEffect())) {
                    unknownPropagation(assumptions);
                } else if (snippet.sideEffect() != null) {
                    unknownPreventDefault(cannotRun(call), assumptions);
                }
            } else if (snippet.filter()) {
                // The declared body may prevent the default action or stop
                // the propagation, also through a helper of the bundle. A side
                // effect of the registration runs only when the filter passes,
                // so the filter decides for it as well.
                unknownPreventDefault(cannotRun(call), assumptions);
                unknownPropagation(assumptions);
            }
            warn("the filter " + call.definitionType().getName() + "."
                    + call.methodName() + "()", assumptions);
            return;
        } else {
            // Event data that needs a browser to compute is left out, as an
            // undefined value would be
            return;
        }
        putEventData(snippet.key(), value);
        if (snippet.sideEffect() != null
                && JavaScriptSemantics.isTrueish(value)) {
            invoke(snippet.sideEffect(), snippet.key());
        }
    }

    /**
     * Records that an expression or filter may prevent the default action and
     * cannot be run. On the target, {@link #isDefaultPrevented()} then fails
     * with the given message. On an ancestor, the default action is assumed not
     * to be prevented.
     */
    private void unknownPreventDefault(String message,
            List<String> assumptions) {
        if (isAtTarget()) {
            unknownPreventDefault = message;
        } else {
            assumptions.add("it is assumed not to prevent the default action");
        }
    }

    /**
     * Records that an expression or filter may stop the propagation and cannot
     * be run. It is assumed not to stop it, so the event bubbles on.
     */
    private void unknownPropagation(List<String> assumptions) {
        if (ancestorsLeft) {
            assumptions.add("it is assumed not to stop the propagation,"
                    + " so the event bubbles to the ancestors");
        }
    }

    private void warn(String source, List<String> assumptions) {
        if (assumptions.isEmpty()) {
            return;
        }
        Element element = current.element();
        String component = element.getComponent()
                .map(c -> " of " + c.getClass().getName()).orElse("");
        LoggerFactory.getLogger(ClientDomEvent.class).warn(
                "Cannot run {} of a '{}' listener on <{}>{} without a browser: {}.",
                source, type, element.getTag(), component,
                String.join(", and ", assumptions));
    }

    private static String cannotRun(JsCall call) {
        return "Cannot run the JavaScript function declared by "
                + call.definitionType().getName() + "." + call.methodName()
                + "() for a DOM event listener without a browser.";
    }

    /**
     * Gets a property of the native event object, as the declared function
     * reads it: numbers are {@link Double}.
     *
     * @param name
     *            the name of the property, e.g. {@code key}
     * @return the value, or {@code null} if it is undefined
     */
    Object property(String name) {
        return read(name);
    }

    /**
     * Gets whether a modifier is pressed, as {@code event.getModifierState()}
     * tells it: a modifier of the pressed keys, or one of the modifiers that
     * the {@code ctrlKey}, {@code shiftKey}, {@code altKey} and {@code metaKey}
     * properties report.
     *
     * @param name
     *            the name of the modifier, e.g. {@code Control}
     * @return {@code true} if the modifier is pressed
     */
    boolean isModifierPressed(String name) {
        if (modifierState.contains(name)) {
            return true;
        }
        String property = MODIFIER_PROPERTIES.get(name);
        return property != null
                && JavaScriptSemantics.isTrueish(read(property));
    }

    /**
     * Gets whether the event is being dispatched on its target, rather than on
     * an ancestor it bubbled to.
     *
     * @return {@code true} if the element now dispatched on is the target
     */
    boolean isAtTarget() {
        return dispatches.size() == 1;
    }

    /**
     * Prevents the default action of the event, as
     * {@code event.preventDefault()} does.
     */
    void preventDefault() {
        defaultPrevented = true;
    }

    /**
     * Stops the event from bubbling to the next ancestor, as
     * {@code event.stopPropagation()} does. The other expressions of the
     * element the event is dispatched on are still evaluated.
     */
    void stopPropagation() {
        propagationStopped = true;
    }

    private void putEventData(String expression, Object value) {
        if (value instanceof Boolean bool) {
            current.eventData().put(expression, bool);
        } else if (value instanceof Double number) {
            if (number == Math.rint(number) && !Double.isInfinite(number)) {
                current.eventData().put(expression, number.longValue());
            } else {
                current.eventData().put(expression, number);
            }
        } else if (value instanceof String string) {
            current.eventData().put(expression, string);
        }
        // undefined is left out, as JSON.stringify does
    }

    private Object invoke(String method, String expression) {
        switch (method) {
        case "preventDefault" -> defaultPrevented = true;
        case "stopPropagation" -> stopPropagation();
        default -> throw unsupported(expression);
        }
        return null;
    }

    private Object read(String property) {
        if ("defaultPrevented".equals(property)) {
            return defaultPrevented;
        }
        Object value = properties.get(property);
        return value instanceof Number number ? number.doubleValue() : value;
    }

    /**
     * The event as dispatched on one element.
     *
     * @param element
     *            the element the event reached
     * @param receivedEvents
     *            whether the element could receive events from the client when
     *            the event reached it: attached and active
     * @param eventData
     *            the event data evaluated for the listeners of the element
     */
    private record Dispatch(Element element, boolean receivedEvents,
            ObjectNode eventData) {
    }

    private static UnsupportedExpressionException unsupported(
            String expression) {
        return new UnsupportedExpressionException(expression);
    }

    private static final class UnsupportedExpressionException
            extends RuntimeException {
        private UnsupportedExpressionException(String expression) {
            super(expression, null, false, false);
        }
    }

    /**
     * Recursive descent parser that evaluates the expression while parsing.
     * Like JavaScript, {@code &&} and {@code ||} short-circuit, so a call on
     * the skipped side has no effect.
     */
    private static final class Parser {

        private final ClientDomEvent event;
        private final String expression;
        private final List<String> tokens;
        private int position;

        private Parser(ClientDomEvent event, String expression) {
            this.event = event;
            this.expression = expression;
            this.tokens = tokenize(expression);
        }

        private Object parse() {
            Object value = or(true);
            if (position != tokens.size()) {
                throw unsupported(expression);
            }
            return value;
        }

        private Object or(boolean evaluate) {
            Object value = and(evaluate);
            while (accept("||")) {
                boolean done = !evaluate
                        || JavaScriptSemantics.isTrueish(value);
                Object right = and(!done);
                if (!done) {
                    value = right;
                }
            }
            return value;
        }

        private Object and(boolean evaluate) {
            Object value = comparison(evaluate);
            while (accept("&&")) {
                boolean done = !evaluate
                        || !JavaScriptSemantics.isTrueish(value);
                Object right = comparison(!done);
                if (!done) {
                    value = right;
                }
            }
            return value;
        }

        private Object comparison(boolean evaluate) {
            Object left = unary(evaluate);
            String operator = peek();
            if (operator != null
                    && List.of("===", "!==", "==", "!=", "<", ">", "<=", ">=")
                            .contains(operator)) {
                position++;
                Object right = unary(evaluate);
                return evaluate ? compare(operator, left, right) : null;
            }
            return left;
        }

        private Object unary(boolean evaluate) {
            if (accept("!")) {
                return !JavaScriptSemantics.isTrueish(unary(evaluate));
            }
            return primary(evaluate);
        }

        private Object primary(boolean evaluate) {
            String token = next();
            if ("(".equals(token)) {
                Object value = or(evaluate);
                expect(")");
                return value;
            }
            if (token.startsWith("'") || token.startsWith("\"")) {
                return token.substring(1, token.length() - 1);
            }
            if (Character.isDigit(token.charAt(0))) {
                return Double.parseDouble(token);
            }
            switch (token) {
            case "true":
                return true;
            case "false":
                return false;
            case "null", "undefined":
                return null;
            case "event":
                return member(evaluate);
            default:
                throw unsupported(expression);
            }
        }

        private Object member(boolean evaluate) {
            expect(".");
            String name = identifier();
            if (accept("(")) {
                if ("getModifierState".equals(name)) {
                    Object modifier = or(evaluate);
                    expect(")");
                    // A modifier that is not a string is never pressed
                    return evaluate
                            ? modifier instanceof String string
                                    && event.isModifierPressed(string)
                            : null;
                }
                expect(")");
                return evaluate ? event.invoke(name, expression) : null;
            }
            if (".".equals(peek())) {
                // Nested objects such as event.target are not simulated
                throw unsupported(expression);
            }
            return evaluate ? event.read(name) : null;
        }

        private static Object compare(String operator, Object left,
                Object right) {
            return switch (operator) {
            case "===", "==" -> Objects.equals(left, right);
            case "!==", "!=" -> !Objects.equals(left, right);
            default -> left instanceof Double l && right instanceof Double r
                    && switch (operator) {
                    case "<" -> l < r;
                    case ">" -> l > r;
                    case "<=" -> l <= r;
                    default -> l >= r;
                    };
            };
        }

        private String identifier() {
            String token = next();
            if (!Character.isJavaIdentifierStart(token.charAt(0))) {
                throw unsupported(expression);
            }
            return token;
        }

        private boolean accept(String token) {
            if (token.equals(peek())) {
                position++;
                return true;
            }
            return false;
        }

        private void expect(String token) {
            if (!accept(token)) {
                throw unsupported(expression);
            }
        }

        private String peek() {
            return position < tokens.size() ? tokens.get(position) : null;
        }

        private String next() {
            if (position >= tokens.size()) {
                throw unsupported(expression);
            }
            return tokens.get(position++);
        }

        private List<String> tokenize(String source) {
            List<String> result = new ArrayList<>();
            int i = 0;
            while (i < source.length()) {
                char c = source.charAt(i);
                int start = i;
                if (Character.isWhitespace(c)) {
                    i++;
                    continue;
                } else if (Character.isJavaIdentifierStart(c)) {
                    while (i < source.length() && Character
                            .isJavaIdentifierPart(source.charAt(i))) {
                        i++;
                    }
                } else if (Character.isDigit(c)) {
                    while (i < source.length()
                            && (Character.isDigit(source.charAt(i))
                                    || source.charAt(i) == '.')) {
                        i++;
                    }
                } else if (c == '\'' || c == '"') {
                    i = source.indexOf(c, i + 1);
                    if (i < 0) {
                        throw unsupported(source);
                    }
                    i++;
                } else if (source.startsWith("===", i)
                        || source.startsWith("!==", i)) {
                    i += 3;
                } else if (source.startsWith("==", i)
                        || source.startsWith("!=", i)
                        || source.startsWith("<=", i)
                        || source.startsWith(">=", i)
                        || source.startsWith("&&", i)
                        || source.startsWith("||", i)) {
                    i += 2;
                } else if ("!<>().".indexOf(c) >= 0) {
                    i++;
                } else {
                    throw unsupported(source);
                }
                result.add(source.substring(start, i));
            }
            return result;
        }
    }
}
