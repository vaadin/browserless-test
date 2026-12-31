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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.page.Page;
import com.vaadin.flow.server.VaadinSession;
import com.vaadin.flow.server.VaadinSessionState;

/**
 * A {@link Page} which records the external navigations and recreates the UI on
 * {@link #reload()}, to simulate the browser's F5.
 * <p>
 * For internal use only. May be renamed or removed in a future release.
 * 
 * @since 25.4
 */
public final class MockPage extends Page {

    private static final Set<String> SELF_NAMES = Set.of("_self", "_parent",
            "_top", "");

    /**
     * The UI this page belongs to.
     */
    private final UI ui;
    /**
     * Creates the UI that replaces this page's UI on a reload.
     */
    private final UIFactory uiFactory;
    /**
     * The session of the UI.
     */
    private final VaadinSession session;
    /**
     * The URLs opened through this page, by window name.
     */
    private final Map<String, List<String>> navigations = new LinkedHashMap<>();

    /**
     * Creates the page of the given UI.
     *
     * @param ui
     *            the UI the page belongs to
     * @param uiFactory
     *            creates the UI that replaces this one on a reload
     * @param session
     *            the session of the UI
     */
    public MockPage(UI ui, UIFactory uiFactory, VaadinSession session) {
        super(ui);
        this.ui = ui;
        this.uiFactory = uiFactory;
        this.session = session;
    }

    /**
     * Returns the URL the page last navigated to in its own window.
     *
     * @return the URL, or null if the page has not navigated away
     */
    public String getLastExternalNavigationURL() {
        return lastOrNull(navigations.get("_self"));
    }

    /**
     * Returns the URL last opened in the given window.
     *
     * @param windowName
     *            the name of the window
     * @return the URL, or null if nothing was opened in that window
     */
    public String getExternalNavigationURL(String windowName) {
        return lastOrNull(navigations.get(normalizeWindowName(windowName)));
    }

    /**
     * Returns the URLs opened in windows other than the page's own, by window
     * name.
     *
     * @return the opened URLs, by window name
     */
    public Map<String, List<String>> getOpenedWindows() {
        Map<String, List<String>> result = new LinkedHashMap<>();
        navigations.forEach((name, urls) -> {
            if (!name.equals("_self")) {
                result.put(name, new ArrayList<>(urls));
            }
        });
        return result;
    }

    @Override
    public void open(String url, String windowName) {
        // Validates the URL before it is recorded
        super.open(url, windowName);
        record(url, windowName);
    }

    @Override
    public void openUnsafe(String url) {
        openUnsafe(url, "_blank");
    }

    @Override
    public void openUnsafe(String url, String windowName) {
        super.openUnsafe(url, windowName);
        record(url, windowName);
    }

    private void record(String url, String windowName) {
        String normalized = normalizeWindowName(windowName);
        if (normalized.equals("_blank")) {
            navigations.computeIfAbsent(normalized, k -> new ArrayList<>())
                    .add(url);
        } else {
            List<String> urls = new ArrayList<>();
            urls.add(url);
            navigations.put(normalized, urls);
        }
    }

    @Override
    public void reload() {
        UI current = UI.getCurrent();
        if (current != ui) {
            if (session.getState() != VaadinSessionState.OPEN) {
                // The session of this UI was closed, so it is the logout
                // idiom: capture the UI, close its session, then ask its page
                // to reload. Closing the session already tore this UI down and
                // rendered a fresh one for its window, which is what the
                // reload is asking for, so there is nothing left to do. Not
                // even the superclass call, which would fail: it schedules
                // JavaScript on a UI whose session is gone.
                return;
            }
            // A live UI, but not the current one. Recreating the UI runs on
            // the thread-locals of the current UI, so going on would detach
            // and recreate whichever window is current. Fail before anything
            // is changed.
            throw new IllegalStateException("Cannot reload the page of UI " + ui
                    + ", because the current UI is "
                    + (current != null ? String.valueOf(current) : "not set")
                    + ". Reloading recreates the current UI, so the "
                    + "reloaded window must be the current one. Either this "
                    + "UI belongs to another window - activate it first, "
                    + "e.g. through its BrowserlessUIContext or "
                    + "UI.access() - or an earlier reload already replaced "
                    + "it or its window was closed, in which case reload "
                    + "the current UI instead.");
        }

        // recreate the UI on reload(), to simulate browser's F5
        super.reload();
        MockVaadin.closeCurrentUI(true);
        MockVaadin.createUI(uiFactory, session);
        // Record the swap so holders of the detached UI (BrowserlessUIContext)
        // can follow the window to the new UI. This path is also taken when
        // application code calls Page.reload() itself, not only from the
        // reload() DSL.
        UI created = UI.getCurrent();
        if (created != null && created != ui) {
            MockVaadin.recordReloadReplacement(ui, created);
        }
    }

    // The browser matches the special window names ignoring case
    private static String normalizeWindowName(String windowName) {
        if (windowName == null) {
            return "_self";
        }
        String lowerCase = windowName.toLowerCase(Locale.ROOT);
        if (SELF_NAMES.contains(lowerCase)) {
            return "_self";
        }
        return lowerCase.equals("_blank") ? "_blank" : windowName;
    }

    private static String lastOrNull(List<String> list) {
        return list == null || list.isEmpty() ? null
                : list.get(list.size() - 1);
    }
}
