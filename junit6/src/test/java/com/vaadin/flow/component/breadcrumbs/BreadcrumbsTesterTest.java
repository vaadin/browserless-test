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
package com.vaadin.flow.component.breadcrumbs;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.vaadin.browserless.BrowserlessTest;
import com.vaadin.browserless.SimulatedClipboard;
import com.vaadin.browserless.ViewPackages;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.clipboard.Clipboard;
import com.vaadin.flow.router.RouteConfiguration;

@ViewPackages
class BreadcrumbsTesterTest extends BrowserlessTest {

    BreadcrumbsView view;

    @BeforeEach
    void init() {
        RouteConfiguration routeConfiguration = RouteConfiguration
                .forApplicationScope();
        routeConfiguration.setAnnotatedRoute(BreadcrumbsView.class);
        routeConfiguration.setAnnotatedRoute(TargetView.class);
        view = navigate(BreadcrumbsView.class);
    }

    @Test
    void getItemTexts_returnsTrailLabels() {
        Assertions.assertEquals(List.of("Home", "Docs", "Current"),
                test(view.breadcrumbs).getItemTexts());
    }

    @Test
    void clickItem_byLabel_navigatesToItemPath() {
        test(view.breadcrumbs).clickItem("Home");
        Assertions.assertEquals("breadcrumbs-target", currentPath());
    }

    @Test
    void clickItem_byIndex_navigatesToItemPath() {
        test(view.breadcrumbs).clickItem(1);
        Assertions.assertEquals("breadcrumbs-target", currentPath());
    }

    @Test
    void clickItem_clickListener_runsBeforeNavigation() {
        List<String> pathsSeenByListener = new ArrayList<>();
        view.breadcrumbs.getChildren().findFirst().orElseThrow().getElement()
                .addEventListener("click",
                        event -> pathsSeenByListener.add(currentPath()));

        test(view.breadcrumbs).clickItem("Home");

        Assertions.assertEquals(List.of("breadcrumbs"), pathsSeenByListener);
        Assertions.assertEquals("breadcrumbs-target", currentPath());
    }

    @Test
    void clickItem_runsCopyTriggerAndNavigates() {
        Clipboard.onClick(
                view.breadcrumbs.getChildren().findFirst().orElseThrow())
                .writeText("Hello");

        test(view.breadcrumbs).clickItem("Home");

        Assertions.assertEquals("Hello", SimulatedClipboard.get().getText());
        Assertions.assertEquals("breadcrumbs-target", currentPath());
    }

    @Test
    void clickItem_percentNotStartingEscape_throws() {
        view.breadcrumbs
                .add(new BreadcrumbsItem("Link", "breadcrumbs-target?q=100%"));

        // As the server, which fails to decode the location the browser sends
        IllegalArgumentException exception = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> test(view.breadcrumbs).clickItem("Link"));

        Assertions.assertTrue(exception.getMessage().contains("escape"),
                exception.getMessage());
        Assertions.assertEquals("breadcrumbs", currentPath());
    }

    @ParameterizedTest
    @CsvSource({ "breadcrumbs-target,false", "https://vaadin.com,false",
            "breadcrumbs-target,true" })
    void clickItem_preventDefault_listenerRunsAndLinkNotFollowed(String path,
            boolean onBreadcrumbs) {
        BreadcrumbsItem item = new BreadcrumbsItem("Link", path);
        AtomicInteger clicks = new AtomicInteger();
        (onBreadcrumbs ? view.breadcrumbs : item).getElement()
                .addEventListener("click", event -> clicks.incrementAndGet())
                .preventDefault();
        view.breadcrumbs.add(item);

        test(view.breadcrumbs).clickItem("Link");

        Assertions.assertEquals(1, clicks.get());
        Assertions.assertEquals("breadcrumbs", currentPath());
        Assertions.assertNull(getExternalNavigationURL());
    }

    @ParameterizedTest
    @ValueSource(strings = { "disable", "hide", "remove", "path" })
    void clickItem_listenerChangesItem_followsLinkAsClicked(String change) {
        BreadcrumbsItem item = new BreadcrumbsItem("Link",
                "breadcrumbs-target");
        item.getElement().addEventListener("click", event -> {
            switch (change) {
            case "disable" -> item.setEnabled(false);
            case "hide" -> item.setVisible(false);
            case "remove" -> item.removeFromParent();
            case "path" -> item.setPath("https://vaadin.com");
            default -> throw new IllegalArgumentException(change);
            }
        });
        view.breadcrumbs.add(item);

        test(view.breadcrumbs).clickItem("Link");

        Assertions.assertEquals("breadcrumbs-target", currentPath());
        Assertions.assertNull(getExternalNavigationURL());
    }

    @Test
    void clickItem_absoluteUrl_navigatesOutsideRouter() {
        view.breadcrumbs.add(new BreadcrumbsItem("Docs site",
                "https://vaadin.com/breadcrumbs-target"));

        test(view.breadcrumbs).clickItem("Docs site");

        Assertions.assertEquals("breadcrumbs", currentPath());
        Assertions.assertEquals("https://vaadin.com/breadcrumbs-target",
                getExternalNavigationURL());
    }

    @Test
    void clickItem_absoluteUrlOfApplication_navigatesThroughRouter() {
        view.breadcrumbs.add(new BreadcrumbsItem("Target",
                "http://localhost:8080/breadcrumbs-target"));

        test(view.breadcrumbs).clickItem("Target");

        Assertions.assertEquals("breadcrumbs-target", currentPath());
        Assertions.assertNull(getExternalNavigationURL());
    }

    @Test
    void getItemPaths_returnsResolvedHrefs() {
        Assertions.assertEquals(
                Arrays.asList("breadcrumbs-target", "breadcrumbs-target", null),
                test(view.breadcrumbs).getItemPaths());
    }

    @Test
    void getItemPaths_skipsHiddenItems() {
        hideItem("Docs");
        Assertions.assertEquals(Arrays.asList("breadcrumbs-target", null),
                test(view.breadcrumbs).getItemPaths());
    }

    @Test
    void getItemTexts_skipsHiddenItems() {
        hideItem("Docs");
        Assertions.assertEquals(List.of("Home", "Current"),
                test(view.breadcrumbs).getItemTexts());
    }

    @Test
    void clickItem_byIndex_skipsHiddenItems() {
        hideItem("Home");
        test(view.breadcrumbs).clickItem(0);
        Assertions.assertEquals("breadcrumbs-target", currentPath());
    }

    @Test
    void clickItem_currentItemWithoutPath_firesClickWithoutNavigation() {
        AtomicInteger clicks = new AtomicInteger();
        view.breadcrumbs.getChildren().reduce((first, second) -> second)
                .orElseThrow().getElement()
                .addEventListener("click", event -> clicks.incrementAndGet());

        test(view.breadcrumbs).clickItem("Current");

        Assertions.assertEquals(1, clicks.get());
        Assertions.assertEquals("breadcrumbs", currentPath());
        Assertions.assertNull(getExternalNavigationURL());
    }

    @Test
    void clickItem_currentItemWithoutPath_runsCopyTrigger() {
        Clipboard
                .onClick(view.breadcrumbs.getChildren()
                        .reduce((first, second) -> second).orElseThrow())
                .writeText("Hello");

        test(view.breadcrumbs).clickItem("Current");

        Assertions.assertEquals("Hello", SimulatedClipboard.get().getText());
        Assertions.assertEquals("breadcrumbs", currentPath());
    }

    @Test
    void clickItem_unknownLabel_throws() {
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> test(view.breadcrumbs).clickItem("Nope"));
    }

    @Test
    void notVisible_throws() {
        view.breadcrumbs.setVisible(false);
        Assertions.assertThrows(IllegalStateException.class,
                () -> test(view.breadcrumbs).clickItem("Home"));
    }

    @Test
    void notAttached_throws() {
        view.breadcrumbs.removeFromParent();
        Assertions.assertThrows(IllegalStateException.class,
                () -> test(view.breadcrumbs).getItemTexts());
    }

    private void hideItem(String text) {
        view.breadcrumbs.getChildren()
                .filter(child -> child instanceof BreadcrumbsItem item
                        && text.equals(item.getText()))
                .forEach(child -> child.setVisible(false));
    }

    private static String currentPath() {
        return UI.getCurrent().getInternals().getActiveViewLocation().getPath();
    }
}
