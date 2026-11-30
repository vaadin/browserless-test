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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.vaadin.browserless.BrowserlessTest;
import com.vaadin.browserless.ClearButtonContract;
import com.vaadin.browserless.ViewPackages;
import com.vaadin.flow.component.HasValue;
import com.vaadin.flow.component.combobox.MultiSelectComboBoxView.Name;
import com.vaadin.flow.data.provider.CallbackDataProvider;
import com.vaadin.flow.data.provider.Query;
import com.vaadin.flow.router.RouteConfiguration;

@ViewPackages
public class MultiSelectComboBoxTesterTest extends BrowserlessTest
        implements ClearButtonContract {

    MultiSelectComboBoxView view;

    @BeforeEach
    void init() {
        RouteConfiguration.forApplicationScope()
                .setAnnotatedRoute(MultiSelectComboBoxView.class);
        view = navigate(MultiSelectComboBoxView.class);
    }

    @Test
    void readOnlyComboBox_isNotUsable() {
        view.combo.setReadOnly(true);

        Assertions.assertFalse(test(view.combo).isUsable(),
                "Read only MultiSelectComboBox shouldn't be usable");
        Assertions.assertThrows(IllegalStateException.class,
                () -> test(view.combo).selectItem("test-foo"));
        Assertions.assertThrows(IllegalStateException.class,
                () -> test(view.combo).selectItem((String[]) null));
        Assertions.assertThrows(IllegalStateException.class,
                () -> test(view.combo).selectItems("test-foo"));
        Assertions.assertThrows(IllegalStateException.class,
                () -> test(view.combo).deselectItems("test-foo"));
        Assertions.assertThrows(IllegalStateException.class,
                () -> test(view.combo).deselectAll());
    }

    @Test
    void readOnlyComboBox_setFilter_throws() {
        view.combo.setReadOnly(true);

        Assertions.assertThrows(IllegalStateException.class,
                () -> test(view.combo).setFilter("fo"));
    }

    @Test
    void notUsableComboBox_selectItem_throws() {
        view.combo.setEnabled(false);

        Assertions.assertThrows(IllegalStateException.class,
                () -> test(view.combo).selectItem("test-foo"));
        Assertions.assertThrows(IllegalStateException.class,
                () -> test(view.combo).selectItem((String[]) null));
        Assertions.assertThrows(IllegalStateException.class,
                () -> test(view.combo).selectItems("test-foo"));
        Assertions.assertThrows(IllegalStateException.class,
                () -> test(view.combo).deselectItems("test-foo"));
        Assertions.assertThrows(IllegalStateException.class,
                () -> test(view.combo).deselectAll());
        Assertions.assertThrows(IllegalStateException.class,
                () -> test(view.combo).selectItemContaining("fo"));
        Assertions.assertThrows(IllegalStateException.class,
                () -> test(view.combo).selectItemsContaining("fo"));
    }

    @Test
    void getSuggestionItems_noFilter_allItemsReturned() {
        final List<MultiSelectComboBoxView.Name> suggestions = test(view.combo)
                .getSuggestionItems();
        Assertions.assertIterableEquals(view.items, suggestions);
    }

    @Test
    void getSuggestions_noFilter_allItemsReturned() {
        final List<String> suggestions = test(view.combo).getSuggestions();
        Assertions.assertIterableEquals(Arrays.asList("test-foo", "test-bar"),
                suggestions);
    }

    @Test
    void setFilter_getSuggestions_filterIsApplied() {
        List<Boolean> userOriginated = new ArrayList<>();
        view.combo.getElement().addPropertyChangeListener("filter",
                ev -> userOriginated.add(ev.isUserOriginated()));

        test(view.combo).setFilter("fo");
        final List<String> suggestions = test(view.combo).getSuggestions();
        Assertions.assertEquals(1, suggestions.size());
        Assertions.assertEquals("test-foo", suggestions.get(0));
        Assertions.assertEquals("fo", view.combo.getFilter(),
                "Filter should reach the component property as typing does");
        Assertions.assertEquals(List.of(true), userOriginated,
                "Filter property change should reach the application as a"
                        + " user action");
    }

    @Test
    void selectItem_selectsCorrectItem() {
        Assertions.assertTrue(test(view.combo).getSelected().isEmpty());

        test(view.combo).selectItem("test-foo");

        Assertions.assertIterableEquals(Set.of(view.items.get(0)),
                test(view.combo).getSelected());

        test(view.combo).selectItem("test-bar");

        Assertions.assertEquals(Set.of(view.items.get(1)),
                test(view.combo).getSelected(),
                "selectItem should replace the selection");

        test(view.combo).selectItem("test-foo", "test-baz");

        Assertions.assertEquals(Set.of(view.items.get(0)),
                test(view.combo).getSelected(),
                "Unmatched labels should be ignored when another one matches");

        Assertions.assertThrows(IllegalArgumentException.class,
                () -> test(view.combo).selectItem("test-baz"));
        Assertions.assertEquals(Set.of(view.items.get(0)),
                test(view.combo).getSelected());

        test(view.combo).selectItem("test-foo", "test-bar");

        Assertions.assertEquals(Set.copyOf(view.items),
                test(view.combo).getSelected());

        test(view.combo).selectItem(null);

        Assertions.assertTrue(test(view.combo).getSelected().isEmpty(),
                "Selecting null should clear selection");
    }

    @Test
    void selectItems_addsToSelection() {
        test(view.combo).selectItems("test-foo");

        Assertions.assertEquals(Set.of(view.items.get(0)),
                test(view.combo).getSelected());

        test(view.combo).selectItems("test-bar");

        Assertions.assertEquals(Set.copyOf(view.items),
                test(view.combo).getSelected());

        test(view.combo).selectItems("test-foo");

        Assertions.assertEquals(Set.copyOf(view.items),
                test(view.combo).getSelected(),
                "Selecting an already selected item should keep it selected");
    }

    @Test
    void deselectItems_removesOnlyGivenItems() {
        view.combo.setValue(Set.copyOf(view.items));

        test(view.combo).setFilter("bar");
        test(view.combo).deselectItems("test-foo");

        Assertions.assertEquals(Set.of(view.items.get(1)),
                test(view.combo).getSelected(),
                "An item hidden by the filter should still be deselectable");
    }

    @Test
    void selectItemsAndDeselectItems_multipleLabels_actOnEveryItem() {
        test(view.combo).selectItems("test-foo", "test-bar");

        Assertions.assertEquals(Set.copyOf(view.items),
                test(view.combo).getSelected());

        test(view.combo).deselectItems(List.of("test-foo", "test-bar"));

        Assertions.assertTrue(test(view.combo).getSelected().isEmpty());

        test(view.combo).selectItems(List.of("test-foo", "test-bar"));

        Assertions.assertEquals(Set.copyOf(view.items),
                test(view.combo).getSelected());

        test(view.combo).deselectItems("test-foo", "test-bar");

        Assertions.assertTrue(test(view.combo).getSelected().isEmpty());
    }

    @Test
    void selectItemsAndDeselectItems_noLabels_leaveSelectionUnchanged() {
        view.combo.setValue(Set.of(view.items.get(0)));
        AtomicInteger events = new AtomicInteger();
        view.combo.addValueChangeListener(e -> events.incrementAndGet());

        test(view.combo).selectItems();
        test(view.combo).deselectItems();
        test(view.combo).selectItems(List.of());
        test(view.combo).deselectItems(List.of());

        Assertions.assertEquals(Set.of(view.items.get(0)),
                test(view.combo).getSelected());
        Assertions.assertEquals(0, events.get());
    }

    @Test
    void deselectAll_emptiesSelectionWithoutClearButton() {
        view.combo.setValue(Set.copyOf(view.items));
        view.combo.setClearButtonVisible(false);

        test(view.combo).deselectAll();

        Assertions.assertTrue(test(view.combo).getSelected().isEmpty());
    }

    @Test
    void selectItemsAndDeselectItems_unmatchedLabel_throws() {
        view.combo.setValue(Set.of(view.items.get(0)));

        Assertions.assertThrows(IllegalArgumentException.class,
                () -> test(view.combo).selectItems("test-bar", "test-baz"));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> test(view.combo).deselectItems("test-foo", "test-baz"));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> test(view.combo).selectItems((String[]) null));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> test(view.combo).deselectItems((String[]) null));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> test(view.combo).selectItems((List<String>) null));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> test(view.combo).deselectItems((List<String>) null));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> test(view.combo).deselectItems("test-bar"),
                "An item that is not selected cannot be deselected");
        test(view.combo).setFilter("bar");
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> test(view.combo).selectItems("test-foo"),
                "An item hidden by the filter cannot be selected");

        Assertions.assertEquals(Set.of(view.items.get(0)),
                test(view.combo).getSelected(),
                "A failed call should leave the selection unchanged");
    }

    @Test
    void selectionChangesLookLikeUserInteraction() {
        List<Boolean> fromClient = new ArrayList<>();
        view.combo.addValueChangeListener(
                ev -> fromClient.add(ev.isFromClient()));

        test(view.combo).selectItem("test-foo");
        test(view.combo).selectItems("test-bar");
        test(view.combo).deselectItems("test-foo");
        test(view.combo).deselectAll();
        test(view.combo).selectItem("test-foo");
        test(view.combo).selectItem(null);

        Assertions.assertEquals(6, fromClient.size(),
                "Every interaction should fire a value change event");
        Assertions.assertFalse(fromClient.contains(false),
                "Tester driven value changes should report isFromClient() == true");
    }

    @Test
    void selectItem_selectionModelStaysInSyncWithValue() {
        test(view.combo).selectItem("test-bar");

        Assertions.assertEquals(Set.of(view.items.get(1)),
                view.combo.getSelectedItems());
        Assertions.assertTrue(view.combo.isSelected(view.items.get(1)));
        Assertions.assertFalse(view.combo.isSelected(view.items.get(0)));
    }

    @Test
    void selectItems_selectionModelStaysInSyncWithValue() {
        test(view.combo).selectItems("test-bar");

        Assertions.assertEquals(Set.of(view.items.get(1)),
                view.combo.getSelectedItems());
        Assertions.assertTrue(view.combo.isSelected(view.items.get(1)));
        Assertions.assertFalse(view.combo.isSelected(view.items.get(0)));
    }

    // Each action selects foo and bar
    static Stream<Arguments> selectFooAndBar() {
        return Stream.of(
                Arguments.of("selectItems",
                        (SelectAction) tester -> tester.selectItems("test-foo",
                                "test-bar")),
                // "fo" and "oo" match foo in separate fetches
                Arguments.of("selectItemsContaining",
                        (SelectAction) tester -> tester
                                .selectItemsContaining("fo", "oo", "bar")),
                Arguments.of("selectItemContaining", (SelectAction) tester -> {
                    tester.selectItemContaining("foo");
                    tester.selectItemContaining("bar");
                }));
    }

    interface SelectAction extends
            Consumer<MultiSelectComboBoxTester<MultiSelectComboBox<Name>, Name>> {
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("selectFooAndBar")
    void select_alreadySelectedItemFetchedAgain_notDuplicated(String method,
            SelectAction select) {
        // Each fetch returns new instances and Name has no equals, so only the
        // data provider id tells that an item is already selected
        view.combo.setItems(new CallbackDataProvider<Name, String>(
                MultiSelectComboBoxTesterTest::fetchNewInstances,
                query -> (int) fetchNewInstances(query).count(),
                Name::getName));
        assertReselectingKeepsValue(select);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("selectFooAndBar")
    void select_alreadySelectedItemFetchedAgain_identifiedByDataView(
            String method, SelectAction select) {
        view.combo.setItems(MultiSelectComboBoxTesterTest::fetchNewInstances);
        view.combo.getLazyDataView().setIdentifierProvider(Name::getName);
        assertReselectingKeepsValue(select);
    }

    private static Stream<Name> fetchNewInstances(Query<Name, String> query) {
        String filter = query.getFilter().orElse("");
        return Stream.of("foo", "bar").filter(name -> name.contains(filter))
                .map(Name::new).skip(query.getOffset()).limit(query.getLimit());
    }

    private void assertReselectingKeepsValue(SelectAction select) {
        test(view.combo).selectItems("test-foo");
        AtomicInteger valueChanges = new AtomicInteger();
        view.combo.addValueChangeListener(e -> valueChanges.incrementAndGet());

        select.accept(test(view.combo));

        Assertions.assertEquals(List.of("foo", "bar"),
                view.combo.getValue().stream().map(Name::getName).toList());
        Assertions.assertEquals(view.combo.getSelectedItems(),
                view.combo.getValue());

        // Repeated, so that the second call writes the same item keys again
        select.accept(test(view.combo));
        select.accept(test(view.combo));

        Assertions.assertEquals(List.of("foo", "bar"),
                view.combo.getValue().stream().map(Name::getName).toList());
        Assertions.assertEquals(view.combo.getSelectedItems(),
                view.combo.getValue());
        Assertions.assertEquals(1, valueChanges.get(),
                "Selecting already selected items should not change the value");
    }

    @Test
    void selectItemContaining_addsMatchToSelectionAsUser() {
        view.combo.setValue(Set.of(view.items.get(0)));
        test(view.combo).setFilter("fo");
        List<Boolean> fromClient = new ArrayList<>();
        List<String> filterAtCommit = new ArrayList<>();
        view.combo.addValueChangeListener(ev -> {
            fromClient.add(ev.isFromClient());
            filterAtCommit.add(view.combo.getFilter());
        });

        test(view.combo).selectItemContaining("BA");

        Assertions.assertEquals(Set.copyOf(view.items),
                test(view.combo).getSelected());
        Assertions.assertEquals(List.of(true), fromClient);
        Assertions.assertEquals(List.of("BA"), filterAtCommit,
                "Value should be committed before the filter is cleared");
        Assertions.assertEquals(2, test(view.combo).getSuggestions().size(),
                "Filter should be cleared after selecting");

        test(view.combo).selectItemContaining("BA");

        Assertions.assertEquals(Set.copyOf(view.items),
                test(view.combo).getSelected(),
                "An already selected match should stay selected");
    }

    @Test
    void selectItemContaining_fullLabelOfSeveralMatches_throws() {
        MultiSelectComboBox<String> cities = new MultiSelectComboBox<>();
        cities.setItems("Berlin", "Bern", "Bernau");
        view.add(cities);

        Assertions.assertThrows(IllegalArgumentException.class,
                () -> test(cities).selectItemContaining("Bern"),
                "A text that is one item's full label but also matches others"
                        + " should be ambiguous");
        Assertions.assertEquals(Set.of(), test(cities).getSelected());
    }

    @Test
    void selectItemContaining_noOrAmbiguousMatch_throws() {
        view.combo.setValue(Set.of(view.items.get(1)));
        test(view.combo).setFilter("fo");

        IllegalArgumentException multiple = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> test(view.combo).selectItemContaining("test"));
        Assertions.assertTrue(
                multiple.getMessage().contains("[test-foo, test-bar]"),
                multiple.getMessage());
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> test(view.combo).selectItemContaining("baz"));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> test(view.combo).selectItemContaining(null));

        Assertions.assertEquals(Set.of(view.items.get(1)),
                test(view.combo).getSelected());
        Assertions.assertEquals(List.of("test-foo"),
                test(view.combo).getSuggestions(),
                "Previous filter should be restored after a failed selection");
    }

    @Test
    void selectItemsContaining_addsAllMatchesToSelectionAsUser() {
        MultiSelectComboBox<String> cities = new MultiSelectComboBox<>();
        cities.setItems("Berlin", "Bern", "Helsinki", "Oslo");
        cities.setValue(Set.of("Bern", "Oslo"));
        view.add(cities);
        test(cities).setFilter("osl");
        List<Boolean> fromClient = new ArrayList<>();
        List<String> filterAtCommit = new ArrayList<>();
        cities.addValueChangeListener(ev -> {
            fromClient.add(ev.isFromClient());
            filterAtCommit.add(cities.getFilter());
        });

        test(cities).selectItemsContaining("BER", "bern", "hel");

        Assertions.assertEquals(Set.of("Berlin", "Bern", "Helsinki", "Oslo"),
                test(cities).getSelected(),
                "Every match should be added once, and a selected match stays selected");
        Assertions.assertEquals(Set.of("Berlin", "Bern", "Helsinki", "Oslo"),
                cities.getSelectedItems(),
                "Selection model should follow the merged value");
        Assertions.assertEquals(List.of(true), fromClient);
        Assertions.assertEquals(List.of("hel"), filterAtCommit,
                "Value should be committed before the filter is cleared");
        Assertions.assertEquals(4, test(cities).getSuggestions().size(),
                "Filter should be cleared after selecting");
    }

    @Test
    void selectContaining_keepFilter_filterStaysAtLastText() {
        MultiSelectComboBox<String> cities = new MultiSelectComboBox<>();
        cities.setItems("Berlin", "Bern", "Helsinki", "Oslo");
        cities.setKeepFilter(true);
        view.add(cities);

        test(cities).selectItemContaining("hel");

        Assertions.assertEquals(List.of("Helsinki"),
                test(cities).getSuggestions());
        Assertions.assertEquals("hel", cities.getFilter());

        test(cities).selectItemsContaining("osl", "ber");

        Assertions.assertEquals(Set.of("Berlin", "Bern", "Helsinki", "Oslo"),
                test(cities).getSelected());
        Assertions.assertEquals(List.of("Berlin", "Bern"),
                test(cities).getSuggestions());
        Assertions.assertEquals("ber", cities.getFilter());
    }

    @Test
    void selectItemsContaining_anyTextWithoutMatch_throws() {
        view.combo.setValue(Set.of(view.items.get(1)));
        test(view.combo).setFilter("ar");

        Assertions.assertThrows(IllegalArgumentException.class,
                () -> test(view.combo).selectItemsContaining("fo", "baz"));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> test(view.combo).selectItemsContaining());
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> test(view.combo).selectItemsContaining("fo", null));

        Assertions.assertEquals(Set.of(view.items.get(1)),
                test(view.combo).getSelected());
        Assertions.assertEquals(List.of("test-bar"),
                test(view.combo).getSuggestions(),
                "Previous filter should be restored after a failed selection");
    }

    @Test
    void selectContaining_listenerDisablesComboBox_serverKeepsFilter() {
        List<Boolean> filterFromUser = new ArrayList<>();
        view.combo.getElement().addPropertyChangeListener("filter",
                ev -> filterFromUser.add(ev.isUserOriginated()));
        view.combo.addValueChangeListener(ev -> view.combo.setEnabled(false));

        test(view.combo).selectItemContaining("BA");

        Assertions.assertEquals(Set.of(view.items.get(1)),
                view.combo.getValue());
        Assertions.assertEquals("BA", view.combo.getFilter(),
                "The server ignores a filter update for a disabled component");
        view.combo.setEnabled(true);
        Assertions.assertEquals(List.of("test-bar"),
                test(view.combo).getSuggestions());

        test(view.combo).selectItemsContaining("fo");

        Assertions.assertEquals(Set.copyOf(view.items), view.combo.getValue());
        Assertions.assertEquals("fo", view.combo.getFilter(),
                "The server ignores a filter update for a disabled component");
        Assertions.assertEquals(List.of(true, true), filterFromUser,
                "Only the typed filters should reach the application");
    }

    @Test
    void selectContaining_listenerMakesComboBoxReadOnly_filterCleared() {
        List<Boolean> filterFromUser = new ArrayList<>();
        view.combo.getElement().addPropertyChangeListener("filter",
                ev -> filterFromUser.add(ev.isUserOriginated()));
        view.combo.addValueChangeListener(ev -> view.combo.setReadOnly(true));

        test(view.combo).selectItemContaining("BA");

        Assertions.assertEquals(Set.of(view.items.get(1)),
                view.combo.getValue());
        Assertions.assertEquals("", view.combo.getFilter(),
                "A read-only component still accepts the filter update");

        view.combo.setReadOnly(false);
        test(view.combo).selectItemsContaining("fo");

        Assertions.assertEquals(Set.copyOf(view.items), view.combo.getValue());
        Assertions.assertEquals("", view.combo.getFilter());
        Assertions.assertEquals(List.of(true, true, true, true),
                filterFromUser);
    }

    @Test
    void selectItemContaining_followsComponentItemFilter() {
        view.combo.setItems((item, filter) -> item.getName().startsWith(filter),
                view.items);

        Assertions.assertThrows(IllegalArgumentException.class,
                () -> test(view.combo).selectItemContaining("test-f"),
                "Label text the item filter rejects should not match");
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> test(view.combo).selectItemsContaining("test-f"),
                "Label text the item filter rejects should not match");

        test(view.combo).selectItemsContaining("fo");

        Assertions.assertEquals(Set.of(view.items.get(0)),
                test(view.combo).getSelected());
    }

    @Override
    public HasValue<?, ?> fieldUnderTest() {
        view.combo.setValue(Set.of(view.items.get(0)));
        return view.combo;
    }

    @Override
    public void clickClearButton() {
        test(view.combo).clickClearButton();
    }
}
