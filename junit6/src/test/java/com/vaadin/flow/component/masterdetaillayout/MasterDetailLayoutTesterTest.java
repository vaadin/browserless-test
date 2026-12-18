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
package com.vaadin.flow.component.masterdetaillayout;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.vaadin.browserless.BrowserlessTest;
import com.vaadin.browserless.ViewPackages;
import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.ComponentEvent;
import com.vaadin.flow.component.ComponentEventListener;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.RouteConfiguration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ViewPackages
class MasterDetailLayoutTesterTest extends BrowserlessTest {

    MasterDetailLayoutView view;

    @BeforeEach
    void init() {
        RouteConfiguration.forApplicationScope()
                .setAnnotatedRoute(MasterDetailLayoutView.class);
        view = navigate(MasterDetailLayoutView.class);
    }

    @Test
    void getMaster_returnsMasterComponent() {
        assertSame(view.master, test(view.layout).getMaster(),
                "Master accessor should return the component in the master area");
    }

    @Test
    void getMaster_layoutHidden_throws() {
        view.layout.setVisible(false);
        assertThrows(IllegalStateException.class, test(view.layout)::getMaster);
    }

    @Test
    void getDetail_noDetailSet_returnsNull() {
        assertNull(test(view.layout).getDetail(),
                "Detail accessor should return null when no detail is set");
    }

    @Test
    void getDetail_detailSet_returnsDetail() {
        view.layout.setDetail(view.detail);

        assertSame(view.detail, test(view.layout).getDetail(),
                "Detail accessor should return the component in the detail area");
    }

    @Test
    void getDetail_detailCleared_returnsNull() {
        view.layout.setDetail(view.detail);
        view.layout.setDetail(null);

        assertNull(test(view.layout).getDetail(),
                "Detail accessor should return null after detail is cleared");
    }

    @Test
    void getDetail_layoutHidden_throws() {
        view.layout.setVisible(false);
        assertThrows(IllegalStateException.class, test(view.layout)::getDetail);
    }

    @Test
    void getDetailPlaceholder_noDetailSet_returnsPlaceholder() {
        assertSame(view.placeholder, test(view.layout).getDetailPlaceholder(),
                "Placeholder accessor should return the placeholder when no detail is set");
    }

    @Test
    void getDetailPlaceholder_noPlaceholderSet_returnsNull() {
        view.layout.setDetailPlaceholder(null);

        assertNull(test(view.layout).getDetailPlaceholder(),
                "Placeholder accessor should return null when no placeholder is set");
    }

    @Test
    void getDetailPlaceholder_detailSet_throws() {
        view.layout.setDetail(view.detail);

        assertThrows(IllegalStateException.class,
                test(view.layout)::getDetailPlaceholder,
                "Placeholder is hidden while detail content is shown");
    }

    @Test
    void getDetailPlaceholder_layoutHidden_throws() {
        view.layout.setVisible(false);
        assertThrows(IllegalStateException.class,
                test(view.layout)::getDetailPlaceholder);
    }

    @Test
    void isDetailPlaceholderVisible_noDetailSet_true() {
        assertTrue(test(view.layout).isDetailPlaceholderVisible(),
                "Placeholder should be visible when set and no detail is shown");
    }

    @Test
    void isDetailPlaceholderVisible_detailSet_false() {
        view.layout.setDetail(view.detail);

        assertFalse(test(view.layout).isDetailPlaceholderVisible(),
                "Placeholder should be hidden while detail content is shown");
    }

    @Test
    void isDetailPlaceholderVisible_detailCleared_trueAgain() {
        view.layout.setDetail(view.detail);
        view.layout.setDetail(null);

        assertTrue(test(view.layout).isDetailPlaceholderVisible(),
                "Placeholder should be visible again after detail is cleared");
    }

    @Test
    void isDetailPlaceholderVisible_noPlaceholderSet_false() {
        view.layout.setDetailPlaceholder(null);

        assertFalse(test(view.layout).isDetailPlaceholderVisible(),
                "Placeholder cannot be visible when none is set");
    }

    @Test
    void isDetailPlaceholderVisible_layoutHidden_throws() {
        view.layout.setVisible(false);
        assertThrows(IllegalStateException.class,
                test(view.layout)::isDetailPlaceholderVisible);
    }

    @Test
    void pressEscapeOnDetail_detailSet_firesClientEvent() {
        List<ComponentEvent<?>> events = new ArrayList<>();
        view.layout.addDetailEscapePressListener(events::add);
        view.layout.setDetail(view.detail);

        test(view.layout).pressEscapeOnDetail();

        assertEquals(1, events.size(), "One escape press event expected");
        assertTrue(events.get(0).isFromClient(),
                "Escape press should be reported as a user action");
        assertSame(view.detail, test(view.layout).getDetail(),
                "Closing the detail is left to the application");
    }

    @Test
    void clickBackdrop_detailSet_firesClientEvent() {
        List<ComponentEvent<?>> events = new ArrayList<>();
        view.layout.addBackdropClickListener(events::add);
        List<ComponentEvent<?>> clicks = new ArrayList<>();
        ComponentUtil.addListener(view.layout, ClickEvent.class,
                (ComponentEventListener) clicks::add);
        view.layout.setForceOverlay(true);
        view.layout.setDetail(view.detail);

        test(view.layout).clickBackdrop();

        assertEquals(1, events.size(), "One backdrop click event expected");
        assertTrue(events.get(0).isFromClient(),
                "Backdrop click should be reported as a user action");
        // The backdrop is inside the layout, so the click reaches it too
        assertEquals(1, clicks.size(), "One click on the layout expected");
        assertSame(view.detail, test(view.layout).getDetail(),
                "Closing the detail is left to the application");
    }

    @Test
    void dismissDetail_listenerFocusesMaster_focusMovesWithinAction() {
        // A typical listener closes the detail and returns focus to the master
        TextField search = new TextField();
        TextField filter = new TextField();
        view.layout.setMaster(new Div(search, filter));
        List<String> focused = new ArrayList<>();
        search.addFocusListener(e -> focused.add("search"));
        filter.addFocusListener(e -> focused.add("filter"));
        view.layout.addDetailEscapePressListener(e -> {
            view.layout.setDetail(null);
            search.focus();
        });
        view.layout.addBackdropClickListener(e -> {
            view.layout.setDetail(null);
            filter.focus();
        });

        view.layout.setDetail(view.detail);
        test(view.layout).pressEscapeOnDetail();
        assertEquals(List.of("search"), focused,
                "Focus requested by the escape listener should move before the action returns");

        view.layout.setDetail(view.detail);
        test(view.layout).clickBackdrop();
        assertEquals(List.of("search", "filter"), focused,
                "Focus requested by the backdrop listener should move before the action returns");
    }

    @ParameterizedTest(name = "readOnly={0}")
    @ValueSource(booleans = { false, true })
    void dismissDetail_fieldInDetailFocused_onlyBackdropClickBlurs(
            boolean readOnly) {
        TextField name = new TextField();
        // A read-only field can still take focus, so it is blurred too
        name.setReadOnly(readOnly);
        List<String> events = new ArrayList<>();
        name.addBlurListener(e -> events.add("blur"));
        view.layout.addDetailEscapePressListener(e -> events.add("escape"));
        view.layout.addBackdropClickListener(e -> events.add("backdrop-click"));
        view.layout.setDetail(name);
        test(name).focus();

        test(view.layout).pressEscapeOnDetail();

        assertEquals(List.of("escape"), events,
                "Pressing Escape should not blur the focused detail field");
        assertTrue(test(name).isFocused(),
                "The detail field should keep focus after pressing Escape");

        test(view.layout).clickBackdrop();

        assertEquals(List.of("escape", "blur", "backdrop-click"), events,
                "The click should blur the detail field before it is handled");
        assertFalse(test(name).isFocused(),
                "Nothing should be focused after clicking the backdrop");
    }

    @Test
    void clickBackdrop_focusedFieldBehindModal_firesClientEvent() {
        TextField name = new TextField();
        List<String> events = new ArrayList<>();
        name.addBlurListener(e -> events.add("blur"));
        view.layout.setDetail(name);
        test(name).focus();
        // The focused field becomes inert, so its blur is not delivered
        MasterDetailLayout layout = new MasterDetailLayout();
        layout.setDetail(new Div());
        UI.getCurrent().addModal(new Div(layout));
        layout.addBackdropClickListener(e -> events.add("backdrop-click"));

        test(layout).clickBackdrop();

        assertEquals(List.of("backdrop-click"), events,
                "The field gets no blur, but the click is still handled");
    }

    @Test
    void dismissDetail_noDetailSet_throws() {
        List<ComponentEvent<?>> events = new ArrayList<>();
        view.layout.addDetailEscapePressListener(events::add);
        view.layout.addBackdropClickListener(events::add);

        assertThrows(IllegalStateException.class,
                test(view.layout)::pressEscapeOnDetail);
        assertThrows(IllegalStateException.class,
                test(view.layout)::clickBackdrop);
        assertTrue(events.isEmpty(), "No event should reach the application");
    }

    @Test
    void dismissDetail_layoutNotUsable_throws() {
        List<ComponentEvent<?>> events = new ArrayList<>();
        view.layout.addDetailEscapePressListener(events::add);
        view.layout.addBackdropClickListener(events::add);
        view.layout.setDetail(view.detail);
        view.layout.setVisible(false);

        assertThrows(IllegalStateException.class,
                test(view.layout)::pressEscapeOnDetail);
        assertThrows(IllegalStateException.class,
                test(view.layout)::clickBackdrop);
        assertTrue(events.isEmpty(), "No event should reach the application");
    }
}
