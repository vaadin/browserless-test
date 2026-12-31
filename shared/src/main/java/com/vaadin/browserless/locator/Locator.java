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
package com.vaadin.browserless.locator;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

import com.vaadin.browserless.ComponentQuery;
import com.vaadin.flow.component.Component;

/**
 * Base class for the {@code find*} tester API. A locator is a fluent
 * combination of a {@link ComponentQuery} filter chain and a tester: the
 * subclass exposes both the filter methods inherited from this class and the
 * action methods specific to the component type.
 * <p>
 * Resolution is deferred to the first action call ({@link #component()}) and
 * cached. Every filter method on this class clears the resolution cache before
 * mutating the underlying query, so the next action re-resolves and callers
 * never have to call {@link #invalidate()} between fluent steps. Filter steps
 * keep the locator's {@link #atIndex(int)} pick sticky — it is part of the
 * filter chain — so a single locator instance can be reused across an
 * asynchronous boundary (e.g. {@code roundTrip()}) without holding on to a
 * stale component reference. {@link #invalidate()} is the explicit rewind hatch
 * and additionally clears the pick.
 * <p>
 * Filters that this class does not expose directly (for example
 * {@link ComponentQuery#withPropertyValue} or
 * {@link ComponentQuery#withResultsSize}) are reachable through the
 * {@link #with(UnaryOperator)} escape hatch, which lets callers compose any
 * filter the underlying {@link ComponentQuery} supports without subclassing.
 * <p>
 * <strong>Construction modes.</strong> The default constructor
 * ({@link #Locator(Class)}) seeds an empty query that searches the active UI.
 * Tests that already hold a direct reference to the component they want to act
 * on can instead use the seeded-query constructor
 * ({@link #Locator(Class, Component)}), which pre-filters the query with an
 * identity predicate. Both modes share the same filter/resolution machinery —
 * additional filters compose on top of the identity predicate, and a filter
 * that excludes the seeded component just makes {@link #exists()} return
 * {@code false} and {@link #component()} throw. Custom locator subclasses can
 * opt in by declaring a second constructor that forwards to
 * {@code super(Class, component)}.
 *
 * @param <C>
 *            the component type
 * @param <SELF>
 *            the concrete locator subtype, used for fluent chaining
 *
 * @since 1.1
 */
public abstract class Locator<C extends Component, SELF extends Locator<C, SELF>> {

    private ComponentQuery<C> query;
    private C resolved;
    private int pickIndex;
    private Locator<?, ?> parentLocator;

    /**
     * Creates a locator that searches for components of the given type from the
     * current {@code UI} root.
     *
     * @param componentType
     *            the component type to match
     */
    protected Locator(Class<C> componentType) {
        this.query = new ComponentQuery<>(componentType);
    }

    /**
     * Creates a locator seeded with a direct reference to the component to
     * match. The query is pre-filtered with an identity predicate so the only
     * resolution is the given instance; additional filter steps compose on top
     * of it.
     *
     * @param componentType
     *            the component type to match
     * @param component
     *            the component instance to seed the query with; must not be
     *            {@code null}
     */
    protected Locator(Class<C> componentType, C component) {
        Objects.requireNonNull(component, "component");
        this.query = new ComponentQuery<>(componentType)
                .withCondition(c -> c == component);
    }

    /**
     * Requires the matched component to have the given id.
     *
     * @param id
     *            the expected component id
     * @return this locator, for chaining
     */
    public SELF withId(String id) {
        resetCache();
        query.withId(id);
        return self();
    }

    /**
     * Requires the matched component to have the given {@code data-testid}
     * attribute, as set by
     * {@link com.vaadin.flow.component.Component#setTestId(String)}.
     *
     * @param testId
     *            the expected {@code data-testid} value
     * @return this locator, for chaining
     */
    public SELF withTestId(String testId) {
        resetCache();
        query.withTestId(testId);
        return self();
    }

    /**
     * Requires the matched component to have all the given CSS class names.
     *
     * @param className
     *            the CSS class names the component must have
     * @return this locator, for chaining
     */
    public SELF withClassName(String... className) {
        resetCache();
        query.withClassName(className);
        return self();
    }

    /**
     * Requires the matched component to have none of the given CSS class names.
     *
     * @param className
     *            the CSS class names the component must not have
     * @return this locator, for chaining
     */
    public SELF withoutClassName(String... className) {
        resetCache();
        query.withoutClassName(className);
        return self();
    }

    /**
     * Requires the matched component to have the given attribute set.
     *
     * @param attribute
     *            the attribute that must be present
     * @return this locator, for chaining
     */
    public SELF withAttribute(String attribute) {
        resetCache();
        query.withAttribute(attribute);
        return self();
    }

    /**
     * Requires the matched component to have the given attribute with the
     * expected value.
     *
     * @param attribute
     *            the attribute that must be present
     * @param value
     *            the value the attribute must have
     * @return this locator, for chaining
     */
    public SELF withAttribute(String attribute, String value) {
        resetCache();
        query.withAttribute(attribute, value);
        return self();
    }

    /**
     * Requires the matched component not to have the given attribute.
     *
     * @param attribute
     *            the attribute that must be absent
     * @return this locator, for chaining
     */
    public SELF withoutAttribute(String attribute) {
        resetCache();
        query.withoutAttribute(attribute);
        return self();
    }

    /**
     * Requires the matched component not to have the given attribute value (or
     * not to have the attribute at all).
     *
     * @param attribute
     *            the attribute to check
     * @param value
     *            the value the attribute must not have
     * @return this locator, for chaining
     */
    public SELF withoutAttribute(String attribute, String value) {
        resetCache();
        query.withoutAttribute(attribute, value);
        return self();
    }

    /**
     * Requires the matched component to sit in the given named slot of the
     * component that hosts it, nested content included.
     * <p>
     * Everything below a slot matches, and where slots nest the outermost one
     * wins. Pair this with {@link #inside(Component)} or
     * {@link #inside(Locator)} to bound the search to one host, which is also
     * what keeps a slot that host is itself placed in out of the result. Slot
     * names are component specific — see
     * {@link ComponentQuery#withinSlot(String)} for annotated component trees.
     *
     * @param slot
     *            the name of the slot the component must sit in
     * @return this locator, for chaining
     * @see ComponentQuery#withinSlot(String)
     * @since 25.3
     */
    public SELF withinSlot(String slot) {
        resetCache();
        query.withinSlot(slot);
        return self();
    }

    /**
     * Requires the matched component to satisfy the given predicate.
     *
     * @param condition
     *            the predicate the component must satisfy
     * @return this locator, for chaining
     */
    public SELF withCondition(Predicate<C> condition) {
        resetCache();
        query.withCondition(condition);
        return self();
    }

    /**
     * Requires the matched component to satisfy the given predicate, described
     * by the given text in the message of a failed lookup.
     *
     * @param condition
     *            the predicate the component must satisfy
     * @param description
     *            describes the condition in the message of a failed lookup
     * @return this locator, for chaining
     * @see ComponentQuery#withCondition(Predicate, String)
     * @since 25.4
     */
    public SELF withCondition(Predicate<C> condition, String description) {
        resetCache();
        query.withCondition(condition, description);
        return self();
    }

    /**
     * Escape hatch for filters not directly exposed on Locator. Applies the
     * given operator to the underlying {@link ComponentQuery}, letting users
     * compose any filter the query supports without subclassing.
     *
     * <pre>
     * findButton().with(q -&gt; q.withPropertyValue(Button::getText, "Save"))
     *         .click();
     * </pre>
     *
     * Honors the {@link UnaryOperator} contract: whatever the operator returns
     * becomes the locator's new underlying query. {@code
     * ComponentQuery}'s built-in filter methods all return {@code this}, so a
     * fluent chain just re-installs the same instance; an operator that builds
     * and returns a fresh query replaces the prior one wholesale.
     *
     * @param op
     *            the operator applied to the underlying query
     * @return this locator, for chaining
     * @throws IllegalStateException
     *             if the operator returns {@code null} instead of a
     *             {@code ComponentQuery} — the operator is expected either to
     *             mutate and return the same instance, or to build and return a
     *             fresh one.
     */
    public SELF with(UnaryOperator<ComponentQuery<C>> op) {
        resetCache();
        ComponentQuery<C> next = op.apply(query);
        if (next == null) {
            throw new IllegalStateException(
                    "Locator.with operator must return a non-null"
                            + " ComponentQuery (typically by chaining filter"
                            + " calls that return the same instance, or by"
                            + " constructing and returning a fresh query).");
        }
        this.query = next;
        return self();
    }

    /**
     * Scopes the search to descendants of the given component. Replaces any
     * lazy parent previously installed by {@link #inside(Locator)} with a fixed
     * reference.
     *
     * @param parent
     *            the component whose descendants are searched
     * @return this locator, for chaining
     */
    public SELF inside(Component parent) {
        resetCache();
        this.parentLocator = null;
        query.from(parent);
        return self();
    }

    /**
     * Scopes the search to descendants of the component matched by the given
     * locator.
     * <p>
     * The parent is resolved <em>lazily</em>, at child-resolution time: each
     * call to {@link #component()}, {@link #components()}, or {@link #exists()}
     * first invokes {@code parent.component()} and installs the result as this
     * locator's search context. A later {@link #invalidate()} on {@code parent}
     * therefore propagates — the next child action re-resolves both. Calling
     * {@link #inside(Component)} afterwards replaces this lazy parent with a
     * fixed reference; calling {@code inside(Locator)} again replaces the lazy
     * parent.
     *
     * @param parent
     *            the locator matching the component whose descendants are
     *            searched
     * @return this locator, for chaining
     * @throws NullPointerException
     *             if {@code parent} is {@code null}
     * @throws IllegalArgumentException
     *             if {@code parent} is this locator itself — a self-reference
     *             would recurse indefinitely under lazy resolution
     */
    public SELF inside(Locator<?, ?> parent) {
        Objects.requireNonNull(parent, "parent");
        if (parent == this) {
            throw new IllegalArgumentException(
                    "A locator cannot scope itself inside itself");
        }
        resetCache();
        this.parentLocator = parent;
        return self();
    }

    /**
     * Picks the n-th match (1-based) when the filter chain yields multiple
     * matches. Without this, the default expectation is exactly one match.
     *
     * @param index
     *            the 1-based index of the match to pick
     * @return this locator, for chaining
     * @throws IllegalArgumentException
     *             if {@code index} is zero or negative — mirrors
     *             {@link ComponentQuery#atIndex(int)}'s own contract, so the
     *             violation is reported at the locator's filter step rather
     *             than masked into a "single match" resolution at action time.
     */
    public SELF atIndex(int index) {
        if (index <= 0) {
            throw new IllegalArgumentException(
                    "Index must be greater than zero, but was " + index);
        }
        resetCache();
        this.pickIndex = index;
        return self();
    }

    /**
     * Resolves the locator to a single matching component, caching the result.
     * Subclasses call this from action methods (e.g. {@code click}).
     *
     * @return the matched component
     * @throws java.util.NoSuchElementException
     *             if no component matches or more than one matches (and no
     *             {@link #atIndex(int)} was provided)
     */
    public C component() {
        if (resolved == null) {
            prepareQueryContext();
            resolved = pickIndex > 0 ? query.atIndex(pickIndex)
                    : query.single();
        }
        return resolved;
    }

    /**
     * Returns all matching components, bypassing the cache. Useful for
     * assertions on counts without committing to a single match.
     *
     * @return every component the filter chain matches
     */
    public List<C> components() {
        prepareQueryContext();
        return query.all();
    }

    /**
     * Returns {@code true} if the filter chain matches at least one component.
     *
     * @return {@code true} if at least one component matches
     */
    public boolean exists() {
        prepareQueryContext();
        return query.exists();
    }

    /**
     * Rewinds picker state: discards any cached resolution and clears the
     * {@link #atIndex(int)} pick. Filter methods on this class call a private
     * cache-only reset internally, so they keep the locator's
     * {@code atIndex(n)} sticky as part of the filter chain. {@code
     * invalidate()} is the explicit "rewind" hatch: after a UI change that
     * replaces or detaches the resolved component, calling it forces the next
     * action to re-resolve, and also drops the pick so the next resolution
     * defaults back to "single match expected" until the caller re-applies
     * {@link #atIndex(int)}.
     *
     * @return this locator, for chaining
     */
    public SELF invalidate() {
        resetCache();
        pickIndex = 0;
        return self();
    }

    /**
     * Package-private hook for mixin interfaces in the same package (e.g.
     * {@link HasLabelFilter}, {@link HasTextFilter}). Resets the resolution
     * cache, applies the given operation to the underlying
     * {@link ComponentQuery}, and returns {@code self()} for fluent chaining.
     * <p>
     * Mixin defaults call this from a {@code default} method bound to a
     * specific Vaadin {@code Has*} interface, which gates the filter at compile
     * time to component types where the filter is actually meaningful.
     */
    SELF applyFilter(Consumer<ComponentQuery<C>> op) {
        resetCache();
        op.accept(query);
        return self();
    }

    private void resetCache() {
        resolved = null;
    }

    private void prepareQueryContext() {
        if (parentLocator != null) {
            query.from(parentLocator.component());
        }
    }

    /**
     * Returns this locator, typed as the concrete subtype, so the filter steps
     * can chain fluently.
     *
     * @return this locator
     */
    @SuppressWarnings("unchecked")
    protected SELF self() {
        return (SELF) this;
    }
}
