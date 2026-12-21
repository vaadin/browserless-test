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

import java.io.Serializable;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.slf4j.LoggerFactory;
import tools.jackson.databind.node.ObjectNode;

import com.vaadin.browserless.internal.BasicUtils;
import com.vaadin.browserless.internal.PrettyPrintTree;
import com.vaadin.flow.component.AbstractCompositeField;
import com.vaadin.flow.component.AbstractField;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Focusable;
import com.vaadin.flow.component.HasValue;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.internal.AbstractFieldSupport;
import com.vaadin.flow.component.shared.HasClearButton;
import com.vaadin.flow.dom.DomEvent;
import com.vaadin.flow.internal.JacksonUtils;
import com.vaadin.flow.internal.nodefeature.ElementListenerMap;
import com.vaadin.flow.internal.nodefeature.ElementPropertyMap;
import com.vaadin.flow.internal.nodefeature.PropertyChangeDeniedException;

/**
 * Test wrapper for components with helpful methods for testing a component.
 * <p>
 * More targeted methods for specific components exist in named component
 * wrappers.
 *
 * @param <T>
 *            component type
 * @since 1.0
 */
public class ComponentTester<T extends Component> implements Clickable<T> {

    private final T component;

    /**
     * Wrap given component for testing.
     *
     * @param component
     *            target component
     */
    public ComponentTester(T component) {
        this.component = component;
        if (!isUsable()) {
            LoggerFactory.getLogger("Test wrap").debug(
                    "Wrapped component '{}' that is not interactable",
                    component.getClass().getSimpleName());
        }
    }

    /**
     * Get the wrapped component.
     *
     * @return wrapped component
     */
    public T getComponent() {
        return component;
    }

    /**
     * Validate that component can be interacted with and should be visible in
     * the UI.
     *
     * Subclasses overriding this method should also override
     * {@link #notUsableReasons(Consumer)} to provide additional details to the
     * potential exception thrown by {@link #ensureComponentIsUsable()}.
     *
     * @return {@code true} if component can be interacted with by the user
     * @see #notUsableReasons(Consumer)
     * @see #ensureComponentIsUsable()
     */
    public boolean isUsable() {
        return isUsable(getComponent()) && !isComponentReadOnly();
    }

    /**
     * Checks whether the wrapped component is a value component that is
     * currently in read-only state.
     * <p>
     * A read-only {@link HasValue} component cannot be interacted with to
     * change its value, so it is considered not usable.
     *
     * @return {@code true} if the component is read-only
     * @since 25.3
     */
    protected boolean isComponentReadOnly() {
        return getComponent() instanceof HasValue<?, ?> hasValue
                && hasValue.isReadOnly();
    }

    /**
     * Validate that the given component can be interacted with and should be
     * visible in the UI.
     *
     * Subclasses overriding this method should also override
     * {@link #notUsableReasons(Consumer)} to provide additional details to the
     * potential exception thrown by {@link #ensureComponentIsUsable()}.
     *
     * @param component
     *            the component to inspect
     * @return {@code true} if component can be interacted with by the user
     * @see #notUsableReasons(Consumer)
     * @see #ensureComponentIsUsable()
     */
    protected static boolean isUsable(Component component) {
        return component.getElement().isEnabled() && component.isAttached()
                && BasicUtils.isEffectivelyVisible(component)
                && !component.getElement().getNode().isInert();
    }

    /**
     * Set component modality.
     * <p>
     * Automatically generates a client side change to propagate modality.
     *
     * @param modal
     *            {@code true} to make component modal, {@code false} to remove
     *            modality
     */
    public void setModal(boolean modal) {
        UI.getCurrent().setChildComponentModal(component, modal);
    }

    /**
     * Gets a {@link ComponentQuery} to search for component of the given type
     * nested inside the wrapped component.
     *
     * <p>
     * The query walks the server-side component tree. A component that another
     * component renders per item, such as the component a
     * {@code ComponentRenderer} column renders for a grid row, is rendered into
     * the column and not into the tree, and the content of an overlay, such as
     * a context menu, is attached only while the overlay is open. Neither is
     * reachable this way, and the lookup returns an empty result rather than
     * failing, so reach those components through the owning component tester
     * instead: {@code GridTester.getCellComponent(row, column)} for grid cells,
     * {@code ContextMenuTester.open()} and then {@code clickItem(...)} for a
     * context menu, and {@code GridTester.contextMenu(row).open()} for a grid
     * context menu.
     *
     * @param <R>
     *            type of the component to search.
     * @param componentType
     *            type of the component to search.
     * @return a {@link ComponentQuery} instance, searching for wrapped
     *         component children.
     */
    public <R extends Component> ComponentQuery<R> find(
            Class<R> componentType) {
        return new ComponentQuery<>(componentType).from(component);
    }

    /**
     * Checks that wrapped component is usable, otherwise throws an
     * {@link IllegalStateException} with details on the current state of the
     * component.
     */
    public final void ensureComponentIsUsable() {
        throwIfNotUsable(component, unused -> isUsable(),
                this::notUsableReasons);
    }

    /**
     * Checks that the wrapped component is usable and, if it is not, detaches
     * it from the UI before rethrowing.
     * <p>
     * For an overlay the tester has to attach to the UI before it can tell
     * whether it is usable, such as a context menu opened by a before-open
     * event. Detaching it again keeps a refused interaction from leaving a
     * closed overlay behind in the UI tree, where a top level {@code find(...)}
     * would still reach its content.
     *
     * @throws IllegalStateException
     *             if the component is not usable, with details on its current
     *             state.
     * @since 25.3
     */
    protected void ensureComponentIsUsableOrDetach() {
        try {
            ensureComponentIsUsable();
        } catch (RuntimeException e) {
            getComponent().getElement().removeFromParent();
            throw e;
        }
    }

    /**
     * Throws an {@link IllegalStateException} with details on the current state
     * of the component if it is not usable according to the provided test.
     *
     * @param component
     *            the component to check
     * @param usableTest
     *            function that tests if the component is usable or not.
     */
    protected static void ensureComponentIsUsable(Component component,
            Predicate<Component> usableTest) {
        throwIfNotUsable(component, usableTest,
                collector -> notUsableReasons(component, collector));
    }

    private static void throwIfNotUsable(Component component,
            Predicate<Component> usableTest,
            Consumer<Consumer<String>> reasonsProvider) {
        if (!usableTest.test(component)) {
            StringBuilder message = new StringBuilder(
                    PrettyPrintTree.toPrettyString(component)
                            + " is not usable");
            Stream.Builder<String> reasons = Stream.builder();
            reasonsProvider.accept(reasons::add);
            message.append(reasons.build()
                    .collect(Collectors.joining(", ", " because it is ", ".")));
            throw new IllegalStateException(message.toString());
        }
    }

    /**
     * Provides messages explaining why the component is actually not usable.
     *
     * Subclasses overriding {@link #isUsable()} should also override this
     * method to provide additional details to the potential exception throw by
     * {@link #ensureComponentIsUsable()}.
     *
     * @param collector
     *            receives the components the tester walks over
     * @see #isUsable()
     * @see #ensureComponentIsUsable()
     */
    protected void notUsableReasons(Consumer<String> collector) {
        notUsableReasons(component, collector);
        if (isComponentReadOnly()) {
            collector.accept("read only");
        }
    }

    /**
     * Provides messages explaining why the given component is actually not
     * usable.
     *
     * Subclasses overriding {@link #isUsable()} should also override this
     * method to provide additional details to the potential exception throw by
     * {@link #ensureComponentIsUsable()}.
     *
     * @param component
     *            the component to check
     * @param collector
     *            receives the components the tester walks over
     * @see #isUsable()
     * @see #ensureComponentIsUsable()
     */
    protected static void notUsableReasons(Component component,
            Consumer<String> collector) {
        if (!component.getElement().isEnabled()) {
            collector.accept("not enabled");
        }
        if (!component.isAttached()) {
            collector.accept("not attached");
        }
        BasicUtils.collectNotVisibleReasons(component, collector);
        if (component.getElement().getNode().isInert()) {
            collector.accept("behind a modality curtain");
        }
    }

    /**
     * Check that the component is visible for the user. Else throw an
     * {@link IllegalStateException}.
     * <p>
     * The component must be attached and effectively visible: it and every one
     * of its parents must be visible, the same rule
     * {@link #ensureComponentIsUsable()} uses.
     */
    protected void ensureVisible() {
        ensureVisible(getComponent());
    }

    /**
     * Check that the given component is visible for the user. Else throw an
     * {@link IllegalStateException}.
     * <p>
     * The component must be attached and effectively visible: it and every one
     * of its parents must be visible, the same rule
     * {@link #ensureComponentIsUsable()} uses.
     *
     * @param component
     *            the component to check
     */
    protected static void ensureVisible(Component component) {
        if (!component.isAttached()
                || !BasicUtils.isEffectivelyVisible(component)) {
            Stream.Builder<String> reasons = Stream.builder();
            if (!component.isAttached()) {
                reasons.add("not attached");
            }
            BasicUtils.collectNotVisibleReasons(component, reasons::add);
            throw new IllegalStateException(PrettyPrintTree
                    .toPrettyString(component) + " is not visible"
                    + reasons.build().collect(
                            Collectors.joining(", ", " because it is ", ".")));
        }
    }

    /**
     * Simulates the user moving keyboard focus to the wrapped component.
     * <p>
     * Fires a blur event on the previously focused component and a focus event
     * on this one, as if they came from the client. Focus also moves implicitly
     * when interacting with components through testers, so calling this is
     * rarely needed.
     *
     * @throws IllegalArgumentException
     *             if the component cannot be focused because it is not a
     *             {@link Focusable}
     * @throws IllegalStateException
     *             if the component cannot accept focus in its current state,
     *             for example because it is disabled or not attached
     * @since 25.3.2
     */
    public void focus() {
        ensureComponentCanBeFocused();
        JavaScriptDispatcher.dispatch(FocusTracker.moveFocusTo(component));
    }

    /**
     * Checks whether the wrapped component currently has keyboard focus in the
     * simulated browser, including focus given with server-side
     * {@link Focusable#focus()} calls.
     *
     * @return {@code true} if the component is focused
     * @since 25.3.2
     */
    public boolean isFocused() {
        return component.getUI().flatMap(FocusTracker::getFocusedComponent)
                .filter(focused -> focused == component).isPresent();
    }

    /**
     * Simulates the wrapped component losing keyboard focus, firing a blur
     * event as if it came from the client. Blurring a component that does not
     * have focus is a no-op, as in a browser.
     * <p>
     * Focus also moves implicitly when interacting with other components
     * through testers, so calling this is only needed when nothing else is
     * interacted with after this component.
     *
     * @throws IllegalArgumentException
     *             if the component cannot be focused because it is not a
     *             {@link Focusable}
     * @throws IllegalStateException
     *             if the component cannot accept focus in its current state,
     *             for example because it is disabled or not attached
     * @since 25.3.2
     */
    public void blur() {
        ensureComponentCanBeFocused();
        JavaScriptDispatcher.dispatch(FocusTracker.blur(component));
    }

    private void ensureComponentCanBeFocused() {
        if (!(component instanceof Focusable)) {
            throw new IllegalArgumentException(
                    PrettyPrintTree.toPrettyString(component)
                            + " is not Focusable");
        }
        // Unlike other interactions, focus does not care about read-only: a
        // read-only field can still be focused, a disabled one cannot
        ensureComponentIsUsable(component, c -> isUsable(c));
    }

    /**
     * Simulates a server round-trip: runs the tasks queued with
     * {@link com.vaadin.flow.component.UI#access(com.vaadin.flow.server.Command)
     * UI.access()} and the queued Signals effects, such as those of a signal
     * changed on another thread, runs the {@code beforeClientResponse}
     * callbacks and flushes pending component changes, as a real client
     * response would. Dialogs that are no longer opened are removed from the
     * UI, as after a lookup.
     * <p>
     * Only tasks that are already queued are run, so a test of a background
     * thread must first wait for that thread to call {@code access()} or to
     * change the signal; {@code runPendingSignalsTasks(long, TimeUnit)} waits
     * for Signals tasks that have not arrived yet. If a queued
     * {@code UI.access()} task fails, its exception is rethrown wrapped in an
     * {@link java.util.concurrent.ExecutionException}. If a Signals task fails,
     * its exception is thrown as is and the round trip stops there, leaving the
     * remaining tasks queued, as with {@code runPendingSignalsTasks()}.
     */
    protected void roundTrip() {
        BaseBrowserlessTest.roundTrip();
    }

    /**
     * Get field with given name in the wrapped component.
     * <p>
     * The wrapped component is often an application's own subclass of the
     * component the tester targets, so the field is looked up on the whole
     * class hierarchy, not only on the component's concrete class.
     *
     * @param fieldName
     *            field name
     * @return accessible field
     * @throws IllegalArgumentException
     *             if field doesn't exist
     */
    protected Field getField(String fieldName) {
        return getField(getComponent().getClass(), fieldName);
    }

    /**
     * Get field with given name in the given class or in one of its
     * superclasses.
     *
     * @param target
     *            class to get field from
     * @param fieldName
     *            field name
     * @return accessible field
     * @throws IllegalArgumentException
     *             if field doesn't exist
     */
    protected Field getField(Class target, String fieldName) {
        for (Class<?> clazz = target; clazz != null; clazz = clazz
                .getSuperclass()) {
            try {
                final Field field = clazz.getDeclaredField(fieldName);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException e) {
                // declared further up the hierarchy, if at all
            }
        }
        throw new IllegalArgumentException(
                new NoSuchFieldException(target.getName() + "." + fieldName));
    }

    /**
     * Get method with given name and parameters in the wrapped component.
     * <p>
     * The wrapped component is often an application's own subclass of the
     * component the tester targets, so the method is looked up on the whole
     * class hierarchy, not only on the component's concrete class.
     *
     * @param methodName
     *            method name
     * @param parameterTypes
     *            parameter types the method has
     * @return accessible method
     */
    protected Method getMethod(String methodName, Class<?>... parameterTypes) {
        return getMethod(getComponent().getClass(), methodName, parameterTypes);
    }

    /**
     * Get method with given name and parameters in the given class or in one of
     * its superclasses.
     *
     * @param target
     *            class to get method from
     * @param methodName
     *            method name
     * @param parameterTypes
     *            parameter types the method has
     * @return accessible method
     */
    protected Method getMethod(Class target, String methodName,
            Class<?>... parameterTypes) {
        for (Class<?> clazz = target; clazz != null; clazz = clazz
                .getSuperclass()) {
            try {
                final Method method = clazz.getDeclaredMethod(methodName,
                        parameterTypes);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException e) {
                // declared further up the hierarchy, if at all
            }
        }
        // the signature is part of the message, as a lookup usually fails on
        // the parameter types rather than on the name
        throw new RuntimeException(
                new NoSuchMethodException(target.getName() + "." + methodName
                        + Stream.of(parameterTypes).map(Class::getTypeName)
                                .collect(Collectors.joining(",", "(", ")"))));
    }

    /**
     * Fires a DOM event of the given type on the wrapped component.
     *
     * @param eventType
     *            the type of the event, not null.
     */
    protected void fireDomEvent(String eventType) {
        fireDomEvent(eventType, JacksonUtils.createObjectNode());
    }

    /**
     * Fires a DOM event with the given type and payload on the wrapped
     * component.
     *
     * @param eventType
     *            the type of the event, not null.
     * @param eventData
     *            additional data related to the event, not null
     */
    protected void fireDomEvent(String eventType, ObjectNode eventData) {
        DomEvent event = new DomEvent(getComponent().getElement(), eventType,
                eventData);
        fireDomEvent(event);
    }

    /**
     * Fires a DOM event on the wrapped component.
     *
     * @param event
     *            the event that should be fired.
     */
    protected void fireDomEvent(DomEvent event) {
        event.getSource().getNode().getFeature(ElementListenerMap.class)
                .fireEvent(event);
    }

    /**
     * Searches for a nested component of the given type that matches the
     * conditions set on the component query.
     *
     * Query is expected to return zero or one component. An exception is thrown
     * if more than one component matches the specifications.
     *
     * Usually the {@link ComponentQuery} consumer should only define
     * conditions, not invoke any terminal operator.
     *
     * @param <R>
     *            the type of the component to search for
     * @param componentType
     *            the type of the component to search for
     * @param queryBuilder
     *            the function that sets query condition
     * @return the component found by query execution, wrapped into an
     *         {@link Optional}, or empty if the query does not produce results.
     */
    protected <R extends Component> Optional<R> findByQuery(
            Class<R> componentType, Consumer<ComponentQuery<R>> queryBuilder) {

        List<R> result = findAllByQuery(componentType, queryBuilder);
        if (result.isEmpty()) {
            return Optional.empty();
        } else if (result.size() > 1) {
            StringBuilder message = new StringBuilder(
                    "Expecting the query to produce at most one result, but got ")
                    .append(result.size()).append(": ");
            message.append(result.stream().map(PrettyPrintTree::toPrettyString)
                    .collect(Collectors.joining(", ")));
            throw new IllegalArgumentException(message.toString());
        }
        return Optional.of(result.get(0));
    }

    /**
     * Searches for nested components of the given type that matches the
     * conditions set on the component query.
     *
     * Usually the {@link ComponentQuery} consumer should only define
     * conditions, not invoke any terminal operator.
     *
     * @param <R>
     *            the type of the component to search for
     * @param componentType
     *            the type of the component to search for
     * @param queryBuilder
     *            the function that sets query condition
     * @return the components found by query execution, or an empty list.
     */
    protected <R extends Component> List<R> findAllByQuery(
            Class<R> componentType, Consumer<ComponentQuery<R>> queryBuilder) {
        ComponentQuery<R> query = new ComponentQuery<>(componentType)
                .from(component);
        queryBuilder.accept(query);
        // Make sure consumer didn't change the starting component
        query.from(component);
        return query.all();
    }

    private <V> AbstractFieldSupport<?, V> getFieldSupport(Object target) {
        final Class<?> declaringClass;
        if (target instanceof AbstractField) {
            declaringClass = AbstractField.class;
        } else if (target instanceof AbstractCompositeField) {
            declaringClass = AbstractCompositeField.class;
        } else {
            return null;
        }
        try {
            final Field javaField = declaringClass
                    .getDeclaredField("fieldSupport");
            javaField.setAccessible(true);
            return (AbstractFieldSupport<?, V>) javaField.get(target);
        } catch (NoSuchFieldException | IllegalAccessException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Empties the field as the user would, by setting the component's empty
     * value.
     * <p>
     * Emptying a field is always available to the user — select the contents,
     * press Delete — and stays legal even when it leaves the field invalid, so
     * the empty value is set unconditionally. This is the shared implementation
     * behind the {@code clear()} methods of the value testers; each of them
     * declares {@code clear()} itself so that the generated locators pick it
     * up.
     *
     * @throws IllegalStateException
     *             if the component is not usable
     * @throws IllegalArgumentException
     *             if the component does not hold a value
     * @since 25.3
     */
    protected void clearAsUser() {
        ensureComponentIsUsable();

        setEmptyValueAsUser();
    }

    /**
     * Empties the field by clicking its clear button, as the user would.
     * <p>
     * Unlike {@link #clearAsUser()}, which models the keyboard route and is
     * therefore always available, this requires the clear button to actually be
     * on screen: a hidden clear button is not something the user can click.
     * Past that check the value is emptied exactly as {@link #clearAsUser()}
     * does.
     * <p>
     * Testers for components implementing {@link HasClearButton} expose this as
     * a public {@code clickClearButton()}; {@code LocatorProcessor} fails the
     * build when one of them does not.
     *
     * @throws IllegalStateException
     *             if the component is not usable, or its clear button is not
     *             visible
     * @throws IllegalArgumentException
     *             if the component does not hold a value
     * @since 25.3
     */
    protected void clickClearButtonAsUser() {
        ensureComponentIsUsable();

        if (!(component instanceof HasClearButton clearButton)
                || !clearButton.isClearButtonVisible()) {
            throw new IllegalStateException("Clear button is not visible");
        }

        setEmptyValueAsUser();
    }

    private void setEmptyValueAsUser() {
        if (!(component instanceof HasValue<?, ?> field)) {
            throw new IllegalArgumentException(
                    "Parameter component: invalid value " + component
                            + ": not a HasValue: " + component.getClass());
        }

        setValueAsUser(field.getEmptyValue());
    }

    /**
     * Sets the value to given component. Supports pretending that the value
     * came from the browser. Will throw an exception if the component is not
     * instance of AbstractField. This method is purposed for internal use and
     * when creating custom testers extending ComponentTesters.
     *
     * @param <V>
     *            the value type
     * @param value
     *            the new value, may be null.
     */
    protected <V> void setValueAsUser(V value) {
        final HasValue<?, V> field = asHasValue();
        UI ui = FocusTracker.moveFocusTo(component);
        setValueAsUser(field, value);
        // Value change listeners may have called Focusable.focus()
        JavaScriptDispatcher.dispatch(ui);
    }

    /**
     * Sets the value to the given field, pretending that the value came from
     * the browser, so that the fired value change event reports
     * {@code isFromClient() == true}. Will throw an exception if the field is
     * not backed by an {@link AbstractField} or an
     * {@link AbstractCompositeField}; use {@link #canSetValueAsUser(HasValue)}
     * to check up front.
     * <p>
     * This method is purposed for internal use and when creating custom testers
     * extending ComponentTesters, for fields other than the wrapped component,
     * such as an editor field owned by the wrapped component.
     *
     * @param <V>
     *            the value type
     * @param field
     *            the field to set the value to, not {@literal null}.
     * @param value
     *            the new value, may be null.
     * @since 25.3
     */
    protected <V> void setValueAsUser(HasValue<?, V> field, V value) {
        final AbstractFieldSupport<?, V> fs = getFieldSupport(field);
        if (fs == null) {
            throw new IllegalArgumentException("Parameter field: invalid value "
                    + field + ": unsupported type of HasValue: "
                    + field.getClass());
        }
        try {
            final Method m = AbstractFieldSupport.class.getDeclaredMethod(
                    "setValue", Object.class, boolean.class, boolean.class);
            m.setAccessible(true);
            m.invoke(fs, value, false, true);
        } catch (NoSuchMethodException | IllegalAccessException
                | InvocationTargetException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Checks whether {@link #setValueAsUser(HasValue, Object)} can simulate a
     * client side value change on the given field. Only fields backed by
     * {@link AbstractField} or {@link AbstractCompositeField} have such a path;
     * a tester driving a foreign {@link HasValue} implementation has to fall
     * back to {@link HasValue#setValue(Object)}.
     *
     * @param field
     *            the field to check, not {@literal null}.
     * @return {@literal true} if the value can be set as a user
     * @since 25.3
     */
    protected boolean canSetValueAsUser(HasValue<?, ?> field) {
        return field instanceof AbstractField
                || field instanceof AbstractCompositeField;
    }

    /**
     * Updates an element property of the wrapped component as if the update was
     * sent by the browser, so that events derived from the property change
     * report {@code isFromClient() == true}. The simulated client first gets
     * the changes made since its last response, as the user acts on what the
     * browser shows. Ends with a {@link #roundTrip()}.
     * <p>
     * Use this for components that expose state as a synchronized element
     * property rather than as a field value, such as the {@code opened}
     * property of Details and Accordion.
     *
     * @param property
     *            name of the property to update, not {@literal null}.
     * @param value
     *            the value as the client would send it, may be null.
     * @throws IllegalStateException
     *             if the property does not accept updates from the client
     * @since 25.3
     */
    protected void setPropertyAsUser(String property, Serializable value) {
        // The user acts on what the last response showed, so the simulated
        // client first gets the changes made since then
        component.getUI().ifPresent(JavaScriptDispatcher::dispatch);
        try {
            component.getElement().getNode()
                    .getFeature(ElementPropertyMap.class)
                    .deferredUpdateFromClient(property, value).run();
        } catch (PropertyChangeDeniedException e) {
            throw new IllegalStateException(
                    "Unable to simulate a client side update of property '"
                            + property + "' on "
                            + component.getClass().getSimpleName(),
                    e);
        }
        roundTrip();
    }

    @SuppressWarnings("unchecked")
    private <V> HasValue<?, V> asHasValue() {
        if (component instanceof HasValue) {
            return (HasValue<?, V>) component;
        }
        throw new IllegalArgumentException("Parameter component: invalid value "
                + component + ": unsupported type of HasValue: "
                + component.getClass());
    }
}
