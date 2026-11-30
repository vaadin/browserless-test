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

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.vaadin.browserless.BrowserlessTest;
import com.vaadin.browserless.ClearButtonContract;
import com.vaadin.browserless.ViewPackages;
import com.vaadin.flow.component.HasValue;
import com.vaadin.flow.router.RouteConfiguration;

@ViewPackages
public class ComboBoxTesterTest extends BrowserlessTest
        implements ClearButtonContract {

    ComboBoxView view;

    @BeforeEach
    void init() {
        RouteConfiguration.forApplicationScope()
                .setAnnotatedRoute(ComboBoxView.class);
        view = navigate(ComboBoxView.class);
    }

    @Test
    void readOnlyComboBox_isNotUsable() {
        view.combo.setReadOnly(true);

        Assertions.assertFalse(test(view.combo).isUsable(),
                "Read only ComboBox shouldn't be usable");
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
                () -> test(view.combo).selectItem(null));
        Assertions.assertThrows(IllegalStateException.class,
                () -> test(view.combo).selectItemContaining("fo"));
    }

    @Test
    void getSuggestionItems_noFilter_allItemsReturned() {
        final List<ComboBoxView.Name> suggestions = test(view.combo)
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
        Assertions.assertNull(test(view.combo).getSelected());

        test(view.combo).selectItem("test-foo");

        Assertions.assertSame(view.items.get(0),
                test(view.combo).getSelected());

        test(view.combo).selectItem(null);

        Assertions.assertNull(test(view.combo).getSelected(),
                "Selecting null should clear selection");
    }

    @Test
    void selectItemContaining_selectsSingleMatchAsUser() {
        test(view.combo).setFilter("fo");
        List<Boolean> fromClient = new ArrayList<>();
        List<String> filterAtCommit = new ArrayList<>();
        view.combo.addValueChangeListener(ev -> {
            fromClient.add(ev.isFromClient());
            filterAtCommit.add(view.combo.getFilter());
        });

        test(view.combo).selectItemContaining("BA");

        Assertions.assertSame(view.items.get(1),
                test(view.combo).getSelected());
        Assertions.assertEquals(List.of(true), fromClient);
        Assertions.assertEquals(List.of("BA"), filterAtCommit,
                "Value should be committed before the filter is cleared");
        Assertions.assertEquals(List.of("test-foo", "test-bar"),
                test(view.combo).getSuggestions(),
                "Filter should be cleared after selecting");
    }

    @Test
    void selectItemContaining_listenerDisablesComboBox_serverKeepsFilter() {
        List<Boolean> filterFromUser = new ArrayList<>();
        view.combo.getElement().addPropertyChangeListener("filter",
                ev -> filterFromUser.add(ev.isUserOriginated()));
        view.combo.addValueChangeListener(ev -> view.combo.setEnabled(false));

        test(view.combo).selectItemContaining("BA");

        Assertions.assertSame(view.items.get(1), view.combo.getValue());
        Assertions.assertEquals("BA", view.combo.getFilter(),
                "The server ignores a filter update for a disabled component");
        Assertions.assertEquals(List.of(true), filterFromUser);
        view.combo.setEnabled(true);
        Assertions.assertEquals(List.of("test-bar"),
                test(view.combo).getSuggestions());
    }

    @Test
    void selectItemContaining_listenerDetachesComboBox_serverKeepsFilter() {
        view.combo.addValueChangeListener(ev -> view.remove(view.combo));

        test(view.combo).selectItemContaining("BA");

        Assertions.assertSame(view.items.get(1), view.combo.getValue());
        Assertions.assertEquals("BA", view.combo.getFilter(),
                "The server ignores a filter update for a detached component");
        view.add(view.combo);
        Assertions.assertEquals(List.of("test-bar"),
                test(view.combo).getSuggestions());
    }

    @Test
    void selectItemContaining_listenerMakesComboBoxReadOnly_filterCleared() {
        List<Boolean> filterFromUser = new ArrayList<>();
        view.combo.getElement().addPropertyChangeListener("filter",
                ev -> filterFromUser.add(ev.isUserOriginated()));
        view.combo.addValueChangeListener(ev -> view.combo.setReadOnly(true));

        test(view.combo).selectItemContaining("BA");

        Assertions.assertSame(view.items.get(1), view.combo.getValue());
        Assertions.assertEquals("", view.combo.getFilter(),
                "A read-only component still accepts the filter update");
        Assertions.assertEquals(List.of(true, true), filterFromUser);
    }

    @Test
    void selectItemContaining_noOrAmbiguousMatch_throws() {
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

        Assertions.assertNull(test(view.combo).getSelected());
        Assertions.assertEquals(List.of("test-foo"),
                test(view.combo).getSuggestions(),
                "Previous filter should be restored after a failed selection");
    }

    @Test
    void selectItemContaining_fullLabelOfSeveralMatches_throws() {
        List<ComboBoxView.Name> cities = List.of(
                new ComboBoxView.Name("berlin"), new ComboBoxView.Name("bern"),
                new ComboBoxView.Name("bernau"));
        view.combo.setItems(cities);

        Assertions.assertThrows(IllegalArgumentException.class,
                () -> test(view.combo).selectItemContaining("test-bern"),
                "A text that is one item's full label but also matches others"
                        + " should be ambiguous");
        Assertions.assertNull(test(view.combo).getSelected());
    }

    @Test
    void selectItemContaining_followsComponentItemFilter() {
        view.combo.setItems((item, filter) -> item.getName().startsWith(filter),
                view.items);

        Assertions.assertThrows(IllegalArgumentException.class,
                () -> test(view.combo).selectItemContaining("test-f"),
                "Label text the item filter rejects should not match");

        test(view.combo).selectItemContaining("fo");

        Assertions.assertSame(view.items.get(0),
                test(view.combo).getSelected());
    }

    // ComboBoxTester models unconditional emptying as selectItem(null) rather
    // than clear(), so only the clear-button contract applies.

    @Override
    public HasValue<?, ?> fieldUnderTest() {
        view.combo.setValue(view.items.get(0));
        return view.combo;
    }

    @Override
    public void clickClearButton() {
        test(view.combo).clickClearButton();
    }
}
