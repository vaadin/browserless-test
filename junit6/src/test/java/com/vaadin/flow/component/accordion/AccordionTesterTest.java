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
package com.vaadin.flow.component.accordion;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.vaadin.browserless.BrowserlessTest;
import com.vaadin.browserless.ViewPackages;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.router.RouteConfiguration;

@ViewPackages
class AccordionTesterTest extends BrowserlessTest {

    AccordionView view;

    @BeforeEach
    public void registerView() {
        RouteConfiguration.forApplicationScope()
                .setAnnotatedRoute(AccordionView.class);
        view = navigate(AccordionView.class);
    }

    @Test
    void getPanelBySummary_returnsCorrectPanel() {
        final AccordionTester<Accordion> wrap = test(view.accordion);
        wrap.openDetails("Red");
        Assertions.assertSame(view.redPanel, wrap.getPanel("Red"));
        wrap.openDetails("Green");
        Assertions.assertSame(view.greenPanel, wrap.getPanel("Green"));
    }

    @Test
    void closedPanel_getPanelThrows() {
        Assertions.assertThrows(IllegalStateException.class,
                () -> test(view.accordion).getPanel("Green"));
    }

    @Test
    void isOpen_seesCorrectPanel() {
        view.accordion.open(view.redPanel);

        final AccordionTester<Accordion> wrap = test(view.accordion);
        Assertions.assertTrue(wrap.isOpen("Red"), "Red should be open");
        Assertions.assertFalse(wrap.isOpen("Green"), "Only red should be open");

        view.accordion.open(view.greenPanel);

        Assertions.assertFalse(wrap.isOpen("Red"),
                "Red should close after green is open");
    }

    @Test
    void hasPanel_returnsTrueForExistingPanel() {
        final AccordionTester<Accordion> wrap = test(view.accordion);
        Assertions.assertTrue(wrap.hasPanel("Green"),
                "Green panel should exist");
        Assertions.assertFalse(wrap.hasPanel("Orange"),
                "No Orange panel is added");
    }

    @Test
    void openDetails_viaTester_eventFiredWithFromClientTrue() {
        final List<Accordion.OpenedChangeEvent> events = new ArrayList<>();
        view.accordion.addOpenedChangeListener(events::add);
        final List<Details.OpenedChangeEvent> panelEvents = new ArrayList<>();
        view.redPanel.addOpenedChangeListener(panelEvents::add);
        view.greenPanel.addOpenedChangeListener(panelEvents::add);

        test(view.accordion).openDetails("Green");

        Assertions.assertTrue(view.greenPanel.isOpened(),
                "The opened panel should follow the accordion");
        Assertions.assertFalse(view.redPanel.isOpened(),
                "The previously open panel should follow the accordion");
        Assertions.assertEquals(2, panelEvents.size(),
                "Both panels whose state changed should fire an event");
        Assertions.assertTrue(
                panelEvents.stream()
                        .allMatch(Details.OpenedChangeEvent::isFromClient),
                "The browser updates the panels, so their events should report isFromClient() == true");

        Assertions.assertEquals(1, events.size(),
                "Opening a panel should fire a single OpenedChangeEvent");
        Accordion.OpenedChangeEvent event = events.get(0);
        Assertions.assertTrue(event.isFromClient(),
                "Tester open simulates a user interaction and should report isFromClient() == true");
        Assertions.assertEquals(OptionalInt.of(1), event.getOpenedIndex());
        Assertions.assertTrue(test(view.accordion).isOpen("Green"),
                "Green should be open");
    }

    @Test
    void alreadyOpenPanel_openDetails_staysOpenAndFiresNoEvent() {
        final AccordionTester<Accordion> wrap = test(view.accordion);
        wrap.openDetails("Green");

        final List<Accordion.OpenedChangeEvent> events = new ArrayList<>();
        view.accordion.addOpenedChangeListener(events::add);

        wrap.openDetails("Green");

        Assertions.assertTrue(wrap.isOpen("Green"),
                "Re-opening the open panel should leave it open");
        Assertions.assertTrue(events.isEmpty(),
                "Re-opening the open panel is not a state change and should fire no event");
    }

    @Test
    void closeDetails_viaTester_eventFiredWithFromClientTrue() {
        final AccordionTester<Accordion> wrap = test(view.accordion);
        wrap.openDetails("Green");

        final List<Accordion.OpenedChangeEvent> events = new ArrayList<>();
        view.accordion.addOpenedChangeListener(events::add);

        wrap.closeDetails();

        Assertions.assertEquals(1, events.size(),
                "Closing the open panel should fire a single OpenedChangeEvent");
        Accordion.OpenedChangeEvent event = events.get(0);
        Assertions.assertTrue(event.isFromClient(),
                "Tester close simulates a user interaction and should report isFromClient() == true");
        Assertions.assertTrue(event.getOpenedIndex().isEmpty(),
                "Closed accordion should report an empty opened index");
        Assertions.assertFalse(wrap.isOpen("Green"), "Green should be closed");
    }

    @Test
    void closeDetails_bySummary_closesThePanel() {
        final AccordionTester<Accordion> wrap = test(view.accordion);
        wrap.openDetails("Green");

        wrap.closeDetails("Green");

        Assertions.assertFalse(wrap.isOpen("Green"), "Green should be closed");
    }

    @Test
    void noOpenPanel_closeDetails_throws() {
        final AccordionTester<Accordion> wrap = test(view.accordion);
        wrap.openDetails("Green");
        wrap.closeDetails();

        Assertions.assertThrows(IllegalStateException.class, wrap::closeDetails,
                "Closing an accordion with no open panel should throw");
    }

    @Test
    void closedPanel_closeDetailsBySummary_throws() {
        final AccordionTester<Accordion> wrap = test(view.accordion);
        wrap.openDetails("Green");

        Assertions.assertThrows(IllegalStateException.class,
                () -> wrap.closeDetails("Red"),
                "Closing a panel that is not the open one should throw");
    }

    @Test
    void unknownSummary_openCloseAndToggle_throw() {
        final AccordionTester<Accordion> wrap = test(view.accordion);

        Assertions.assertThrows(IllegalArgumentException.class,
                () -> wrap.openDetails("Orange"),
                "Opening a panel that does not exist should throw");
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> wrap.closeDetails("Orange"),
                "Closing a panel that does not exist should throw");
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> wrap.toggleDetails("Orange"),
                "Toggling a panel that does not exist should throw");
    }

    @Test
    void toggleDetails_opensAndClosesTheSamePanel() {
        final AccordionTester<Accordion> wrap = test(view.accordion);

        wrap.toggleDetails("Green");
        Assertions.assertTrue(wrap.isOpen("Green"),
                "Toggling a closed panel should open it");

        wrap.toggleDetails("Green");
        Assertions.assertFalse(wrap.isOpen("Green"),
                "Toggling an open panel should close it");
        Assertions.assertTrue(view.accordion.getOpenedPanel().isEmpty(),
                "No panel should be open after toggling the open one closed");
    }

    @Test
    void otherPanelOpen_toggleDetails_switchesTheOpenPanel() {
        final AccordionTester<Accordion> wrap = test(view.accordion);
        wrap.openDetails("Red");

        final List<Accordion.OpenedChangeEvent> events = new ArrayList<>();
        view.accordion.addOpenedChangeListener(events::add);

        wrap.toggleDetails("Green");

        Assertions.assertTrue(wrap.isOpen("Green"),
                "Toggling a closed panel should open it");
        Assertions.assertFalse(wrap.isOpen("Red"),
                "Opening a panel should close whichever panel was open before");
        Assertions.assertEquals(1, events.size(),
                "Switching the open panel should fire a single OpenedChangeEvent");
        Assertions.assertEquals(OptionalInt.of(1),
                events.get(0).getOpenedIndex(),
                "The event should report the index of the newly opened panel");
    }

    @Test
    void notUsableAccordion_openCloseAndToggle_throw() {
        final AccordionTester<Accordion> wrap = test(view.accordion);
        wrap.openDetails("Green");
        view.accordion.getElement().setEnabled(false);

        Assertions.assertThrows(IllegalStateException.class,
                () -> wrap.openDetails("Red"),
                "Opening a disabled accordion should throw");
        Assertions.assertThrows(IllegalStateException.class, wrap::closeDetails,
                "Closing a disabled accordion should throw");
        Assertions.assertThrows(IllegalStateException.class,
                () -> wrap.closeDetails("Green"),
                "Closing a disabled accordion by summary should throw");
        Assertions.assertThrows(IllegalStateException.class,
                () -> wrap.toggleDetails("Green"),
                "Toggling a disabled accordion should throw");
        Assertions.assertThrows(IllegalStateException.class,
                () -> wrap.openDetails(view.redPanel),
                "Opening a disabled accordion by panel should throw");
        Assertions.assertThrows(IllegalStateException.class,
                () -> wrap.openDetails(0),
                "Opening a disabled accordion by index should throw");
    }

    @Test
    void attach_firstPanelOpenedByDefault() {
        Assertions.assertTrue(view.redPanel.isOpened(),
                "The accordion opens its first panel by default, and the panel should follow it");
        Assertions.assertFalse(view.greenPanel.isOpened(),
                "Only the first panel should be open");
    }

    @Test
    void disabledPanel_openCloseAndToggle_throw() {
        final AccordionTester<Accordion> wrap = test(view.accordion);
        final List<Accordion.OpenedChangeEvent> events = new ArrayList<>();
        view.accordion.addOpenedChangeListener(events::add);

        Assertions.assertThrows(IllegalStateException.class,
                () -> wrap.openDetails("Disabled"),
                "The user cannot click a disabled panel");
        Assertions.assertThrows(IllegalStateException.class,
                () -> wrap.openDetails(view.disabledPanel));
        Assertions.assertThrows(IllegalStateException.class,
                () -> wrap.toggleDetails(2));

        view.accordion.open(view.disabledPanel);
        events.clear();
        Assertions.assertThrows(IllegalStateException.class,
                () -> wrap.closeDetails(),
                "The user cannot click a disabled open panel");
        Assertions.assertThrows(IllegalStateException.class,
                () -> wrap.closeDetails("Disabled"));
        Assertions.assertEquals(List.of(), events,
                "A refused gesture should not reach the application");
    }

    @Test
    void disabledPanel_openedOnServer_panelStaysClosedOnServer() {
        view.accordion.open(view.disabledPanel);

        Assertions.assertFalse(view.disabledPanel.isOpened(),
                "The server drops a client update of a disabled panel");
        Assertions.assertFalse(view.redPanel.isOpened(),
                "The previously open panel should close");
    }

    @Test
    void hiddenPanel_refusedAndSkippedByIndex() {
        final AccordionTester<Accordion> wrap = test(view.accordion);
        view.redPanel.setVisible(false);

        Assertions.assertThrows(IllegalStateException.class,
                () -> wrap.openDetails(view.redPanel),
                "The user cannot click a hidden panel");

        wrap.openDetails(0);
        Assertions.assertTrue(view.greenPanel.isOpened(),
                "Index 0 is the first panel the user sees");
        Assertions.assertTrue(wrap.isOpen(0));
    }

    @Test
    void accordionInVirtualChild_firstPanelOpen() {
        final Accordion accordion = new Accordion();
        final AccordionPanel first = accordion.add("First", new Div());
        view.getElement().appendVirtualChild(accordion.getElement());

        roundTrip();

        Assertions.assertTrue(first.isOpened(),
                "An accordion outside the regular child tree should be in step too");
    }

    @Test
    void panelOpenedViaDetailsTester_accordionFollows() {
        final List<Accordion.OpenedChangeEvent> events = new ArrayList<>();
        view.accordion.addOpenedChangeListener(events::add);

        test(view.greenPanel).openDetails();

        Assertions.assertEquals(OptionalInt.of(1),
                view.accordion.getOpenedIndex(),
                "Opening a panel should update the accordion's index");
        Assertions.assertFalse(view.redPanel.isOpened(),
                "Opening a panel should close the previously open one");
        Assertions.assertEquals(1, events.size());
        Assertions.assertTrue(events.get(0).isFromClient(),
                "The browser updates the accordion, so its event should report isFromClient() == true");
    }

    @Test
    void openPanelClosedOnServer_accordionCloses() {
        view.redPanel.setOpened(false);

        Assertions.assertTrue(view.accordion.getOpenedIndex().isEmpty(),
                "Closing the only open panel should close the accordion");
    }

    @Test
    void duplicateSummary_lookupBySummaryThrows_panelAndIndexWork() {
        final AccordionPanel secondGreen = view.accordion.add("Green",
                new Div());
        final AccordionTester<Accordion> wrap = test(view.accordion);

        Assertions.assertThrows(IllegalArgumentException.class,
                () -> wrap.openDetails("Green"),
                "An ambiguous summary should not silently pick a panel");
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> wrap.isOpen("Green"));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> wrap.getPanel("Green"));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> wrap.closeDetails("Green"));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> wrap.toggleDetails("Green"));
        Assertions.assertTrue(wrap.hasPanel("Green"));

        wrap.openDetails(secondGreen);
        Assertions.assertTrue(secondGreen.isOpened());
        Assertions.assertTrue(wrap.isOpen(secondGreen));
        Assertions.assertTrue(wrap.isOpen(3));
        Assertions.assertFalse(wrap.isOpen(view.greenPanel));

        wrap.openDetails(1);
        Assertions.assertTrue(view.greenPanel.isOpened());
        Assertions.assertFalse(secondGreen.isOpened());

        wrap.toggleDetails(view.greenPanel);
        Assertions.assertTrue(view.accordion.getOpenedIndex().isEmpty());
        wrap.toggleDetails(3);
        Assertions.assertTrue(secondGreen.isOpened());

        Assertions.assertThrows(IllegalStateException.class,
                () -> wrap.closeDetails(1),
                "Closing a panel that is not the open one should throw");
        wrap.closeDetails(secondGreen);
        Assertions.assertFalse(secondGreen.isOpened());
    }

    @Test
    void panelAddedAfterResponse_openedViaDetailsTester_accordionFollows() {
        final AccordionPanel bluePanel = view.accordion.add("Blue", new Div());

        test(bluePanel).openDetails();

        Assertions.assertTrue(bluePanel.isOpened(),
                "The new panel should stay open");
        Assertions.assertEquals(OptionalInt.of(3),
                view.accordion.getOpenedIndex(),
                "Opening a new panel should update the accordion's index");
        Assertions.assertFalse(view.redPanel.isOpened());
    }

    @Test
    void accordionAddedInTest_detailsTesterSeesFirstPanelOpen() {
        Assertions.assertTrue(test(addAccordionInTest()).isOpen(),
                "The browser opens the first panel before the user can act");

        AccordionPanel closed = addAccordionInTest();
        test(closed).closeDetails();
        Assertions.assertFalse(closed.isOpened(),
                "Closing the first panel should close it");

        AccordionPanel toggled = addAccordionInTest();
        test(toggled).toggleDetails();
        Assertions.assertFalse(toggled.isOpened(),
                "Toggling the open first panel should close it");

        AccordionPanel opened = addAccordionInTest();
        Assertions.assertThrows(IllegalStateException.class,
                () -> test(opened).openDetails(),
                "The first panel is already open");
    }

    @Test
    void accordionAddedInTest_openDetailsViaAccordionTester_firstPanelOpensThenCloses() {
        final AccordionPanel first = addAccordionInTest();
        final Accordion accordion = (Accordion) first.getParent().orElseThrow();
        final List<Details.OpenedChangeEvent> events = new ArrayList<>();
        first.addOpenedChangeListener(events::add);

        test(accordion).openDetails("Second");

        Assertions.assertEquals(List.of(true, false),
                events.stream().map(Details.OpenedChangeEvent::isOpened)
                        .toList(),
                "The browser shows the first panel open before the user opens another one");
    }

    /**
     * Adds a new accordion to the view without a response in between, and
     * returns its first panel.
     */
    private AccordionPanel addAccordionInTest() {
        final Accordion accordion = new Accordion();
        final AccordionPanel first = accordion.add("First", new Div());
        accordion.add("Second", new Div());
        view.add(accordion);
        return first;
    }

    @Test
    void disabledPanelOpenedOnServer_accordionKeepsItsIndex() {
        view.disabledPanel.setOpened(true);

        Assertions.assertEquals(OptionalInt.of(0),
                view.accordion.getOpenedIndex(),
                "The browser accordion ignores a disabled panel that opens");
        Assertions.assertTrue(view.openedChangeEvents.isEmpty());
        Assertions.assertTrue(view.disabledPanel.isOpened(),
                "The disabled panel stays open, as in a browser");
        Assertions.assertTrue(view.redPanel.isOpened(),
                "The panel at the index stays open, as in a browser");

        view.redPanel.setOpened(false);

        Assertions.assertEquals(OptionalInt.of(0),
                view.accordion.getOpenedIndex(),
                "The browser accordion only clears its index once no panel is open");
    }

    @Test
    void panelMovedOutOfAccordion_openedOnServer_accordionUnaffected() {
        view.accordion.remove(view.greenPanel);
        view.add(view.greenPanel);

        view.greenPanel.setOpened(true);

        Assertions.assertEquals(OptionalInt.of(0),
                view.accordion.getOpenedIndex());
        Assertions.assertTrue(view.redPanel.isOpened());
    }

    @Test
    void unknownPanelOrIndex_throws() {
        final AccordionTester<Accordion> wrap = test(view.accordion);
        final AccordionPanel otherPanel = new AccordionPanel("Other",
                new Div());

        Assertions.assertThrows(IllegalArgumentException.class,
                () -> wrap.openDetails(otherPanel));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> wrap.isOpen(otherPanel));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> wrap.openDetails(3));
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> wrap.closeDetails(-1));

        view.accordion.getElement().appendChild(new Div().getElement());
        Assertions.assertThrows(IllegalArgumentException.class,
                () -> wrap.openDetails(3),
                "A child that is not a panel cannot be opened");
    }

    @Test
    void attach_noInitialOpenedChangeEventFired() {
        Assertions.assertTrue(view.openedChangeEvents.isEmpty(),
                "No OpenedChangeEvent should be fired on initial attach, but got "
                        + view.openedChangeEvents.size());
    }

    @Test
    void openAndClose_serverSide_eventsFiredWithFromClientFalse() {
        view.accordion.open(view.greenPanel);

        Assertions.assertEquals(1, view.openedChangeEvents.size(),
                "Opening a panel should fire a single OpenedChangeEvent");
        Accordion.OpenedChangeEvent openedEvent = view.openedChangeEvents
                .get(0);
        Assertions.assertFalse(openedEvent.isFromClient(),
                "Server-side open should report isFromClient() == false");
        Assertions.assertEquals(OptionalInt.of(1),
                openedEvent.getOpenedIndex());
        Assertions.assertTrue(view.greenPanel.isOpened(),
                "The panels should follow a server-side open");
        Assertions.assertFalse(view.redPanel.isOpened(),
                "The panels should follow a server-side open");

        view.accordion.close();

        Assertions.assertFalse(view.greenPanel.isOpened(),
                "The panels should follow a server-side close");

        Assertions.assertEquals(2, view.openedChangeEvents.size(),
                "Closing the accordion should fire an OpenedChangeEvent");
        Accordion.OpenedChangeEvent closedEvent = view.openedChangeEvents
                .get(1);
        Assertions.assertFalse(closedEvent.isFromClient(),
                "Server-side close should report isFromClient() == false");
        Assertions.assertTrue(closedEvent.getOpenedIndex().isEmpty(),
                "Closed accordion should report an empty opened index");
    }
}
