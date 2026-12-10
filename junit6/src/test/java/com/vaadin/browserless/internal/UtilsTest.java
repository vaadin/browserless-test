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

import com.example.base.HelloWorldView;
import org.junit.jupiter.api.Test;

import com.vaadin.flow.component.Component;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * {@code loadClass(String, Class)} in {@code Utils.kt} asks the context class
 * loader first and falls back to the class loader of the library, without
 * initializing the class.
 */
class UtilsTest {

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
        assertEquals(FailingInitializer.class.getName(),
                loadClassWithContextClassLoader(null,
                        FailingInitializer.class.getName()).getName());
    }

    @Test
    void loadClass_unknownClass_throws() {
        IllegalArgumentException e = assertThrows(
                IllegalArgumentException.class,
                () -> UtilsKt.loadClass("com.example.DoesNotExist",
                        Component.class));
        assertEquals("Could not load class com.example.DoesNotExist",
                e.getMessage());
    }

    @Test
    void loadClass_classNotOfGivenType_throws() {
        IllegalArgumentException e = assertThrows(
                IllegalArgumentException.class, () -> UtilsKt
                        .loadClass(String.class.getName(), Component.class));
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
            return UtilsKt.loadClass(className, Object.class);
        } finally {
            thread.setContextClassLoader(original);
        }
    }

    private static class FailingInitializer {
        static {
            if (Boolean.TRUE) {
                throw new IllegalStateException("Initialization failed");
            }
        }
    }
}
