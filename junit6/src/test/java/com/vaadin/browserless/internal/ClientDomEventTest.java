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
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.event.Level;
import tools.jackson.databind.JsonNode;

import com.vaadin.browserless.logging.LogCapture;
import com.vaadin.browserless.logging.LogCapture.CapturedEvent;
import com.vaadin.flow.component.ClickNotifier;
import com.vaadin.flow.component.ClickNotifier.ClickFiltersJs;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.KeyModifier;
import com.vaadin.flow.component.ShortcutRegistration.ShortcutFilterJs;
import com.vaadin.flow.component.Tag;
import com.vaadin.flow.dom.DomEvent;
import com.vaadin.flow.dom.DomEventData;
import com.vaadin.flow.dom.DomEventFilter;
import com.vaadin.flow.dom.Element;
import com.vaadin.flow.js.JsDefinition;
import com.vaadin.flow.js.JsExpression;
import com.vaadin.flow.js.JsSnippets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientDomEventTest {

    private static final Map<String, Object> EVENT = Map.of("button", 0,
            "ctrlKey", false, "key", "Enter", "pressure", 0.5);

    private static final ShortcutFilterJs SHORTCUT_FILTERS = JsSnippets
            .of(ShortcutFilterJs.class);

    private final Element element = new Element("div");
    private final List<DomEvent> fired = new ArrayList<>();

    @ParameterizedTest
    @CsvSource(delimiter = ';', quoteCharacter = '`', value = {
            "event.button;0", "event.ctrlKey;false", "event.pressure;0.5",
            "event.key;\"Enter\"", "event.type;\"click\"",
            "event.button === 0;true", "event.button !== 0;false",
            "event.button == 0;true", "event.button != 0;false",
            "event.button < 1;true", "event.button <= 0;true",
            "event.button > 0;false", "event.button >= 1;false",
            "event.key === 'Enter';true", "event.key === \"Escape\";false",
            "!event.ctrlKey;true", "!!event.button;false",
            "event.ctrlKey || event.key;\"Enter\"",
            "event.button && event.key;0",
            "(event.button === 0 || event.ctrlKey) && event.key === 'Enter';true",
            "event.missing === undefined;true", "event.missing === null;true",
            "event.defaultPrevented;false" })
    void dispatch_evaluatesExpressionAgainstEvent(String expression,
            String json) {
        element.addEventListener("click", fired::add).addEventData(expression);

        ClientDomEvent.dispatch(element, "click", EVENT).fire();

        assertEquals(json, eventData().get(expression).toString());
    }

    @Test
    void dispatch_undefinedOrUnsupportedEventData_leftOut() {
        element.addEventListener("click", fired::add)
                .addEventData("event.missing").addEventData("element.value")
                .addEventData("event.target.id").synchronizeProperty("value")
                .mapEventTargetElement();

        ClientDomEvent.dispatch(element, "click", EVENT).fire();

        assertEquals(1, fired.size());
        assertFalse(eventData().has("event.missing"));
        assertFalse(eventData().has("element.value"));
        assertFalse(eventData().has("event.target.id"));
    }

    @Test
    void dispatch_filter_onlyMatchingListenerRuns() {
        List<String> runs = new ArrayList<>();
        element.addEventListener("click", event -> runs.add("left"))
                .setFilter("event.button === 0");
        element.addEventListener("click", event -> runs.add("right"))
                .setFilter("event.button === 2");

        ClientDomEvent.dispatch(element, "click", EVENT).fire();

        assertEquals(List.of("left"), runs);
    }

    @Test
    void dispatch_preventDefault_detectedBeforeFiring() {
        element.addEventListener("click", fired::add).preventDefault();

        ClientDomEvent event = ClientDomEvent.dispatch(element, "click", EVENT);

        assertTrue(event.isDefaultPrevented());
        assertTrue(fired.isEmpty());
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', quoteCharacter = '`', value = {
            "event.ctrlKey;false", "event.button === 0;true" })
    void dispatch_filteredPreventDefault_onlyWhenFilterMatches(String filter,
            boolean prevented) {
        element.addEventListener("click", fired::add).setFilter(filter)
                .preventDefault();

        assertEquals(prevented, ClientDomEvent.dispatch(element, "click", EVENT)
                .isDefaultPrevented());
    }

    @Test
    void dispatch_shortCircuitedCall_hasNoEffect() {
        element.addEventListener("click", fired::add)
                .addEventData("event.button === 0 || event.preventDefault()");

        assertFalse(ClientDomEvent.dispatch(element, "click", EVENT)
                .isDefaultPrevented());
    }

    @Test
    void dispatch_bubblesThroughAncestorsAndShadowRoot() {
        Element host = new Element("div");
        Element parent = new Element("span");
        host.attachShadow().appendChild(parent);
        parent.appendChild(element);
        List<String> runs = new ArrayList<>();
        element.addEventListener("click",
                event -> runs.add("target "
                        + event.getEventData().get("event.button").asInt()))
                .addEventData("event.button");
        element.addEventListener("click", event -> runs.add("target self"))
                .setFilterExpression(DomEventFilter.isTargetSelf());
        parent.addEventListener("click", event -> runs
                .add("parent " + event.getEventData().has("event.button")));
        parent.addEventListener("click", event -> runs.add("parent self"))
                .setFilterExpression(DomEventFilter.isTargetSelf());
        host.addEventListener("click",
                event -> runs.add("host "
                        + event.getEventData().get("event.defaultPrevented")))
                .addEventData("event.defaultPrevented");
        parent.addEventListener("click", event -> {
        }).preventDefault();

        ClientDomEvent event = ClientDomEvent.dispatch(element, "click", EVENT);
        event.fire();

        assertEquals(
                List.of("target 0", "target self", "parent false", "host true"),
                runs);
        assertTrue(event.isDefaultPrevented());
    }

    @Test
    void dispatch_stopPropagation_stopsBubblingButNotDefault() {
        Element parent = new Element("div");
        parent.appendChild(element);
        parent.addEventListener("click", fired::add);
        element.addEventListener("click", fired::add).stopPropagation();
        element.addEventListener("click", fired::add);

        ClientDomEvent event = ClientDomEvent.dispatch(element, "click", EVENT);
        event.fire();

        assertFalse(event.isDefaultPrevented());
        assertEquals(List.of(element, element),
                fired.stream().map(DomEvent::getSource).toList());
    }

    @Test
    void dispatch_nonBubblingType_reachesOnlyTarget() {
        Element parent = new Element("div");
        parent.appendChild(element);
        parent.addEventListener("focus", fired::add);
        element.addEventListener("focus", fired::add);

        ClientDomEvent.dispatch(element, "focus", Map.of()).fire();

        assertEquals(List.of(element),
                fired.stream().map(DomEvent::getSource).toList());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void dispatch_unsupportedStopPropagationExpression_assumedNotToStopAndWarns(
            boolean hasParent) {
        Element parent = new Element("div");
        if (hasParent) {
            parent.appendChild(element);
            parent.addEventListener("click", fired::add);
        }
        String expression = "event.target.id && event.stopPropagation()";
        element.addEventListener("click", fired::add).addEventData(expression);

        List<String> warnings = warnings(() -> {
            ClientDomEvent event = ClientDomEvent.dispatch(element, "click",
                    EVENT);
            event.fire();
            assertFalse(event.isDefaultPrevented());
        });

        assertEquals(hasParent ? List.of(element, parent) : List.of(element),
                fired.stream().map(DomEvent::getSource).toList());
        if (hasParent) {
            assertEquals(1, warnings.size(), warnings.toString());
            assertWarning(warnings.get(0), "'" + expression + "'", "'click'",
                    "<div>", "assumed not to stop the propagation");
        } else {
            assertEquals(List.of(), warnings);
        }
    }

    @Test
    void dispatch_unsupportedStopPropagationExpressionOnTopmostAncestor_noWarning() {
        Element parent = new Element("div");
        parent.appendChild(element);
        parent.addEventListener("click", fired::add)
                .addEventData("event.target.id && event.stopPropagation()");

        List<String> warnings = warnings(
                () -> ClientDomEvent.dispatch(element, "click", EVENT).fire());

        assertEquals(List.of(parent),
                fired.stream().map(DomEvent::getSource).toList());
        assertEquals(List.of(), warnings);
    }

    @ParameterizedTest
    @ValueSource(strings = { "expression", "builtInFilter" })
    void dispatch_unknownPreventDefaultOnAncestor_assumedNotToPreventAndWarns(
            String source) {
        Element parent = new Element("span");
        parent.appendChild(element);
        var registration = parent.addEventListener("click", fired::add);
        if (source.equals("expression")) {
            registration.setFilter("event.target.id === 'x'");
        } else {
            registration.setFilterExpression(filter("isTargetMatching"));
        }
        registration.preventDefault();

        List<String> warnings = warnings(() -> {
            ClientDomEvent event = ClientDomEvent.dispatch(element, "click",
                    EVENT);
            event.fire();
            assertFalse(event.isDefaultPrevented());
        });

        assertEquals(List.of(), fired);
        String filter = source.equals("expression") ? "event.target.id === 'x'"
                : "isTargetMatching()";
        // A declared filter has its own warning that its listener is not
        // called, and the preventDefault() of its registration another one
        assertEquals(source.equals("expression") ? 1 : 2, warnings.size(),
                warnings.toString());
        assertAnyWarning(warnings, filter, "'click'", "<span>",
                "assumed not to prevent the default action");
        if (source.equals("builtInFilter")) {
            assertAnyWarning(warnings, filter, "the listener is not called");
        }
    }

    @Test
    void dispatch_unsupportedPreventDefaultExpression_isDefaultPreventedThrows() {
        element.addEventListener("click", fired::add)
                .setFilter("event.target.id === 'x'").preventDefault();

        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> ClientDomEvent.dispatch(element, "click", EVENT)
                        .isDefaultPrevented());
        assertTrue(e.getMessage().contains("without a browser"),
                e.getMessage());
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = { "KEY_S;CONTROL;true",
            "KEY_S;CONTROL SHIFT;false", "KEY_S;'';false",
            "KEY_A;CONTROL;false" })
    void dispatchKeyDown_shortcutFilter_matchesKeyAndModifiers(String key,
            String modifiers, boolean matches) {
        element.addEventListener("keydown", fired::add)
                .setFilterExpression(SHORTCUT_FILTERS.matchKeydown("Control",
                        "Shift Alt AltGraph Meta", true, null, true, true,
                        false, "KeyS"));
        List<KeyModifier> pressed = Arrays.stream(modifiers.split(" "))
                .filter(name -> !name.isEmpty()).map(KeyModifier::valueOf)
                .toList();
        Key pressedKey = "KEY_S".equals(key) ? Key.KEY_S : Key.KEY_A;

        ClientDomEvent event = ClientDomEvent.dispatchKeyDown(element,
                pressedKey, pressed);
        event.fire();

        assertEquals(matches, fired.size() == 1);
        assertEquals(matches, event.isDefaultPrevented());
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = { "CONTROL;Control;true",
            "CONTROL;Shift;false", "ALT_GRAPH;AltGraph;true" })
    void dispatchKeyDown_getModifierState_reportsPressedModifiers(
            KeyModifier pressed, String modifier, boolean expected) {
        String expression = "event.getModifierState('" + modifier + "')";
        element.addEventListener("keydown", fired::add)
                .addEventData(expression);

        ClientDomEvent.dispatchKeyDown(element, Key.ENTER, List.of(pressed))
                .fire();

        assertEquals(expected, eventData().get(expression).booleanValue());
    }

    @Test
    void dispatch_getModifierState_readsModifierProperties() {
        String expression = "event.getModifierState('Control')";
        element.addEventListener("click", fired::add).addEventData(expression);

        ClientDomEvent.dispatch(element, "click", Map.of("ctrlKey", true))
                .fire();

        assertTrue(eventData().get(expression).booleanValue());
    }

    @ParameterizedTest
    @CsvSource({ "CONTROL,true", "SHIFT,false" })
    void dispatchKeyDown_modifierStateFilterWithPreventDefault_evaluated(
            KeyModifier pressed, boolean matches) {
        element.addEventListener("keydown", fired::add).setFilter(
                "event.getModifierState('Control') && event.key === 's'")
                .preventDefault();

        ClientDomEvent event = ClientDomEvent.dispatchKeyDown(element,
                Key.of("s"), List.of(pressed));
        event.fire();

        assertEquals(matches, event.isDefaultPrevented());
        assertEquals(matches, fired.size() == 1);
    }

    @Test
    void dispatchKeyDown_eventDataOfKeyAndModifiers() {
        element.addEventListener("keydown", fired::add)
                .addEventData("event.key").addEventData("event.ctrlKey")
                .addEventData("event.shiftKey");

        ClientDomEvent
                .dispatchKeyDown(element, Key.ENTER, List.of(KeyModifier.SHIFT))
                .fire();

        assertEquals("\"Enter\"", eventData().get("event.key").toString());
        assertFalse(eventData().get("event.ctrlKey").booleanValue());
        assertTrue(eventData().get("event.shiftKey").booleanValue());
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = { "KeyS;s;KeyS", "s;s;KeyS",
            "Digit1;1;Digit1", "Numpad1;1;Numpad1", "Comma;,;Comma",
            "' ';' ';Space", "Enter;Enter;Enter",
            "Control;Control;ControlLeft" })
    void dispatchKeyDown_eventHasKeyAndCode(String pressed, String key,
            String code) {
        element.addEventListener("keydown", fired::add)
                .addEventData("event.key").addEventData("event.code");

        ClientDomEvent.dispatchKeyDown(element, Key.of(pressed), List.of())
                .fire();

        assertEquals(key, eventData().get("event.key").asString());
        assertEquals(code, eventData().get("event.code").asString());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void dispatch_unknownDeclaredFilter_notNotifiedAndIsDefaultPreventedThrows(
            boolean hasParent) {
        Element parent = new Element("div");
        if (hasParent) {
            parent.appendChild(element);
            parent.addEventListener("click", fired::add);
        }
        element.addEventListener("click", fired::add).setFilterExpression(
                JsSnippets.of(CustomFilterJs.class).custom());

        ClientDomEvent[] event = new ClientDomEvent[1];
        List<String> warnings = warnings(() -> {
            event[0] = ClientDomEvent.dispatch(element, "click", EVENT);
            event[0].fire();
        });

        assertEquals(hasParent ? List.of(parent) : List.of(),
                fired.stream().map(DomEvent::getSource).toList());
        IllegalStateException e = assertThrows(IllegalStateException.class,
                event[0]::isDefaultPrevented);
        assertTrue(e.getMessage().contains("without a browser"),
                e.getMessage());
        assertEquals(1, warnings.size(), warnings.toString());
        assertWarning(warnings.get(0), "custom()",
                "the listener is not called");
        assertEquals(hasParent,
                warnings.get(0).contains("assumed not to stop the propagation"),
                warnings.get(0));
    }

    @Test
    void dispatch_unknownDeclaredEventData_leftOut() {
        element.addEventListener("click", fired::add)
                .addEventData(JsSnippets.of(CustomFilterJs.class).width());

        ClientDomEvent event = ClientDomEvent.dispatch(element, "click", EVENT);
        event.fire();

        assertTrue(eventData().isEmpty());
        assertFalse(event.isDefaultPrevented());
    }

    @ParameterizedTest
    @CsvSource({ "1,true", "2,false" })
    void dispatch_simulatedFilterWithPreventDefault_onlyWhenFilterMatches(
            int detail, boolean prevented) {
        element.addEventListener("click", fired::add).setFilterExpression(
                JsSnippets.of(ClickFiltersJs.class).isClickCountBetween(1, 1))
                .preventDefault();

        ClientDomEvent event = ClientDomEvent.dispatch(element, "click",
                Map.of("detail", detail));
        event.fire();

        assertEquals(prevented, event.isDefaultPrevented());
        assertEquals(prevented, fired.size() == 1);
    }

    @ParameterizedTest
    @CsvSource({ "1,single", "2,double", "3,''" })
    void dispatch_clickCountFilters_onlyMatchingListenerRuns(int detail,
            String expected) {
        ClickableDiv div = new ClickableDiv();
        List<String> runs = new ArrayList<>();
        div.addSingleClickListener(event -> runs.add("single"));
        div.addDoubleClickListener(event -> runs.add("double"));

        ClientDomEvent.dispatch(div.getElement(), "click",
                Map.of("button", 0, "detail", detail)).fire();

        assertEquals(expected.isEmpty() ? List.of() : List.of(expected), runs);
    }

    @Test
    void dispatch_builtInFilters_onlyMatchingListenerRuns() {
        List<String> runs = new ArrayList<>();
        element.addEventListener("keydown", event -> runs.add("button"))
                .setFilterExpression(DomEventFilter.isButton(1));
        element.addEventListener("keydown", event -> runs.add("otherButton"))
                .setFilterExpression(DomEventFilter.isPrimaryButton());
        element.addEventListener("keydown", event -> runs.add("key"))
                .setFilterExpression(DomEventFilter.isKey("Escape", "Enter"));
        element.addEventListener("keydown", event -> runs.add("otherKey"))
                .setFilterExpression(DomEventFilter.isKey("a"));
        element.addEventListener("keydown", event -> runs.add("code"))
                .setFilterExpression(DomEventFilter.isCode("Enter"));
        element.addEventListener("keydown", event -> runs.add("otherCode"))
                .setFilterExpression(DomEventFilter.isCode("KeyA"));
        element.addEventListener("keydown", event -> runs.add("self"))
                .setFilterExpression(DomEventFilter.isTargetSelf());

        ClientDomEvent event = ClientDomEvent.dispatch(element, "keydown",
                Map.of("button", 1, "key", "Enter", "code", "Enter"));
        event.fire();

        assertEquals(List.of("button", "key", "code", "self"), runs);
        assertFalse(event.isDefaultPrevented());
    }

    @ParameterizedTest
    @CsvSource({ "isTargetMatching,false", "isOutsideEditableField,false",
            "isTargetMatching,true" })
    void dispatch_unsimulatedBuiltInFilter_notNotifiedButBubbles(String method,
            boolean hasParent) {
        Element parent = new Element("div");
        if (hasParent) {
            parent.appendChild(element);
            parent.addEventListener("click", fired::add);
        }
        element.addEventListener("click", fired::add)
                .setFilterExpression(filter(method));

        List<String> warnings = warnings(() -> {
            ClientDomEvent event = ClientDomEvent.dispatch(element, "click",
                    EVENT);
            event.fire();
            assertFalse(event.isDefaultPrevented());
        });

        assertEquals(hasParent ? List.of(parent) : List.of(),
                fired.stream().map(DomEvent::getSource).toList());
        assertEquals(1, warnings.size(), warnings.toString());
        assertWarning(warnings.get(0), method + "()",
                "the listener is not called");
    }

    @ParameterizedTest
    @CsvSource({ "isTargetMatching,preventDefault",
            "isOutsideEditableField,preventDefault",
            "isTargetMatching,stopPropagation" })
    void dispatch_unsimulatedBuiltInFilterWithSideEffectOnTarget_onlyThatOutcomeUnknown(
            String method, String sideEffect) {
        Element parent = new Element("div");
        parent.appendChild(element);
        parent.addEventListener("click", fired::add);
        var registration = element.addEventListener("click", fired::add)
                .setFilterExpression(filter(method));
        if (sideEffect.equals("preventDefault")) {
            registration.preventDefault();
        } else {
            registration.stopPropagation();
        }

        ClientDomEvent[] event = new ClientDomEvent[1];
        List<String> warnings = warnings(() -> {
            event[0] = ClientDomEvent.dispatch(element, "click", EVENT);
            event[0].fire();
        });

        // The propagation is assumed not to be stopped
        assertEquals(List.of(parent),
                fired.stream().map(DomEvent::getSource).toList());
        if (sideEffect.equals("preventDefault")) {
            IllegalStateException e = assertThrows(IllegalStateException.class,
                    event[0]::isDefaultPrevented);
            assertTrue(e.getMessage().contains(method + "()"), e.getMessage());
            // On the target, the unknown default action throws instead
            assertEquals(1, warnings.size(), warnings.toString());
            assertWarning(warnings.get(0), "the listener is not called");
        } else {
            assertFalse(event[0].isDefaultPrevented());
            assertEquals(2, warnings.size(), warnings.toString());
            assertAnyWarning(warnings, method + "()", "'click'", "<div>",
                    "assumed not to stop the propagation");
        }
    }

    private static List<String> warnings(Runnable action) {
        try (LogCapture capture = LogCapture.start(ClientDomEvent.class,
                Level.WARN)) {
            action.run();
            return capture.events().stream().map(CapturedEvent::message)
                    .toList();
        }
    }

    private static void assertAnyWarning(List<String> warnings,
            String... parts) {
        // The entries of an element are not evaluated in a fixed order
        assertTrue(
                warnings.stream()
                        .anyMatch(warning -> Arrays.stream(parts)
                                .allMatch(warning::contains)),
                warnings.toString());
    }

    private static void assertWarning(String warning, String... parts) {
        for (String part : parts) {
            assertTrue(warning.contains(part), warning);
        }
    }

    private static DomEventFilter filter(String method) {
        return "isTargetMatching".equals(method)
                ? DomEventFilter.isTargetMatching("div")
                : DomEventFilter.isOutsideEditableField();
    }

    @Test
    void dispatch_builtInEventData_leftOut() {
        element.addEventListener("click", fired::add)
                .addEventData(DomEventData.closestAttribute("div", "id"))
                .addEventData(DomEventData.clipboardData("text/plain"));

        ClientDomEvent event = ClientDomEvent.dispatch(element, "click", EVENT);
        event.fire();

        assertEquals(1, fired.size());
        assertTrue(eventData().isEmpty());
        assertFalse(event.isDefaultPrevented());
    }

    @Test
    void dispatch_clickCountFilter_undefinedDetail_noMatch() {
        ClickableDiv div = new ClickableDiv();
        List<String> runs = new ArrayList<>();
        div.addSingleClickListener(event -> runs.add("single"));

        ClientDomEvent.dispatch(div.getElement(), "click", Map.of()).fire();

        assertTrue(runs.isEmpty());
    }

    @Tag("div")
    private static class ClickableDiv extends Component
            implements ClickNotifier<ClickableDiv> {
    }

    @JsDefinition
    public interface CustomFilterJs extends JsSnippets {
        // The helper may prevent the default action without the body saying so
        @JsExpression("return window.app.isPrimaryClick(event);")
        DomEventFilter custom();

        @JsExpression("return element.offsetWidth;")
        DomEventData<Integer> width();
    }

    private JsonNode eventData() {
        assertEquals(1, fired.size());
        return fired.get(0).getEventData();
    }
}
