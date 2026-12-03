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

import java.util.ArrayList;
import java.util.List;

import com.example.clipboard.CopyView;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.clipboard.Clipboard;
import com.vaadin.flow.component.clipboard.ClipboardContent;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.textfield.TextField;

@ViewPackages(classes = CopyView.class)
class SimulatedClipboardTest extends BrowserlessTest {

    @Test
    void click_copiesText() {
        navigate(CopyView.class);
        Button copy = $(Button.class).single();
        Assertions.assertNull(SimulatedClipboard.get().getText());

        test(copy).middleClick();
        Assertions.assertNull(SimulatedClipboard.get().getText(),
                "Only a primary button click fires the click event");

        test(copy).click();
        Assertions.assertEquals("Hello", SimulatedClipboard.get().getText());
        Assertions.assertNull(SimulatedClipboard.get().getHtml());
    }

    @Test
    void copy_replacesWholeContent() {
        Button copyText = new Button("Text");
        Clipboard.onClick(copyText).writeText("Hello");
        Button copyHtml = new Button("Html");
        Clipboard.onClick(copyHtml).writeHtml("<b>Hi</b>");
        add(copyText, copyHtml);

        test(copyText).click();
        test(copyHtml).click();

        Assertions.assertNull(SimulatedClipboard.get().getText());
        Assertions.assertEquals("<b>Hi</b>",
                SimulatedClipboard.get().getHtml());
    }

    @Test
    void copyOutcome_reportedAfterServerClick() {
        List<String> events = new ArrayList<>();
        Button copy = new Button("Copy",
                event -> events.add("click " + event.isFromClient()));
        Clipboard.onClick(copy).writeText("Hello",
                copied -> events.add("copied " + copied),
                error -> events.add("error " + error));
        add(copy);

        test(copy).click();

        Assertions.assertEquals(List.of("click true", "copied Hello"), events);
    }

    @ParameterizedTest
    @ValueSource(strings = { "disable", "hide", "detach" })
    void clickDisablesHidesOrDetachesButton_outcomeDropped(String change) {
        List<String> events = new ArrayList<>();
        Button copy = new Button("Copy");
        copy.addClickListener(event -> {
            events.add("click");
            switch (change) {
            case "disable" -> copy.setEnabled(false);
            case "hide" -> copy.setVisible(false);
            default -> copy.removeFromParent();
            }
        });
        Clipboard.onClick(copy).writeText("Hello",
                copied -> events.add("copied " + copied),
                error -> events.add("error " + error));
        add(copy);

        test(copy).click();

        Assertions.assertEquals(List.of("click"), events);
        Assertions.assertEquals("Hello", SimulatedClipboard.get().getText());
    }

    @Test
    void reattachedButton_stillCopies() {
        List<String> copies = new ArrayList<>();
        Button copy = new Button("Copy");
        Clipboard.onClick(copy).writeText("Hello", copies::add,
                error -> Assertions.fail(error.toString()));
        Div container = new Div(copy);
        add(container);
        test(copy).click();

        container.remove(copy);
        roundTrip();
        container.add(copy);
        test(copy).click();

        Assertions.assertEquals(List.of("Hello", "Hello"), copies);
    }

    @Test
    void click_copiesFieldValue() {
        TextField source = new TextField();
        Button copy = new Button("Copy");
        Clipboard.onClick(copy).writeText(source);
        add(source, copy);

        test(source).setValue("Typed");
        test(copy).click();

        Assertions.assertEquals("Typed", SimulatedClipboard.get().getText());
    }

    @Test
    void writeNotAllowed_errorReportedAndClipboardKept() {
        Button before = new Button("Before");
        Clipboard.onClick(before).writeText("Before");
        List<String> events = new ArrayList<>();
        Button copy = new Button("Copy");
        Clipboard.onClick(copy).writeText("Hello",
                copied -> events.add("copied " + copied),
                error -> events.add(error.name()));
        add(before, copy);
        test(before).click();

        SimulatedClipboard.get().setWriteAllowed(false);
        test(copy).click();
        Assertions.assertEquals(List.of("NotAllowedError"), events);
        Assertions.assertEquals("Before", SimulatedClipboard.get().getText());

        SimulatedClipboard.get().setWriteAllowed(true);
        test(copy).click();
        Assertions.assertEquals(List.of("NotAllowedError", "copied Hello"),
                events);
        Assertions.assertEquals("Hello", SimulatedClipboard.get().getText());
    }

    @Test
    void imageCopy_isIgnoredWithoutWritingText() {
        Image image = new Image("logo.png", "Logo");
        List<Boolean> clicks = new ArrayList<>();
        Button copy = new Button("Copy",
                event -> clicks.add(event.isFromClient()));
        Clipboard.onClick(copy)
                .write(ClipboardContent.create().text("Hello").image(image));
        add(image, copy);

        test(copy).click();

        Assertions.assertNull(SimulatedClipboard.get().getText());
        Assertions.assertEquals(List.of(true), clicks);
    }

    @Test
    void readOnClick_isIgnoredAndClickStillReachesServer() {
        List<Boolean> clicks = new ArrayList<>();
        List<String> read = new ArrayList<>();
        Button paste = new Button("Paste",
                event -> clicks.add(event.isFromClient()));
        Clipboard.onClick(paste).readText(read::add,
                error -> Assertions.fail("Unexpected error " + error));
        add(paste);

        test(paste).click();

        Assertions.assertEquals(List.of(true), clicks);
        Assertions.assertEquals(List.of(), read);
    }

    private static void add(Component... components) {
        UI.getCurrent().add(components);
    }
}
