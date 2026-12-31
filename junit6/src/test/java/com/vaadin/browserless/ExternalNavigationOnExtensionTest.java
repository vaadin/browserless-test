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

import java.util.List;
import java.util.Map;

import com.example.multiuser.ExternalNavigationView;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.vaadin.flow.component.button.Button;

/**
 * Exercises the external navigation queries of {@link ExternalNavigationTest}
 * through the extension entry point, which is a published surface of its own.
 */
@ViewPackages(classes = ExternalNavigationView.class)
class ExternalNavigationOnExtensionTest {

    @RegisterExtension
    BrowserlessExtension ext = new BrowserlessExtension();

    @Test
    void navigations_areCapturedForTheCurrentUI() {
        ext.navigate(ExternalNavigationView.class);

        ext.test(ext.find(Button.class).withText("Go to Vaadin").single())
                .click();
        ext.test(ext.find(Button.class).withText("Open Help").single()).click();
        ext.test(ext.find(Button.class).withText("Pay").single()).click();

        Assertions.assertEquals("https://vaadin.com/",
                ext.getExternalNavigationURL());
        Assertions.assertEquals("https://help.example.com/",
                ext.getExternalNavigationURL("helpWindow"));
        Assertions.assertEquals(
                Map.of("helpWindow", List.of("https://help.example.com/"),
                        "_blank",
                        List.of("https://payment.example.com/checkout?id=123")),
                ext.getOpenedWindows());
    }
}
