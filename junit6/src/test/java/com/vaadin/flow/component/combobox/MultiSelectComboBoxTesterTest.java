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

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.vaadin.browserless.BrowserlessTest;
import com.vaadin.browserless.ClearButtonContract;
import com.vaadin.browserless.ViewPackages;
import com.vaadin.flow.component.HasValue;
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

        test(view.combo).selectItem("test-foo", "test-bar");

        Assertions.assertTrue(
                test(view.combo).getSelected().contains(view.items.get(0)));
        Assertions.assertTrue(
                test(view.combo).getSelected().contains(view.items.get(1)));

        test(view.combo).selectItem(null);

        Assertions.assertTrue(test(view.combo).getSelected().isEmpty(),
                "Selecting null should clear selection");
    }

    @Test
    void selectItem_valueChangesLookLikeUserInteraction() {
        List<Boolean> fromClient = new ArrayList<>();
        view.combo.addValueChangeListener(
                ev -> fromClient.add(ev.isFromClient()));

        test(view.combo).selectItem("test-foo");
        test(view.combo).selectItem("test-bar");
        test(view.combo).selectItem(null);

        Assertions.assertEquals(3, fromClient.size(),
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

    // As with ComboBox, emptying without a clear button is selectItem(null).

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
