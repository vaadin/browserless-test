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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.AnchorTarget;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.router.RouteConfiguration;
import com.vaadin.flow.server.StreamResource;
import com.vaadin.flow.server.streams.DownloadHandler;

import static org.junit.jupiter.api.Assertions.assertThrows;

@ViewPackages
class AnchorTesterTest extends BrowserlessTest {
    @BeforeEach
    void init() {
        RouteConfiguration.forApplicationScope()
                .setAnnotatedRoute(AnchorView.class);
        RouteConfiguration.forApplicationScope()
                .setAnnotatedRoute(AnchorWildcardView.class);
    }

    @Test
    void anchorClick_navigatesCorrectly() {
        Anchor anchor = new Anchor("anchor", "Home");
        UI.getCurrent().add(anchor);

        Assertions.assertEquals("anchor", test(anchor).getHref());
        Assertions.assertInstanceOf(AnchorView.class, test(anchor).navigate(),
                "Click anchor did not navigate to AnchorView");
    }

    @Test
    void anchorClick_runsCopyTriggerAndNavigates() {
        Anchor anchor = new Anchor("anchor", "Home");
        UI.getCurrent().add(anchor);
        Clipboard.onClick(anchor).writeText("Hello");

        test(anchor).click();

        Assertions.assertEquals("Hello", SimulatedClipboard.get().getText());
        Assertions.assertInstanceOf(AnchorView.class, getCurrentView());
    }

    @Test
    void anchorClick_resource_runsCopyTriggerAndKeepsView() {
        AnchorView view = navigate(AnchorView.class);
        Anchor anchor = new Anchor(
                (DownloadHandler) event -> event.getOutputStream()
                        .write("Hello world".getBytes(StandardCharsets.UTF_8)),
                "Home");
        UI.getCurrent().add(anchor);
        Clipboard.onClick(anchor).writeText("Hello");

        test(anchor).click();

        Assertions.assertEquals("Hello", SimulatedClipboard.get().getText());
        Assertions.assertSame(view, getCurrentView());
    }

    @Test
    void anchorClick_navigatesCorrectlyWithParameters() {
        Anchor anchor = new Anchor("anchor?name=value", "Home");
        UI.getCurrent().add(anchor);

        Assertions.assertEquals("anchor?name=value", test(anchor).getHref());
        Assertions.assertEquals("anchor", test(anchor).getPath());
        Assertions.assertEquals("name=value",
                test(anchor).getQueryParameters().getQueryString());
        Assertions.assertInstanceOf(AnchorView.class, test(anchor).navigate(),
                "Click anchor did not navigate to AnchorView");
    }

    @Test
    void getQueryParameters_encodedReservedCharacter_decodedOnce() {
        Anchor anchor = new Anchor("anchor?q=a%26b", "Home");
        UI.getCurrent().add(anchor);

        Assertions.assertEquals(Map.of("q", List.of("a&b")),
                test(anchor).getQueryParameters().getParameters());
    }

    @Test
    void anchorClick_absoluteUrlOfApplication_navigates() {
        Anchor anchor = new Anchor("http://localhost:8080/anchor?name=value",
                "Home");
        UI.getCurrent().add(anchor);

        test(anchor).click();

        Assertions.assertInstanceOf(AnchorView.class, getCurrentView());
        Assertions.assertEquals("name=value", UI.getCurrent()
                .getActiveViewLocation().getQueryParameters().getQueryString());
        Assertions.assertNull(getExternalNavigationURL());
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = { "./anchor;", "anchor?q=a%26b;a&b",
            "anchor?q=a|b;a|b", "#section;", "./anchor?q=a b;a b",
            "http://localhost:8080/anchor?q=a b;a b", "../anchor;" })
    void anchorClick_hrefResolvedLikeBrowser_navigates(String href,
            String expectedQ) {
        RouteConfiguration.forSessionScope().setRoute("", AnchorView.class);
        Anchor anchor = new Anchor(href, "Home");
        UI.getCurrent().add(anchor);

        test(anchor).click();

        Assertions.assertInstanceOf(AnchorView.class, getCurrentView());
        Assertions.assertEquals(
                expectedQ == null ? Map.of() : Map.of("q", List.of(expectedQ)),
                UI.getCurrent().getActiveViewLocation().getQueryParameters()
                        .getParameters());
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = { "anchor-wildcard/a//b;a/b",
            "anchor-wildcard/100%;100%", "anchor-wildcard\\a;a" })
    void anchorClick_wildcardHref_resolvedLikeBrowser(String href,
            String expectedPath) {
        Anchor anchor = new Anchor(href, "Home");
        UI.getCurrent().add(anchor);

        test(anchor).click();

        Assertions.assertEquals(expectedPath,
                ((AnchorWildcardView) getCurrentView()).path);
    }

    @ParameterizedTest
    @ValueSource(strings = { "anchor?q=100%",
            "http://localhost:8080/anchor?q=100%" })
    void anchorClick_percentNotStartingEscape_throws(String href) {
        AnchorView view = navigate(AnchorView.class);
        Anchor anchor = new Anchor(href, "Home");
        UI.getCurrent().add(anchor);

        // As the server, which fails to decode the location the browser sends
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class, () -> test(anchor).click());

        Assertions.assertTrue(exception.getMessage().contains("escape"),
                exception.getMessage());

        Assertions.assertSame(view, getCurrentView());
    }

    @Test
    void anchorClick_download_keepsCurrentView() {
        AnchorView view = navigate(AnchorView.class);
        Anchor anchor = new Anchor("anchor?name=value", "Download");
        anchor.setDownload(true);
        anchor.setTarget(AnchorTarget.BLANK);
        AtomicInteger clicks = new AtomicInteger();
        anchor.getElement().addEventListener("click",
                event -> clicks.incrementAndGet());
        UI.getCurrent().add(anchor);

        test(anchor).click();

        Assertions.assertEquals(1, clicks.get());
        Assertions.assertSame(view, getCurrentView());
        Assertions.assertEquals("", UI.getCurrent().getActiveViewLocation()
                .getQueryParameters().getQueryString());
        Assertions.assertNull(getExternalNavigationURL());
        Assertions.assertNull(getExternalNavigationURL("_blank"));
    }

    @Test
    void anchorClick_downloadLeavingApplication_navigatesOutsideRouter() {
        AnchorView view = navigate(AnchorView.class);
        Anchor anchor = new Anchor("https://vaadin.com/file", "Download");
        anchor.setDownload(true);
        UI.getCurrent().add(anchor);

        test(anchor).click();

        Assertions.assertSame(view, getCurrentView());
        Assertions.assertEquals("https://vaadin.com/file",
                getExternalNavigationURL());
    }

    @Test
    void anchorClick_unsafeScheme_navigatesOutsideRouter() {
        AnchorView view = navigate(AnchorView.class);
        Anchor anchor = new Anchor();
        anchor.setUnsafeHref("slack://open");
        UI.getCurrent().add(anchor);

        test(anchor).click();

        Assertions.assertSame(view, getCurrentView());
        Assertions.assertEquals("slack://open", getExternalNavigationURL());
    }

    @Test
    void anchorClick_unsafeSchemeWithTarget_opensWindow() {
        Anchor anchor = new Anchor();
        anchor.setUnsafeHref("slack://open");
        anchor.setTarget(AnchorTarget.BLANK);
        UI.getCurrent().add(anchor);

        test(anchor).click();

        Assertions.assertEquals("slack://open",
                getExternalNavigationURL("_blank"));
    }

    @Test
    void anchorClick_targetSelfInUpperCase_navigatesThroughRouter() {
        Anchor anchor = new Anchor("anchor", "Home");
        anchor.setTarget("_SELF");
        UI.getCurrent().add(anchor);

        test(anchor).click();

        Assertions.assertInstanceOf(AnchorView.class, getCurrentView());
        Assertions.assertTrue(getOpenedWindows().isEmpty());
        Assertions.assertNull(getExternalNavigationURL());
    }

    @Test
    void anchorNavigate_preventingClickListener_routesWithoutClickEvent() {
        Anchor anchor = new Anchor("anchor", "Home");
        AtomicInteger clicks = new AtomicInteger();
        anchor.getElement()
                .addEventListener("click", event -> clicks.incrementAndGet())
                .preventDefault();
        UI.getCurrent().add(anchor);

        Assertions.assertInstanceOf(AnchorView.class, test(anchor).navigate());
        Assertions.assertEquals(0, clicks.get());
    }

    @ParameterizedTest
    @ValueSource(strings = { "routerIgnore", "target", "download" })
    void anchorNavigate_routerIgnoreTargetOrDownload_stillRoutes(
            String setting) {
        Anchor anchor = new Anchor("anchor?name=value", "Home");
        switch (setting) {
        case "routerIgnore" -> anchor.setRouterIgnore(true);
        case "target" -> anchor.setTarget(AnchorTarget.BLANK);
        default -> anchor.setDownload(true);
        }
        UI.getCurrent().add(anchor);

        Assertions.assertInstanceOf(AnchorView.class, test(anchor).navigate());
        Assertions.assertEquals("name=value", UI.getCurrent()
                .getActiveViewLocation().getQueryParameters().getQueryString());
        Assertions.assertNull(getExternalNavigationURL());
        Assertions.assertNull(getExternalNavigationURL("_blank"));
    }

    @Test
    void anchorClick_clickListener_runsBeforeLinkIsFollowed() {
        navigate("anchor-wildcard/start", AnchorWildcardView.class);
        Anchor anchor = new Anchor("anchor", "Home");
        List<String> viewsSeenByListener = new ArrayList<>();
        anchor.getElement().addEventListener("click",
                event -> viewsSeenByListener
                        .add(getCurrentView().getClass().getSimpleName()));
        UI.getCurrent().add(anchor);

        test(anchor).click();

        Assertions.assertEquals(List.of("AnchorWildcardView"),
                viewsSeenByListener);
        Assertions.assertInstanceOf(AnchorView.class, getCurrentView());
    }

    @ParameterizedTest
    @ValueSource(strings = { "route", "external", "routerIgnore", "blank" })
    void anchorClick_preventDefault_listenerRunsAndLinkNotFollowed(
            String link) {
        AnchorView view = navigate(AnchorView.class);
        Anchor anchor = new Anchor(
                link.equals("external") ? "https://vaadin.com"
                        : "anchor-wildcard",
                "Link");
        anchor.setRouterIgnore(link.equals("routerIgnore"));
        if (link.equals("blank")) {
            anchor.setTarget(AnchorTarget.BLANK);
        }
        AtomicInteger clicks = new AtomicInteger();
        anchor.getElement()
                .addEventListener("click", event -> clicks.incrementAndGet())
                .preventDefault();
        UI.getCurrent().add(anchor);

        test(anchor).click();

        Assertions.assertEquals(1, clicks.get());
        Assertions.assertSame(view, getCurrentView());
        Assertions.assertNull(getExternalNavigationURL());
        Assertions.assertNull(getExternalNavigationURL("_blank"));
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void anchorClick_parentListener_runsAfterAnchorListenerAndCanPreventDefault(
            boolean preventDefault) {
        AnchorView view = navigate(AnchorView.class);
        Div parent = new Div();
        Anchor anchor = new Anchor("anchor-wildcard", "Link");
        parent.add(anchor);
        List<String> listeners = new ArrayList<>();
        anchor.getElement().addEventListener("click",
                event -> listeners.add("anchor"));
        var registration = parent.getElement().addEventListener("click",
                event -> listeners.add("parent"));
        if (preventDefault) {
            registration.preventDefault();
        }
        UI.getCurrent().add(parent);

        test(anchor).click();

        Assertions.assertEquals(List.of("anchor", "parent"), listeners);
        if (preventDefault) {
            Assertions.assertSame(view, getCurrentView());
        } else {
            Assertions.assertInstanceOf(AnchorWildcardView.class,
                    getCurrentView());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = { "removeAnchor", "removeParent" })
    void anchorClick_anchorListenerRemovesAnchorOrParent_detachedParentSkippedAndLinkFollowed(
            String change) {
        navigate(AnchorView.class);
        Div grandparent = new Div();
        Div parent = new Div();
        Anchor anchor = new Anchor("anchor-wildcard", "Link");
        grandparent.add(parent);
        parent.add(anchor);
        List<String> listeners = new ArrayList<>();
        anchor.getElement().addEventListener("click", event -> {
            listeners.add("anchor");
            switch (change) {
            case "removeAnchor" -> anchor.removeFromParent();
            case "removeParent" -> parent.removeFromParent();
            default -> throw new IllegalArgumentException(change);
            }
        });
        parent.getElement().addEventListener("click",
                event -> listeners.add("parent"));
        grandparent.getElement().addEventListener("click",
                event -> listeners.add("grandparent"));
        UI.getCurrent().add(grandparent);

        test(anchor).click();

        Assertions.assertEquals(change.equals("removeAnchor")
                ? List.of("anchor", "parent", "grandparent")
                : List.of("anchor", "grandparent"), listeners);
        Assertions.assertInstanceOf(AnchorWildcardView.class, getCurrentView());
    }

    @ParameterizedTest
    @ValueSource(strings = { "disable", "hide", "remove", "href", "target",
            "routerIgnore", "download" })
    void anchorClick_listenerChangesAnchor_followsLinkAsClicked(String change) {
        navigate("anchor-wildcard/start", AnchorWildcardView.class);
        Anchor anchor = new Anchor("anchor", "Home");
        anchor.getElement().addEventListener("click", event -> {
            switch (change) {
            case "disable" -> anchor.setEnabled(false);
            case "hide" -> anchor.setVisible(false);
            case "remove" -> anchor.removeFromParent();
            case "href" -> anchor.setHref("anchor-wildcard/changed");
            case "target" -> anchor.setTarget(AnchorTarget.BLANK);
            case "routerIgnore" -> anchor.setRouterIgnore(true);
            case "download" -> anchor.setDownload(true);
            default -> throw new IllegalArgumentException(change);
            }
        });
        UI.getCurrent().add(anchor);

        test(anchor).click();

        Assertions.assertInstanceOf(AnchorView.class, getCurrentView());
        Assertions.assertNull(getExternalNavigationURL());
        Assertions.assertNull(getExternalNavigationURL("_blank"));
    }

    @Test
    void anchorClick_disabled_throws() {
        Anchor anchor = new Anchor("anchor", "Home");
        anchor.setEnabled(false);
        UI.getCurrent().add(anchor);

        assertThrows(IllegalStateException.class, () -> test(anchor).click());
    }

    @Test
    void anchorClick_notARegisteredRoute_throws() {
        Anchor anchor = new Anchor("error", "Home");
        UI.getCurrent().add(anchor);

        final IllegalStateException exception = assertThrows(
                IllegalStateException.class, () -> test(anchor).click());

        Assertions.assertEquals("Anchor is not for an application route",
                exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = { "https://vaadin.com/anchor", "//vaadin.com/anchor",
            "mailto:info@vaadin.com" })
    void anchorClick_absoluteUrl_navigatesOutsideRouter(String url) {
        AnchorView view = navigate(AnchorView.class);
        Anchor anchor = new Anchor(url, "Home");
        UI.getCurrent().add(anchor);

        test(anchor).click();

        Assertions.assertSame(view, getCurrentView());
        Assertions.assertEquals(url, getExternalNavigationURL());
    }

    @ParameterizedTest
    @ValueSource(strings = { "https://vaadin.com/anchor", "//vaadin.com/anchor",
            "mailto:info@vaadin.com" })
    void anchorNavigate_absoluteUrl_throws(String url) {
        Anchor anchor = new Anchor(url, "Home");
        UI.getCurrent().add(anchor);

        final IllegalStateException exception = assertThrows(
                IllegalStateException.class, () -> test(anchor).navigate());

        Assertions.assertEquals("Anchor leaves the application: " + url,
                exception.getMessage());
    }

    @Test
    void anchorClick_routerIgnore_navigatesOutsideRouter() {
        AnchorView view = navigate(AnchorView.class);
        Anchor anchor = new Anchor("anchor?name=value", "Home");
        anchor.setRouterIgnore(true);
        UI.getCurrent().add(anchor);

        test(anchor).click();

        Assertions.assertSame(view, getCurrentView());
        Assertions.assertEquals("", UI.getCurrent().getActiveViewLocation()
                .getQueryParameters().getQueryString());
        Assertions.assertEquals("anchor?name=value",
                getExternalNavigationURL());
    }

    @Test
    void anchorClick_targetBlank_opensWindowWithoutNavigation() {
        AnchorView view = navigate(AnchorView.class);
        Anchor anchor = new Anchor("anchor?name=value", "Home",
                AnchorTarget.BLANK);
        UI.getCurrent().add(anchor);

        test(anchor).click();

        Assertions.assertSame(view, getCurrentView());
        Assertions.assertEquals("", UI.getCurrent().getActiveViewLocation()
                .getQueryParameters().getQueryString());
        Assertions.assertEquals("anchor?name=value",
                getExternalNavigationURL("_blank"));
        Assertions.assertNull(getExternalNavigationURL());
    }

    @ParameterizedTest
    @ValueSource(strings = { "streamResource", "downloadHandler",
            "downloadHandlerWithTargetBlank" })
    void anchorClick_resource_firesClickAndKeepsView(String resource) {
        AnchorView view = navigate(AnchorView.class);
        Anchor anchor = resource.equals("streamResource")
                ? new Anchor(
                        new StreamResource("filename",
                                () -> new ByteArrayInputStream("Hello world"
                                        .getBytes(StandardCharsets.UTF_8))),
                        "Home")
                : new Anchor(
                        (DownloadHandler) event -> event.getOutputStream()
                                .write("Hello world"
                                        .getBytes(StandardCharsets.UTF_8)),
                        "Home");
        if (resource.equals("downloadHandlerWithTargetBlank")) {
            anchor.setTarget(AnchorTarget.BLANK);
        }
        AtomicInteger clicks = new AtomicInteger();
        anchor.getElement().addEventListener("click",
                event -> clicks.incrementAndGet());
        UI.getCurrent().add(anchor);

        test(anchor).click();

        Assertions.assertEquals(1, clicks.get());
        Assertions.assertSame(view, getCurrentView());
        Assertions.assertNull(getExternalNavigationURL());
        Assertions.assertNull(getExternalNavigationURL("_blank"));
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void anchorNavigate_resource_throws(boolean downloadHandler) {
        Anchor anchor = downloadHandler
                ? new Anchor(
                        (DownloadHandler) event -> event.getOutputStream()
                                .write("Hello world"
                                        .getBytes(StandardCharsets.UTF_8)),
                        "Home")
                : new Anchor(
                        new StreamResource("filename",
                                () -> new ByteArrayInputStream("Hello world"
                                        .getBytes(StandardCharsets.UTF_8))),
                        "Home");
        UI.getCurrent().add(anchor);

        IllegalStateException exception = assertThrows(
                IllegalStateException.class, () -> test(anchor).navigate());

        Assertions.assertEquals("Anchor target seems to be a resource",
                exception.getMessage());
    }

    @Test
    void anchorDownload_writesResourceToOutputStream() {
        StreamResource resource = new StreamResource("filename",
                () -> new ByteArrayInputStream(
                        "Hello world".getBytes(StandardCharsets.UTF_8)));

        Anchor anchor = new Anchor(resource, "Download");
        UI.getCurrent().add(anchor);

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        test(anchor).download(outputStream);

        Assertions.assertEquals("Hello world",
                outputStream.toString(StandardCharsets.UTF_8));
    }

    @Test
    void anchorDownload_disabled_throws() {
        DownloadHandler resource = event -> event.getOutputStream()
                .write("Hello world".getBytes(StandardCharsets.UTF_8));

        Anchor anchor = new Anchor(resource, "Download");
        anchor.setEnabled(false);
        UI.getCurrent().add(anchor);

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        assertThrows(IllegalStateException.class,
                () -> test(anchor).download(outputStream));
    }

    @Test
    void anchorDownload_downloadHandler_writesResourceToOutputStream() {
        DownloadHandler resource = event -> event.getOutputStream()
                .write("Hello world".getBytes(StandardCharsets.UTF_8));
        Anchor anchor = new Anchor(resource, "Download");
        UI.getCurrent().add(anchor);

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        test(anchor).download(outputStream);

        Assertions.assertEquals("Hello world",
                outputStream.toString(StandardCharsets.UTF_8));
    }

    @Test
    void anchorDownload_noStreamRegistration_throws() {
        Anchor anchor = new Anchor("anchor", "Download");
        UI.getCurrent().add(anchor);

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        final IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> test(anchor).download(outputStream));

        Assertions.assertEquals("Anchor target does not seem to be a resource",
                exception.getMessage());
    }
}
