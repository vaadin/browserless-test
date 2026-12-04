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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.vaadin.flow.component.Text;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.NativeDetails;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.dom.DomEvent;
import com.vaadin.flow.dom.Element;
import com.vaadin.flow.internal.JacksonUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ElementUtilsTest {

    @BeforeEach
    void setUp() {
        MockVaadin.setup();
    }

    @AfterEach
    void tearDown() {
        MockVaadin.tearDown();
    }

    @Test
    void getTextIncludingInnerHtml_nestedElementsAndInnerHtml_concatenatesAllText() {
        assertEquals("foo", ElementUtils
                .getTextIncludingInnerHtml(new Span("foo").getElement()));

        Div div = new Div();
        div.add(new Span("foo"), new Text("bar"), new Paragraph("baz"));
        assertEquals("foobarbaz",
                ElementUtils.getTextIncludingInnerHtml(div.getElement()));

        Element raw = new Element("div");
        raw.setProperty("innerHTML", "foo");
        assertEquals("foo", ElementUtils.getTextIncludingInnerHtml(raw));
    }

    @Test
    void getVisibleText_hiddenDescendants_leavesOutTheirText() {
        Span invisible = new Span(new Span("(away)"));
        invisible.setVisible(false);
        Span hiddenAttribute = new Span("[attr]");
        hiddenAttribute.getElement().setAttribute("hidden", true);
        Span displayNone = new Span("[none]");
        displayNone.getElement().setAttribute("style",
                "display: none !important");
        Span displayRestored = new Span("+");
        displayRestored.getElement().setAttribute("style",
                "display: none; display: inline");
        Div div = new Div(new Span("Ada"), invisible, hiddenAttribute,
                displayNone, displayRestored);

        assertEquals("Ada+", ElementUtils.getVisibleText(div.getElement()));
    }

    @Test
    void getVisibleText_innerHtml_leavesOutHiddenElements() {
        Element element = new Element("div");
        element.setProperty("innerHTML", "<b>Ada</b><b hidden>[attr]</b>"
                + "<i style='color: red; DISPLAY: None'><b>[none]</b></i>"
                + "<i style='display: none; display: block'>+</i>"
                + "<i style='display: block; display: none'>[last]</i>");

        assertEquals("Ada+", ElementUtils.getVisibleText(element));
    }

    @Test
    void getVisibleText_closedDetails_showsOnlyFirstSummary() {
        Span hiddenInSummary = new Span("[attr]");
        hiddenInSummary.getElement().setAttribute("hidden", true);
        NativeDetails details = new NativeDetails(
                new Span(new Span("Summary"), hiddenInSummary),
                new Span(" content"));
        assertEquals("Summary",
                ElementUtils.getVisibleText(details.getElement()));

        details.getSummary().setVisible(false);
        assertEquals("", ElementUtils.getVisibleText(details.getElement()));

        details.setOpen(true);
        assertEquals(" content",
                ElementUtils.getVisibleText(details.getElement()));

        Element element = new Element("div");
        element.setProperty("innerHTML",
                "<details>Ada<summary>A</summary><summary>[second]</summary>[closed]</details>"
                        + "<details open><summary>B</summary>+</details>");
        assertEquals("AB+", ElementUtils.getVisibleText(element));

        Element closed = new Element("details");
        closed.setProperty("innerHTML",
                "<summary hidden>A</summary><summary>[second]</summary>[closed]");
        assertEquals("", ElementUtils.getVisibleText(closed));

        Element opened = new Element("details");
        opened.setAttribute("open", true);
        opened.appendChild(new Element("summary").setText("A"),
                Element.createText("+"));
        assertEquals("A+", ElementUtils.getVisibleText(opened));
    }

    @Test
    void getVisibleText_hiddenElementItself_returnsItsText() {
        Span span = new Span("Ada");
        span.setVisible(false);

        assertEquals("Ada", ElementUtils.getVisibleText(span.getElement()));
    }

    @Test
    void isDisplayed_hiddenElements_false() {
        Span invisible = new Span();
        invisible.setVisible(false);
        Span hiddenAttribute = new Span();
        hiddenAttribute.getElement().setAttribute("hidden", true);
        Span displayNone = new Span();
        displayNone.getStyle().set("display", "none");

        assertTrue(ElementUtils.isDisplayed(new Span().getElement()));
        assertTrue(ElementUtils.isDisplayed(new Text("Ada").getElement()));
        assertFalse(ElementUtils.isDisplayed(invisible.getElement()));
        assertFalse(ElementUtils.isDisplayed(hiddenAttribute.getElement()));
        assertFalse(ElementUtils.isDisplayed(displayNone.getElement()));
    }

    @Test
    void fireDomEvent_plainElement_doesNotThrow() {
        Element element = new Div().getElement();
        ElementUtils._fireDomEvent(element, new DomEvent(element, "click",
                JacksonUtils.createObjectNode()));
    }
}
