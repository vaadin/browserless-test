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
package com.vaadin.flow.component.combobox;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.vaadin.browserless.ComponentTester;
import com.vaadin.browserless.Tests;
import com.vaadin.browserless.internal.BasicUtils;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.ItemLabelGenerator;
import com.vaadin.flow.data.provider.DataCommunicator;
import com.vaadin.flow.data.provider.DataProvider;
import com.vaadin.flow.data.provider.IdentifierProvider;
import com.vaadin.flow.function.SerializableConsumer;

/**
 * Tester for MultiSelectComboBox components.
 *
 * @param <T>
 *            component type
 * @param <Y>
 *            item type
 * @since 1.0
 */
@Tests(fqn = "com.vaadin.flow.component.combobox.MultiSelectComboBox")
public class MultiSelectComboBoxTester<T extends MultiSelectComboBox<Y>, Y>
        extends ComponentTester<T> {
    /**
     * Wrap given component for testing.
     *
     * @param component
     *            target component
     */
    public MultiSelectComboBoxTester(T component) {
        super(component);
    }

    /**
     * Simulate writing a filter to the combobox. As typing does in the browser,
     * the filter is applied to the data provider and to the component's
     * {@code filter} property.
     * <p>
     * Use {@link #getSuggestions()} to get the string values show in the
     * dropdown or {@link #getSuggestionItems()} to get the actual items in the
     * suggestion.
     *
     * @param filter
     *            string to use for filtering
     */
    public void setFilter(String filter) {
        ensureComponentIsUsable();
        applyFilter(filter);
    }

    private void applyFilter(String filter) {
        try {
            final Field dataControllerField = getField(ComboBoxBase.class,
                    "dataController");
            ComboBoxDataController<T> dataController = (ComboBoxDataController) dataControllerField
                    .get(getComponent());
            final Field filterSlot = getField(ComboBoxDataController.class,
                    "filterSlot");
            ((SerializableConsumer<String>) filterSlot.get(dataController))
                    .accept(filter);
        } catch (IllegalAccessException e) {
            throw new RuntimeException(e);
        }
        setPropertyAsUser("filter", filter);
    }

    /**
     * Select items by client string representation.
     * <p>
     * Replaces the whole selection with the items whose labels match, and
     * empties it when {@code selection} is {@code null}. Labels that match no
     * item are ignored as long as at least one label matches.
     *
     * @param selection
     *            item representations as strings
     * @throws IllegalStateException
     *             if the component is not usable
     * @throws IllegalArgumentException
     *             if none of the labels matches an item; the selection is then
     *             left unchanged
     * @deprecated use {@link #selectItems(String...)}, which adds the items to
     *             the current selection as ticking them in the overlay does. To
     *             replace the selection, call {@link #deselectAll()} first; to
     *             empty it, call {@link #deselectAll()} instead of passing
     *             {@code null}.
     */
    @Deprecated
    public void selectItem(String... selection) {
        ensureComponentIsUsable();
        if (selection == null) {
            setValueAsUser(getComponent().getEmptyValue());
            return;
        }
        List<String> toBeSelected = Arrays.asList(selection);
        final List<Y> suggestionItems = getSuggestionItems();
        final ItemLabelGenerator<Y> itemLabelGenerator = getComponent()
                .getItemLabelGenerator();
        final Set<Y> filtered = suggestionItems.stream().filter(
                item -> toBeSelected.contains(itemLabelGenerator.apply(item)))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (filtered.isEmpty()) {
            throw new IllegalArgumentException(
                    "No item found for '" + Arrays.toString(selection) + "'");
        }
        setValueAsUser(filtered);
    }

    /**
     * Selects items by client string representation, as ticking them in the
     * overlay does.
     * <p>
     * The items are added to the current selection; items that are already
     * selected stay selected. Labels are matched against the current
     * suggestions, so a filter set with {@link #setFilter(String)} is taken
     * into account.
     *
     * <p>
     * Passing no labels leaves the selection unchanged.
     *
     * @param selection
     *            item representations as strings, not {@code null}
     * @throws IllegalStateException
     *             if the component is not usable
     * @throws IllegalArgumentException
     *             if {@code selection} is {@code null} or contains a label that
     *             matches no item
     */
    public void selectItems(String... selection) {
        selectItems(selection == null ? null : Arrays.asList(selection));
    }

    /**
     * Selects items by client string representation, as ticking them in the
     * overlay does.
     * <p>
     * The items are added to the current selection; items that are already
     * selected stay selected. Labels are matched against the current
     * suggestions, so a filter set with {@link #setFilter(String)} is taken
     * into account.
     * <p>
     * Passing an empty collection leaves the selection unchanged.
     *
     * @param selection
     *            item representations as strings, not {@code null}
     * @throws IllegalStateException
     *             if the component is not usable
     * @throws IllegalArgumentException
     *             if {@code selection} is {@code null} or contains a label that
     *             matches no item
     */
    public void selectItems(Collection<String> selection) {
        ensureComponentIsUsable();
        setValueAsUser(
                withAdded(getItemsForLabels(getSuggestionItems(), selection)));
    }

    /**
     * Deselects items by client string representation, as unticking them in the
     * overlay does.
     * <p>
     * Other selected items stay selected. Labels are matched against the
     * current selection, so an item hidden by the filter can still be
     * deselected, as removing its chip does.
     *
     * <p>
     * Passing no labels leaves the selection unchanged.
     *
     * @param selection
     *            item representations as strings, not {@code null}
     * @throws IllegalStateException
     *             if the component is not usable
     * @throws IllegalArgumentException
     *             if {@code selection} is {@code null} or contains a label that
     *             matches no selected item
     */
    public void deselectItems(String... selection) {
        deselectItems(selection == null ? null : Arrays.asList(selection));
    }

    /**
     * Deselects items by client string representation, as unticking them in the
     * overlay does.
     * <p>
     * Other selected items stay selected. Labels are matched against the
     * current selection, so an item hidden by the filter can still be
     * deselected, as removing its chip does.
     * <p>
     * Passing an empty collection leaves the selection unchanged.
     *
     * @param selection
     *            item representations as strings, not {@code null}
     * @throws IllegalStateException
     *             if the component is not usable
     * @throws IllegalArgumentException
     *             if {@code selection} is {@code null} or contains a label that
     *             matches no selected item
     */
    public void deselectItems(Collection<String> selection) {
        ensureComponentIsUsable();
        Set<Y> value = new LinkedHashSet<>(getSelected());
        value.removeAll(getItemsForLabels(value, selection));
        setValueAsUser(value);
    }

    /**
     * Deselects all items, as unticking every selected item in the overlay
     * does.
     * <p>
     * Unlike {@link #clickClearButton()}, this does not require the clear
     * button to be visible.
     *
     * @throws IllegalStateException
     *             if the component is not usable
     */
    public void deselectAll() {
        ensureComponentIsUsable();
        setValueAsUser(getComponent().getEmptyValue());
    }

    // Suggestions are fetched anew, so an already selected item, or an item
    // matched by more than one fetch, can come back as a different instance.
    // The component identifies items by their id, not by equals.
    private Set<Y> withAdded(Collection<Y> items) {
        final Set<Y> value = new LinkedHashSet<>(getSelected());
        final Set<Object> addedIds = new HashSet<>();
        for (Y item : items) {
            if (!getComponent().isSelected(item)
                    && addedIds.add(getItemId(item))) {
                value.add(item);
            }
        }
        return value;
    }

    // Resolves the id the same way the component's data views do.
    @SuppressWarnings("unchecked")
    private Object getItemId(Y item) {
        final IdentifierProvider<Y> identifierProvider = ComponentUtil
                .getData(getComponent(), IdentifierProvider.class);
        if (identifierProvider != null) {
            return identifierProvider.apply(item);
        }
        final DataProvider<Y, ?> dataProvider = getComponent()
                .getDataProvider();
        return dataProvider == null ? item : dataProvider.getId(item);
    }

    private Set<Y> getItemsForLabels(Collection<Y> candidates,
            Collection<String> labels) {
        if (labels == null) {
            throw new IllegalArgumentException("Selection must not be null");
        }
        final ItemLabelGenerator<Y> itemLabelGenerator = getComponent()
                .getItemLabelGenerator();
        Set<Y> items = new LinkedHashSet<>();
        for (String label : labels) {
            List<Y> matches = candidates.stream()
                    .filter(item -> Objects
                            .equals(itemLabelGenerator.apply(item), label))
                    .toList();
            if (matches.isEmpty()) {
                throw new IllegalArgumentException(
                        "No item found for '" + label + "'");
            }
            items.addAll(matches);
        }
        return items;
    }

    /**
     * Selects the item matching a partial text, as if the user typed the text
     * into the combobox and picked the only remaining suggestion.
     * <p>
     * The text is applied as a filter, so matching follows the component's own
     * filtering: by default a case-insensitive "label contains" match, or the
     * {@code ItemFilter} / data provider filter the application configured.
     * Exactly one item has to match, so a test fails rather than picking an
     * item it did not clearly name. This also applies when the text equals the
     * full label of one of the matching items; use {@code selectItems} to pick
     * an item by its exact label. This rule does not depend on the component's
     * {@code PartialMatchMode}. Use {@link #selectItemsContaining(String...)}
     * to pick every item a text matches.
     * <p>
     * As in the browser, the item is added to the current selection. Unlike the
     * browser, where picking an already selected item deselects it, an already
     * selected item stays selected. Afterwards the filter is cleared, or kept
     * at the text when {@code keepFilter} is enabled, as in the browser. It
     * also stays when a value change listener disables, hides or detaches the
     * component, or makes it inert, as the server then ignores the browser's
     * update. If matching fails, the selection is left unchanged and the filter
     * set before the call is restored.
     *
     * <pre>
     * // items "Berlin", "Bern", "Bernau", "Helsinki"
     * comboBoxTester.selectItemContaining("hel"); // adds "Helsinki"
     * comboBoxTester.selectItemContaining("bernau"); // adds "Bernau"
     * comboBoxTester.selectItemContaining("bern"); // throws, "Bern" and
     *                                              // "Bernau" match
     * </pre>
     *
     * @param text
     *            the text the user types to find the item, not {@code null}
     * @throws IllegalArgumentException
     *             if the text is {@code null}, matches no item, or matches more
     *             than one item
     * @throws IllegalStateException
     *             if the component is not usable
     * @see #selectItems(String...)
     */
    public void selectItemContaining(String text) {
        ensureComponentIsUsable();
        if (text == null) {
            throw new IllegalArgumentException("text must not be null");
        }
        final String previousFilter = getFilter();
        final Y item;
        try {
            setFilter(text);
            item = getSingleSuggestionMatching(text);
        } catch (RuntimeException e) {
            setFilter(previousFilter);
            throw e;
        }
        setValueAsUser(withAdded(List.of(item)));
        clearFilterAfterCommit();
    }

    /**
     * Selects every item matching partial texts, as if the user typed each text
     * into the combobox and ticked all remaining suggestions.
     * <p>
     * Each text is applied as a filter, so matching follows the component's own
     * filtering: by default a case-insensitive "label contains" match, or the
     * {@code ItemFilter} / data provider filter the application configured.
     * Every text has to match at least one item. Use
     * {@link #selectItemContaining(String)} to pick exactly one item.
     * <p>
     * As in the browser, the matched items are added to the current selection.
     * Unlike the browser, where picking an already selected item deselects it,
     * already selected matches stay selected, so an item matched by more than
     * one text is selected once. All matches are committed in one value change.
     * In the browser, ticking several matches of one text needs
     * {@code keepFilter}, because the filter is otherwise cleared after each
     * pick, and every pick is its own value change. Afterwards the filter is
     * cleared, or kept at the last text when {@code keepFilter} is enabled, as
     * in the browser. It also stays when a value change listener disables,
     * hides or detaches the component, or makes it inert, as the server then
     * ignores the browser's update. If matching fails, the selection is left
     * unchanged and the filter set before the call is restored.
     *
     * <pre>
     * // items "Berlin", "Bern", "Helsinki"
     * comboBoxTester.selectItemsContaining("ber"); // adds Berlin, Bern
     * comboBoxTester.selectItemsContaining("hel", "lin"); // adds Helsinki,
     *                                                     // Berlin
     * </pre>
     *
     * @param texts
     *            the texts the user types to find the items, at least one, none
     *            of them {@code null}
     * @throws IllegalArgumentException
     *             if no text is given, a text is {@code null}, or a text
     *             matches no item
     * @throws IllegalStateException
     *             if the component is not usable
     * @see #selectItems(String...)
     */
    public void selectItemsContaining(String... texts) {
        ensureComponentIsUsable();
        if (texts == null || texts.length == 0) {
            throw new IllegalArgumentException(
                    "At least one text has to be given");
        }
        if (Arrays.asList(texts).contains(null)) {
            throw new IllegalArgumentException("texts must not contain null");
        }
        final String previousFilter = getFilter();
        final List<Y> matched = new ArrayList<>();
        try {
            for (String text : texts) {
                setFilter(text);
                final List<Y> matches = getSuggestionItems();
                if (matches.isEmpty()) {
                    throw new IllegalArgumentException(
                            "No item found containing '" + text + "'");
                }
                matched.addAll(matches);
            }
        } catch (RuntimeException e) {
            setFilter(previousFilter);
            throw e;
        }
        setValueAsUser(withAdded(matched));
        clearFilterAfterCommit();
    }

    // A value change listener may have disabled, hidden or detached the
    // component, or made it inert by opening a modal. The browser still
    // clears its input, but the server then ignores the filter update, so the
    // server-side filter stays as typed. A read-only component still accepts
    // it, hence the check without the read-only state.
    private void clearFilterAfterCommit() {
        if (getComponent().isKeepFilter()) {
            return;
        }
        if (isUsable(getComponent())) {
            applyFilter("");
        }
    }

    private Y getSingleSuggestionMatching(String text) {
        final List<Y> matches = getSuggestionItems();
        if (matches.size() == 1) {
            return matches.get(0);
        }
        throw new IllegalArgumentException(matches.isEmpty()
                ? "No item found containing '" + text + "'"
                : "Multiple items found containing '" + text + "': "
                        + matches.stream()
                                .map(getComponent().getItemLabelGenerator())
                                .toList());
    }

    private String getFilter() {
        final String filter = getComponent().getFilter();
        return filter == null ? "" : filter;
    }

    /**
     * Clears the selection by clicking the clear button, as the user would.
     * <p>
     * Requires the clear button to be visible — a hidden clear button is not
     * something the user can click. {@link #deselectAll()} clears the selection
     * without that requirement.
     *
     * @throws IllegalStateException
     *             if the component is not usable, or its clear button is not
     *             visible
     * @since 25.3
     */
    public void clickClearButton() {
        clickClearButtonAsUser();
    }

    /**
     * Get the currently selected item.
     *
     * @return current selection
     */
    public Set<Y> getSelected() {
        return getComponent().getValue();
    }

    /**
     * Get dropdown suggestions as String representations sent to the client.
     * Any filter that is set is taken into account.
     *
     * @return List of item representation strings
     */
    public List<String> getSuggestions() {
        final List<Y> suggestionItems = getSuggestionItems();
        final ItemLabelGenerator<Y> itemLabelGenerator = getComponent()
                .getItemLabelGenerator();

        return suggestionItems.stream()
                .map(item -> itemLabelGenerator.apply(item))
                .collect(Collectors.toList());
    }

    /**
     * Get the actual items for the dropdown as a List. Any filter that is set
     * is taken into account.
     *
     * @return List of items
     */
    public List<Y> getSuggestionItems() {
        try {
            final Field dataControllerField = getField(ComboBoxBase.class,
                    "dataController");
            ComboBoxDataController<T> dataController = (ComboBoxDataController) dataControllerField
                    .get(getComponent());
            final Field dataCommunicatorField = getField(
                    ComboBoxDataController.class, "dataCommunicator");
            final DataCommunicator<T> dataCommunicator = (DataCommunicator) dataCommunicatorField
                    .get(dataController);

            final Method fetchFromProvider = getMethod(DataCommunicator.class,
                    "fetchFromProvider", int.class, int.class);
            List<Y> result = ((Stream<Y>) fetchFromProvider.invoke(
                    dataCommunicator, 0, BasicUtils.get_saneFetchLimit()))
                    .collect(Collectors.toList());
            return result;
        } catch (IllegalAccessException | InvocationTargetException e) {
            throw new RuntimeException(e);
        }
    }
}
