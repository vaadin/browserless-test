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
package com.vaadin.flow.component.routerlink;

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
import com.vaadin.flow.component.clipboard.Clipboard;
import com.vaadin.flow.router.NotFoundException;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.RouteConfiguration;
import com.vaadin.flow.router.RouterLink;

@ViewPackages
class RouterLinkTesterTest extends BrowserlessTest {

    private RouterLinkView routerLinkView;

    @BeforeEach
    void init() {
        RouteConfiguration.forApplicationScope()
                .setAnnotatedRoute(RouterLinkView.class);
        RouteConfiguration.forApplicationScope()
                .setAnnotatedRoute(RouterLinkStaticTargetView.class);
        RouteConfiguration.forApplicationScope()
                .setAnnotatedRoute(RouterLinkUrlParameterTargetView.class);
        RouteConfiguration.forApplicationScope()
                .setAnnotatedRoute(RouterLinkQueryParameterTargetView.class);
        RouteConfiguration.forApplicationScope()
                .setAnnotatedRoute(RouterLinkRouteParameterTargetView.class);
        RouteConfiguration.forApplicationScope()
                .setAnnotatedRoute(RouterLinkWildcardTargetView.class);

        routerLinkView = navigate(RouterLinkView.class);
    }

    @Test
    void navigate_linkTargetNotRegistered_failureNamesLinkTarget() {
        RouteConfiguration.forApplicationScope()
                .removeRoute(RouterLinkStaticTargetView.class);
        // leave the view so that navigating back creates a new instance
        navigate(RouterLinkUrlParameterTargetView.class);

        IllegalArgumentException exception = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> navigate(RouterLinkView.class));

        Assertions.assertInstanceOf(NotFoundException.class,
                exception.getCause());
        Assertions.assertTrue(
                exception.getMessage()
                        .contains(RouterLinkStaticTargetView.class.getName()),
                "Failure should name the unregistered RouterLink target: "
                        + exception.getMessage());
        Assertions.assertTrue(exception.getMessage().contains("@ViewPackages"),
                "Failure should hint at @ViewPackages: "
                        + exception.getMessage());
    }

    @Test
    void routerLink_targetless() {
        // get router link
        var $targetlessRouterLink = test(routerLinkView.targetlessRouterLink);
        Assertions.assertNotNull($targetlessRouterLink,
                "Tester for targetless RouterLink not initialized.");

        // verify its href
        Assertions.assertEquals("", $targetlessRouterLink.getHref());

        // a link without an href fires the click event and is not followed
        AtomicInteger clicks = new AtomicInteger();
        routerLinkView.targetlessRouterLink.getElement()
                .addEventListener("click", event -> clicks.incrementAndGet());
        $targetlessRouterLink.click();

        Assertions.assertEquals(1, clicks.get());
        Assertions.assertSame(routerLinkView, getCurrentView());
        Assertions.assertNull(getExternalNavigationURL());
    }

    @Test
    void routerLink_static() {
        // get router link
        var $staticRouterLink = test(routerLinkView.staticRouterLink);
        Assertions.assertNotNull($staticRouterLink,
                "Tester for static RouterLink not initialized.");

        // verify its href
        Assertions.assertEquals(RouterLinkStaticTargetView.ROUTE,
                $staticRouterLink.getHref());

        assertNavigationSucceeded($staticRouterLink,
                RouterLinkStaticTargetView.class, "Static Target View");
    }

    @Test
    void routerLink_emptyUrlParameter() {
        var $emptyUrlParameterRouterLink = test(
                routerLinkView.emptyUrlParameterRouterLink);
        Assertions.assertNotNull($emptyUrlParameterRouterLink,
                "Tester for empty URL parameter RouterLink not initialized.");

        // verify its href
        Assertions.assertEquals(RouterLinkUrlParameterTargetView.ROUTE,
                $emptyUrlParameterRouterLink.getHref());

        assertNavigationSucceeded($emptyUrlParameterRouterLink,
                RouterLinkUrlParameterTargetView.class,
                "URL Parameter Target View: {  }");
    }

    @Test
    void routerLink_urlParameter() {
        var $urlParameterRouterLink = test(
                routerLinkView.urlParameterRouterLink);
        Assertions.assertNotNull($urlParameterRouterLink,
                "Tester for URL parameter RouterLink not initialized.");

        // verify its href
        Assertions.assertEquals(
                RouterLinkUrlParameterTargetView.ROUTE + "/parameter-value",
                $urlParameterRouterLink.getHref());

        assertNavigationSucceeded($urlParameterRouterLink,
                RouterLinkUrlParameterTargetView.class,
                "URL Parameter Target View: { parameter-value }");
    }

    @Test
    void routerLink_queryParameter() {
        var $queryParameterRouterLink = test(
                routerLinkView.queryParameterRouterLink);
        Assertions.assertNotNull($queryParameterRouterLink,
                "Tester for QueryParameter RouterLink not initialized.");

        // verify its href
        Assertions.assertEquals(RouterLinkQueryParameterTargetView.ROUTE
                + "?parameter1=parameter1-value&parameter2=parameter2-value1&parameter2=parameter2-value2",
                $queryParameterRouterLink.getHref());

        assertNavigationSucceeded($queryParameterRouterLink,
                RouterLinkQueryParameterTargetView.class,
                "Query Parameter Target View: { parameter1 = [parameter1-value]; parameter2 = [parameter2-value1, parameter2-value2] }");
    }

    @Test
    void routerLink_routeParameter() {
        var $routeParameterRouterLink = test(
                routerLinkView.routeParameterRouterLink);
        Assertions.assertNotNull($routeParameterRouterLink,
                "Tester for RouteParameter RouterLink not initialized.");

        // verify its href
        Assertions.assertEquals(RouterLinkRouteParameterTargetView.ROUTE
                + "/static/segment2-value/segment3-value1/segment3-value2",
                $routeParameterRouterLink.getHref());

        assertNavigationSucceeded($routeParameterRouterLink,
                RouterLinkRouteParameterTargetView.class,
                "Route Parameter Target View: { segment2 = segment2-value; segment3 = segment3-value1/segment3-value2 }");
    }

    @Test
    void click_queryParameterWithReservedCharacter_decodedOnce() {
        RouterLink link = new RouterLink("Query",
                RouterLinkQueryParameterTargetView.class);
        link.setQueryParameters(QueryParameters.of("q", "a&b"));
        routerLinkView.add(link);
        var link_ = test(link);

        Assertions.assertEquals(Map.of("q", List.of("a&b")),
                link_.getQueryParameters().getParameters());

        link_.click();

        var targetView = Assertions.assertInstanceOf(
                RouterLinkQueryParameterTargetView.class, getCurrentView());
        Assertions.assertEquals("Query Parameter Target View: { q = [a&b] }",
                targetView.message.getText());
    }

    @Test
    void click_encodedWildcardParameter_decodedOnce() {
        RouterLink link = new RouterLink("Encoded",
                RouterLinkWildcardTargetView.class, "a%20b");
        routerLinkView.add(link);

        test(link).click();

        var targetView = Assertions.assertInstanceOf(
                RouterLinkWildcardTargetView.class, getCurrentView());
        Assertions.assertEquals("Wildcard Target View: { a%20b }",
                targetView.message.getText());
    }

    @ParameterizedTest
    @ValueSource(strings = { "_blank", "other" })
    void click_otherWindowTarget_opensWindowAndStays(String target) {
        routerLinkView.staticRouterLink.setTarget(target);

        test(routerLinkView.staticRouterLink).click();

        Assertions.assertSame(routerLinkView, getCurrentView());
        Assertions.assertEquals(
                Map.of(target, List.of(RouterLinkStaticTargetView.ROUTE)),
                getOpenedWindows());
        Assertions.assertNull(getExternalNavigationURL());
    }

    @ParameterizedTest
    @ValueSource(strings = { "_parent", "_top" })
    void click_currentWindowTarget_loadsPageAndStays(String target) {
        routerLinkView.staticRouterLink.setTarget(target);

        test(routerLinkView.staticRouterLink).click();

        Assertions.assertSame(routerLinkView, getCurrentView());
        Assertions.assertEquals(RouterLinkStaticTargetView.ROUTE,
                getExternalNavigationURL());
        Assertions.assertEquals(Map.of(), getOpenedWindows());
    }

    @Test
    void click_routerIgnore_loadsPageAndStays() {
        routerLinkView.staticRouterLink.getElement()
                .setAttribute("router-ignore", true);

        test(routerLinkView.staticRouterLink).click();

        Assertions.assertSame(routerLinkView, getCurrentView());
        Assertions.assertEquals(RouterLinkStaticTargetView.ROUTE,
                getExternalNavigationURL());
        Assertions.assertInstanceOf(RouterLinkStaticTargetView.class,
                test(routerLinkView.staticRouterLink).navigate());
    }

    @Test
    void click_download_firesClickEventAndStays() {
        RouterLink link = routerLinkView.staticRouterLink;
        link.getElement().setAttribute("download", true);
        AtomicInteger clicks = new AtomicInteger();
        link.getElement().addEventListener("click",
                event -> clicks.incrementAndGet());

        test(link).click();

        Assertions.assertEquals(1, clicks.get());
        Assertions.assertSame(routerLinkView, getCurrentView());
        Assertions.assertNull(getExternalNavigationURL());
        Assertions.assertEquals(Map.of(), getOpenedWindows());
        Assertions.assertInstanceOf(RouterLinkStaticTargetView.class,
                test(link).navigate());
    }

    @Test
    void navigate_targetBlankAndPreventingClickListener_routesWithoutClickEvent() {
        routerLinkView.staticRouterLink.setTarget("_blank");
        AtomicInteger clicks = new AtomicInteger();
        routerLinkView.staticRouterLink.getElement()
                .addEventListener("click", event -> clicks.incrementAndGet())
                .preventDefault();

        var targetView = test(routerLinkView.staticRouterLink).navigate();

        Assertions.assertInstanceOf(RouterLinkStaticTargetView.class,
                targetView);
        Assertions.assertSame(targetView, getCurrentView());
        Assertions.assertEquals(0, clicks.get());
        Assertions.assertEquals(Map.of(), getOpenedWindows());
        Assertions.assertNull(getExternalNavigationURL());
    }

    @ParameterizedTest
    @CsvSource({ "false,false", "true,false", "false,true", "true,true" })
    void click_clickListener_listenerRunsAndPreventDefaultStopsNavigation(
            boolean preventDefault, boolean onParent) {
        AtomicInteger clicks = new AtomicInteger();
        // The filter matches only a plain left click
        var registration = (onParent ? routerLinkView
                : routerLinkView.staticRouterLink).getElement()
                .addEventListener("click", event -> clicks.incrementAndGet())
                .setFilter("event.button === 0 && event.detail === 1"
                        + " && !event.ctrlKey");
        if (preventDefault) {
            registration.preventDefault();
        }

        test(routerLinkView.staticRouterLink).click();

        Assertions.assertEquals(1, clicks.get());
        if (preventDefault) {
            Assertions.assertSame(routerLinkView, getCurrentView());
        } else {
            Assertions.assertInstanceOf(RouterLinkStaticTargetView.class,
                    getCurrentView());
        }
    }

    @Test
    void click_listenerHidesLink_followsLinkAsClicked() {
        RouterLink link = routerLinkView.staticRouterLink;
        link.getElement().addEventListener("click", event -> {
            link.setVisible(false);
            link.setRoute(RouterLinkUrlParameterTargetView.class);
        });

        test(link).click();

        Assertions.assertInstanceOf(RouterLinkStaticTargetView.class,
                getCurrentView());
    }

    @Test
    void click_preventingClickListener_runsCopyTriggerAndStays() {
        Clipboard.onClick(routerLinkView.staticRouterLink).writeText("Hello");
        routerLinkView.staticRouterLink.getElement()
                .addEventListener("click", event -> {
                }).preventDefault();

        test(routerLinkView.staticRouterLink).click();

        Assertions.assertEquals("Hello", SimulatedClipboard.get().getText());
        Assertions.assertSame(routerLinkView, getCurrentView());
    }

    @Test
    void click_runsCopyTriggerAndNavigates() {
        Clipboard.onClick(routerLinkView.staticRouterLink).writeText("Hello");

        test(routerLinkView.staticRouterLink).click();

        Assertions.assertEquals("Hello", SimulatedClipboard.get().getText());
        Assertions.assertInstanceOf(RouterLinkStaticTargetView.class,
                getCurrentView());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void click_listenerChangesTarget_followsTargetAsClicked(
            boolean blankWhenClicked) {
        RouterLink link = routerLinkView.staticRouterLink;
        link.setOpenInNewBrowserTab(blankWhenClicked);
        link.getElement().addEventListener("click",
                event -> link.setOpenInNewBrowserTab(!blankWhenClicked));

        test(link).click();

        if (blankWhenClicked) {
            Assertions.assertSame(routerLinkView, getCurrentView());
            Assertions.assertEquals(
                    Map.of("_blank", List.of(RouterLinkStaticTargetView.ROUTE)),
                    getOpenedWindows());
        } else {
            Assertions.assertInstanceOf(RouterLinkStaticTargetView.class,
                    getCurrentView());
            Assertions.assertEquals(Map.of(), getOpenedWindows());
        }
    }

    @Test
    void click_hidden_throwsWithoutClickEvent() {
        RouterLink link = routerLinkView.staticRouterLink;
        AtomicInteger clicks = new AtomicInteger();
        link.getElement().addEventListener("click",
                event -> clicks.incrementAndGet());
        link.setVisible(false);

        Assertions.assertThrows(IllegalStateException.class, test(link)::click);

        Assertions.assertEquals(0, clicks.get());
        Assertions.assertSame(routerLinkView, getCurrentView());
    }

    private void assertNavigationSucceeded(RouterLinkTester<RouterLink> tester,
            Class<? extends AbstractTargetView> expectedTarget,
            String expectedMessage) {
        // verify its navigate action returns correct target
        var targetView = tester.navigate();
        Assertions.assertInstanceOf(expectedTarget, targetView);
        Assertions.assertSame(targetView, getCurrentView());

        // verify navigation target is correct
        Assertions.assertEquals(expectedMessage,
                expectedTarget.cast(targetView).message.getText());
    }
}
