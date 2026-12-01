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
package com.vaadin.flow.component.html.tester;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import com.vaadin.browserless.BrowserlessTest;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.NativeDetails;
import com.vaadin.flow.component.html.Span;

class HtmlComponentTesterTest extends BrowserlessTest {

    @Test
    void getText_hiddenDescendantOrComponent_hiddenTextLeftOut() {
        Span hidden = new Span(" (hidden)");
        hidden.setVisible(false);
        NativeDetails details = new NativeDetails("Summary",
                new Div(new Span(" content"), hidden));
        details.setOpen(true);
        UI.getCurrent().add(details);

        Assertions.assertEquals("Summary content", test(details).getText());

        details.getElement().setAttribute("hidden", true);
        Assertions.assertEquals("", test(details).getText());
    }

    @Test
    void getText_closedNativeDetails_summaryTextOnly() {
        NativeDetails details = new NativeDetails("Summary",
                new Span(" content"));
        UI.getCurrent().add(details);

        Assertions.assertEquals("Summary", test(details).getText());
    }
}
