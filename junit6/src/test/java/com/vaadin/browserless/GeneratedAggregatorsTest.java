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
package com.vaadin.browserless;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import com.example.locator.AppLocators;
import org.junit.jupiter.api.Test;

import com.vaadin.browserless.locator.Locators;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Reflection assertions pinning structural invariants of the locator
 * processor's output:
 * <ul>
 * <li>{@code GeneratedLocators} is core-only — no commercial entries leak in,
 * so loading it does not require commercial Vaadin classes on the classpath.
 * <li>{@code GeneratedCommercialLocators} carries the commercial entries.
 * <li>{@code CommercialLocators} unions both via interface inheritance.
 * <li>Methods a tester inherits are delegated onto its locator.
 * <li>Internal tester helpers are not delegated onto the generated locators.
 * <li>Tester methods handing back a {@code ComponentQuery} are not delegated
 * either, so the locator chain is never dropped.
 * <li>The end-user-style aggregator emitted by junit6's test-compile
 * ({@code com.example.locator.AppLocators}) is scoped to this module's own
 * {@code @Tests}-annotated testers and does not regenerate shared.jar's.
 * </ul>
 */
class GeneratedAggregatorsTest {

    @Test
    void defaultAggregatorDoesNotContainCommercialEntries() throws Exception {
        Class<?> agg = Class
                .forName("com.vaadin.browserless.locator.GeneratedLocators");
        Set<String> methods = methodNames(agg.getDeclaredMethods());
        assertTrue(methods.contains("findButton"),
                "core aggregator should expose findButton, was: " + methods);
        assertFalse(methods.contains("findChart"),
                "core aggregator must not expose findChart: " + methods);
        assertFalse(methods.contains("findGridPro"),
                "core aggregator must not expose findGridPro: " + methods);
    }

    @Test
    void commercialAggregatorContainsChartAndNotCoreEntries() throws Exception {
        Class<?> agg = Class.forName(
                "com.vaadin.browserless.locator.GeneratedCommercialLocators");
        Set<String> methods = methodNames(agg.getDeclaredMethods());
        assertTrue(methods.contains("findChart"),
                "commercial aggregator should expose findChart, was: "
                        + methods);
        assertTrue(methods.contains("findGridPro"),
                "commercial aggregator should expose findGridPro, was: "
                        + methods);
        assertFalse(methods.contains("findButton"),
                "commercial aggregator should not duplicate core entries: "
                        + methods);
    }

    @Test
    void commercialLocatorsMixinUnionsCoreAndCommercial() throws Exception {
        Class<?> mixin = Class
                .forName("com.vaadin.browserless.locator.CommercialLocators");
        // getMethods() walks inherited interfaces; getDeclaredMethods()
        // would only show what's declared on CommercialLocators itself.
        Set<String> methods = methodNames(mixin.getMethods());
        assertTrue(methods.contains("findButton"),
                "CommercialLocators should surface core findButton, was: "
                        + methods);
        assertTrue(methods.contains("findChart"),
                "CommercialLocators should surface commercial findChart, was: "
                        + methods);
    }

    @Test
    void downstreamAggregatorEmittedAtConfiguredFqn() throws Exception {
        // junit6's test-compile wires the processor with
        // -Alocator.entrypoint.fqn=com.example.locator.AppLocators
        // and the processor only scans junit6's own @Tests-annotated test
        // sources, not shared's testers (which are pre-compiled in
        // shared.jar). This pins both behaviours.
        Class<?> downstream = Class.forName("com.example.locator.AppLocators");
        assertTrue(downstream.isInterface(),
                "downstream aggregator should be an interface");

        Set<String> methods = methodNames(downstream.getDeclaredMethods());
        assertTrue(methods.contains("findTestComponent"),
                "downstream aggregator should include local TestComponent, was: "
                        + methods);
        assertTrue(methods.contains("findTestComponentForConcreteTester"),
                "downstream aggregator should include local TestComponentForConcreteTester, was: "
                        + methods);
        assertFalse(methods.contains("findButton"),
                "downstream aggregator should not regenerate framework entries: "
                        + methods);
        assertFalse(methods.contains("findChart"),
                "downstream aggregator should not regenerate framework entries: "
                        + methods);
    }

    // Compiles only while the generated interfaces share the
    // activateLocatorContext() hook instead of each declaring it.
    private static class CombinedLocators implements Locators, AppLocators {
        int activations;

        @Override
        public void activateLocatorContext() {
            activations++;
        }
    }

    private static class CombinedLocatorsWithDefaultHook
            implements Locators, AppLocators {
    }

    @Test
    void generatedAggregators_mixedIntoOneClass_shareContextHook() {
        CombinedLocators locators = new CombinedLocators();
        locators.findButton();
        locators.findTestComponent();
        assertEquals(2, locators.activations);

        assertNotNull(new CombinedLocatorsWithDefaultHook().findButton());
    }

    @Test
    void locatorDelegatesInheritedTesterMethods() throws Exception {
        // IntegerSliderTester inherits increment() from NumberSliderTester:
        // the processor walks the tester's supertype chain.
        Class<?> locator = Class.forName(
                "com.vaadin.flow.component.slider.IntegerSliderLocator");
        Set<String> methods = methodNames(locator.getDeclaredMethods());
        assertTrue(methods.contains("increment"),
                "IntegerSliderLocator should expose increment, was: "
                        + methods);
    }

    @Test
    void locatorDoesNotDelegateInternalTesterHelpers() throws Exception {
        // Only public tester methods are delegated, so an internal helper has
        // to stay private to be kept off the locator API.
        Class<?> locator = Class.forName(
                "com.vaadin.flow.component.checkbox.CheckboxGroupLocator");
        Set<String> methods = methodNames(locator.getDeclaredMethods());
        assertTrue(methods.contains("selectItems"),
                "CheckboxGroupLocator should expose selectItems, was: "
                        + methods);
        assertFalse(methods.contains("updateSelection"),
                "updateSelection is an internal helper and must not be delegated onto the locator: "
                        + methods);
    }

    @Test
    void locatorDoesNotDelegateComponentQueryReturningMethods()
            throws Exception {
        // A ComponentQuery hands the caller off the locator chain, so a
        // tester method returning one stays tester-only API however it is
        // named. CardTester is the case that pins the rule: it declares both
        // an override of find(Class) and the slot-scoped finders, so neither
        // is kept off the locator by the supertype walk stopping at
        // ComponentTester.
        Class<?> locator = Class
                .forName("com.vaadin.flow.component.card.CardLocator");
        Set<String> methods = methodNames(locator.getDeclaredMethods());
        assertTrue(methods.contains("getTitleAsText"),
                "CardLocator should expose getTitleAsText, was: " + methods);
        assertFalse(methods.contains("find"),
                "CardTester.find is an override returning a ComponentQuery and must not be delegated onto the locator: "
                        + methods);
        assertFalse(methods.contains("findInHeader"),
                "findInHeader returns a ComponentQuery and must not be delegated onto the locator: "
                        + methods);
        assertTrue(
                Arrays.stream(locator.getDeclaredMethods()).noneMatch(
                        m -> m.getReturnType().equals(ComponentQuery.class)),
                "No locator method may return a ComponentQuery: " + methods);
    }

    private static Set<String> methodNames(Method[] methods) {
        return Arrays.stream(methods).map(Method::getName)
                .collect(Collectors.toSet());
    }
}
