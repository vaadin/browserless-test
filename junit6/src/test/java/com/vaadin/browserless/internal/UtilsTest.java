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

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.vaadin.browserless.mocks.MockHttpEnvironment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link Utils#isBlank(CharSequence)} and {@link Utils#trim(String)} follow
 * Kotlin's whitespace rules, which, unlike {@link String#isBlank()} and
 * {@link String#strip()}, also treat a non-breaking space as whitespace.
 */
class UtilsTest {

    private static final String NBSP = String.valueOf((char) 0xA0);

    @Test
    void isBlank_nonBreakingSpace_isBlank() {
        // the JDK doesn't see it as whitespace, which is the case under test
        assertFalse(Character.isWhitespace(NBSP.charAt(0)));
        assertTrue(Utils.isBlank(NBSP));
        assertTrue(Utils.isBlank(" " + NBSP + "\t"));
        assertTrue(Utils.isBlank(null));
        assertFalse(Utils.isBlank(NBSP + "a"));
    }

    @Test
    void trim_nonBreakingSpace_isRemoved() {
        assertEquals("a b", Utils.trim(NBSP + " a b\t" + NBSP));
        assertEquals("", Utils.trim(NBSP));
    }

    @ParameterizedTest
    @CsvSource({ "docs, docs", "/docs, docs", "'docs?a=b', 'docs?a=b'",
            "'docs?next=https://vaadin.com', 'docs?next=https://vaadin.com'",
            "docs/a:b, docs/a:b", "http://localhost:8080/docs, docs",
            "//localhost:8080/docs, docs", "https://vaadin.com/docs,",
            "//vaadin.com/docs,", "http://localhost:9090/docs,",
            "https://localhost:8080/docs,", "http://localhost/docs,",
            "mailto:info@vaadin.com,", "'docs?a=b#top', 'docs?a=b#top'",
            "'#top', '#top'", "'/#top', ''", "'http://localhost:8080/#top', ''",
            "'docs?a=b c', 'docs?a=b c'", "'http://localhost:8080/a b'," })
    void toApplicationLocation_resolvesAgainstApplicationOrigin(String url,
            String expectedLocation) {
        MockVaadin.setup();
        try {
            assertEquals(Optional.ofNullable(expectedLocation),
                    Utils.toApplicationLocation(url));
        } finally {
            MockVaadin.tearDown();
        }
    }

    @Test
    void toApplicationLocation_followsConfiguredServerPort() {
        MockHttpEnvironment.setServerPort(9090);
        MockVaadin.setup();
        try {
            assertEquals(Optional.of("docs"),
                    Utils.toApplicationLocation("http://127.0.0.1:9090/docs"));
            assertEquals(Optional.of("docs"),
                    Utils.toApplicationLocation("http://localhost:8080/docs"));
            assertEquals(Optional.empty(),
                    Utils.toApplicationLocation("http://localhost:9090/docs"));
        } finally {
            MockVaadin.tearDown();
            MockHttpEnvironment.setServerPort(8080);
        }
    }
}
