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

import java.net.URL;
import java.net.URLClassLoader;

import com.example.base.HelloWorldView;
import org.junit.jupiter.api.Test;

import com.vaadin.flow.component.Component;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link Utils#isBlank(CharSequence)} and {@link Utils#trim(String)} follow
 * Kotlin's whitespace rules, which, unlike {@link String#isBlank()} and
 * {@link String#strip()}, also treat a non-breaking space as whitespace.
 * {@link Utils#loadClass(String, Class)} falls back to the class loader of
 * {@link Utils} when the context class loader cannot load the class.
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

    @Test
    void loadClass_noContextClassLoader_fallsBackToOwnClassLoader() {
        assertEquals(HelloWorldView.class,
                loadClassWithContextClassLoader(null));
    }

    @Test
    void loadClass_contextClassLoaderCannotSeeClass_fallsBackToOwnClassLoader()
            throws Exception {
        try (URLClassLoader empty = new URLClassLoader(new URL[0], null)) {
            assertEquals(HelloWorldView.class,
                    loadClassWithContextClassLoader(empty));
        }
    }

    @Test
    void loadClass_unknownClass_throws() {
        IllegalArgumentException e = assertThrows(
                IllegalArgumentException.class,
                () -> Utils.loadClass("com.example.DoesNotExist",
                        Component.class));
        assertEquals("Could not load class com.example.DoesNotExist",
                e.getMessage());
    }

    @Test
    void loadClass_classNotOfGivenType_throws() {
        IllegalArgumentException e = assertThrows(
                IllegalArgumentException.class,
                () -> Utils.loadClass(String.class.getName(), Component.class));
        assertEquals("Class java.lang.String is not assignable to "
                + Component.class.getName(), e.getMessage());
    }

    private static Class<? extends Component> loadClassWithContextClassLoader(
            ClassLoader contextClassLoader) {
        Thread thread = Thread.currentThread();
        ClassLoader original = thread.getContextClassLoader();
        thread.setContextClassLoader(contextClassLoader);
        try {
            return Utils.loadClass(HelloWorldView.class.getName(),
                    Component.class);
        } finally {
            thread.setContextClassLoader(original);
        }
    }
}
