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

import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import com.example.base.HelloWorldView;
import com.example.initfailure.InitFailureTester;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.vaadin.browserless.mocks.MockHttpEnvironment;
import com.vaadin.flow.component.Component;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link Utils#isBlank(CharSequence)} and {@link Utils#trim(String)} follow
 * Kotlin's whitespace rules, which, unlike {@link String#isBlank()} and
 * {@link String#strip()}, also treat a non-breaking space as whitespace.
 * {@link Utils#loadClass(String, Class)} asks the context class loader first
 * and falls back to the class loader of {@link Utils}, without initializing the
 * class.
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
            "'#top', ''", "'/#top', ''", "'http://localhost:8080/#top', ''",
            "'docs?a=b c', 'docs?a=b%20c'",
            "'http://localhost:8080/a b', 'a%20b'",
            "'docs?a=100%', 'docs?a=100%'", "'http://[bad/docs',",
            "../docs, docs", "/a/./../../docs, docs",
            "http://localhost:8080/../docs, docs", "a//b/%2E%2e/docs, a/docs",
            "a//../b, a/b", "'docs/a/..', 'docs/'",
            "'http://localhost:8080/a//b/.', 'a/b/'", "'docs\\a', docs/a",
            "'\\\\vaadin.com/docs',", "'docs?a=\\b', 'docs?a=%5Cb'",
            "'http://localhost:8080/docs\\a', docs/a",
            "'docs#a\\b', 'docs#a%5Cb'",
            "'http://localhost:8080/docs?a=100%', 'docs?a=100%'",
            "'/x/../docs/100%?a=%#%', 'docs/100%?a=%#%'",
            "'http://[bad\\docs?a=%',", "'docs\\a b[?a=%', 'docs/a%20b[?a=%'",
            "'../docs/a[1]', 'docs/a[1]'",
            "'http://localhost:8080/x/../a[1]?b=[]#[c]', 'a[1]?b=[]#[c]'",
            "'//localhost:8080/a[1]', 'a[1]'", "'docs#a#b', 'docs#a#b'",
            "' docs\t/a\n', 'docs/a'" })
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

    @Test
    void loadClass_contextClassLoaderSeesClass_usesIt() throws Exception {
        // A loader that sees the whole test classpath without delegating to
        // the class loader of Utils, so it defines its own copy
        String[] classpath = System.getProperty("java.class.path")
                .split(File.pathSeparator);
        URL[] urls = new URL[classpath.length];
        for (int i = 0; i < classpath.length; i++) {
            urls[i] = Path.of(classpath[i]).toUri().toURL();
        }
        try (URLClassLoader isolated = new URLClassLoader(urls,
                ClassLoader.getPlatformClassLoader())) {
            Class<?> loaded = loadClassWithContextClassLoader(isolated,
                    HelloWorldView.class.getName());
            assertSame(isolated, loaded.getClassLoader());
            assertNotSame(HelloWorldView.class, loaded);
        }
    }

    @Test
    void loadClass_contextClassLoaderMissingOrCannotSeeClass_fallsBackToOwnClassLoader()
            throws Exception {
        assertEquals(HelloWorldView.class, loadClassWithContextClassLoader(null,
                HelloWorldView.class.getName()));
        try (URLClassLoader empty = new URLClassLoader(new URL[0], null)) {
            assertEquals(HelloWorldView.class, loadClassWithContextClassLoader(
                    empty, HelloWorldView.class.getName()));
        }
    }

    @Test
    void loadClass_fallbackToOwnClassLoader_doesNotInitializeClass() {
        // InitFailureTester's static initializer throws
        assertEquals(InitFailureTester.class.getName(),
                loadClassWithContextClassLoader(null,
                        InitFailureTester.class.getName()).getName());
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

    @Test
    void loadClass_contextClassLoaderFailsToLink_keepsTheLinkageError() {
        NoClassDefFoundError linkageError = new NoClassDefFoundError(
                "com/example/Missing");
        ClassLoader failing = new ClassLoader(null) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) {
                throw linkageError;
            }
        };
        IllegalArgumentException e = assertThrows(
                IllegalArgumentException.class,
                () -> loadClassWithContextClassLoader(failing,
                        "com.example.DoesNotExist"));
        assertEquals("Could not load class com.example.DoesNotExist",
                e.getMessage());
        assertInstanceOf(ClassNotFoundException.class, e.getCause());
        assertEquals(List.of(linkageError), List.of(e.getSuppressed()));
        // a class the fallback can load is still loaded
        assertEquals(HelloWorldView.class, loadClassWithContextClassLoader(
                failing, HelloWorldView.class.getName()));
    }

    private static Class<?> loadClassWithContextClassLoader(
            ClassLoader contextClassLoader, String className) {
        Thread thread = Thread.currentThread();
        ClassLoader original = thread.getContextClassLoader();
        thread.setContextClassLoader(contextClassLoader);
        try {
            return Utils.loadClass(className, Object.class);
        } finally {
            thread.setContextClassLoader(original);
        }
    }
}
