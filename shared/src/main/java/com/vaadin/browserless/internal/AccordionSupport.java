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

import java.io.Serializable;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.accordion.Accordion;
import com.vaadin.flow.component.accordion.AccordionPanel;
import com.vaadin.flow.internal.nodefeature.ElementPropertyMap;
import com.vaadin.flow.internal.nodefeature.PropertyChangeDeniedException;

/**
 * Keeps an {@link Accordion} and its panels in step the way the client-side
 * {@code vaadin-accordion} does.
 * <p>
 * In a browser, the accordion sets the {@code opened} property of every panel
 * from its own {@code opened} index, and a panel that is opened or closed on
 * its own changes the index. Both changes reach the server as client updates,
 * so {@link AccordionPanel#isOpened()} follows the accordion and the panel's
 * {@code OpenedChangeEvent} reports {@code isFromClient() == true}. With no
 * browser, this class makes the same updates.
 * <p>
 * For internal use only. May be renamed or removed in a future release.
 */
public final class AccordionSupport {

    private static final String OPENED_PROPERTY = "opened";

    private AccordionSupport() {
    }

    /**
     * Applies a response to the simulated client-side accordion: opens the
     * panel at the accordion's opened index and closes the others. From then
     * on, a change to the accordion's index or to a panel's opened state is
     * applied to the other side at once, as the browser would do on receiving
     * it.
     * <p>
     * An update the server would drop, such as one for a disabled or inert
     * panel, is skipped, so the server-side state stays as it would be with a
     * browser.
     *
     * @param accordion
     *            the accordion, not null
     */
    public static void applyResponse(Accordion accordion) {
        SyncState state = ComponentUtil.getData(accordion, SyncState.class);
        if (state == null) {
            SyncState newState = new SyncState();
            ComponentUtil.setData(accordion, SyncState.class, newState);
            accordion.getElement().addPropertyChangeListener(OPENED_PROPERTY,
                    event -> syncPanels(accordion, newState));
            state = newState;
        }
        syncPanels(accordion, state);
    }

    /**
     * Sets each panel's opened state from the accordion's opened index, like
     * the client-side {@code _updateItems}.
     */
    private static void syncPanels(Accordion accordion, SyncState state) {
        if (state.syncingPanels || !accordion.isAttached()) {
            return;
        }
        List<AccordionPanel> panels = getPanels(accordion);
        for (AccordionPanel panel : panels) {
            if (state.trackedPanels.add(panel)) {
                panel.getElement().addPropertyChangeListener(OPENED_PROPERTY,
                        event -> updateOpenedIndex(accordion, state, panel));
            }
        }
        OptionalInt index = accordion.getOpenedIndex();
        AccordionPanel panelToOpen = index.isPresent()
                && index.getAsInt() < panels.size()
                        ? panels.get(index.getAsInt())
                        : null;
        state.syncingPanels = true;
        try {
            for (AccordionPanel panel : panels) {
                boolean opened = panel == panelToOpen;
                if (panel.isOpened() != opened) {
                    updateOpenedFromClient(panel, opened);
                }
            }
        } finally {
            state.syncingPanels = false;
        }
    }

    /**
     * Sets the accordion's opened index from a panel that was opened or closed
     * on its own, like the client-side {@code _updateOpened}.
     */
    private static void updateOpenedIndex(Accordion accordion, SyncState state,
            AccordionPanel panel) {
        if (state.syncingPanels || !accordion.isAttached()) {
            return;
        }
        List<AccordionPanel> panels = getPanels(accordion);
        int index = panels.indexOf(panel);
        if (index == -1) {
            // The panel has been moved out of this accordion
            return;
        }
        // Not a dropped server update: the client-side accordion itself
        // ignores a disabled panel that opens, and only clears its index once
        // no panel at all is open, so a disabled panel can stay open next to
        // the one at the index, as in a browser
        if (panel.isOpened()) {
            if (panel.isEnabled()) {
                updateOpenedFromClient(accordion, (double) index);
            }
        } else if (panels.stream().noneMatch(AccordionPanel::isOpened)) {
            updateOpenedFromClient(accordion, null);
        }
    }

    /**
     * Gets the panels of the accordion, in order, which is what the client-side
     * accordion's opened index counts. The server-side
     * {@link Accordion#getOpenedPanel()} counts all children instead, so the
     * two only differ for an accordion with a child that is not a panel.
     */
    private static List<AccordionPanel> getPanels(Accordion accordion) {
        return accordion.getChildren().filter(AccordionPanel.class::isInstance)
                .map(AccordionPanel.class::cast).toList();
    }

    private static void updateOpenedFromClient(Component component,
            @Nullable Serializable value) {
        // Flow drops a property update from the client for a disabled or
        // inert element
        if (!BasicUtils.isEffectivelyEnabled(component)) {
            return;
        }
        try {
            component.getElement().getNode()
                    .getFeature(ElementPropertyMap.class)
                    .deferredUpdateFromClient(OPENED_PROPERTY, value).run();
        } catch (PropertyChangeDeniedException e) {
            throw new IllegalStateException(
                    "Unable to simulate a client side update of property '"
                            + OPENED_PROPERTY + "' on "
                            + component.getClass().getSimpleName(),
                    e);
        }
    }

    private static final class SyncState implements Serializable {

        /**
         * The panels that have a listener for their opened state.
         */
        private final Set<AccordionPanel> trackedPanels = Collections
                .newSetFromMap(new IdentityHashMap<>());

        /**
         * Whether the panels are being updated from the accordion's index, so
         * that their changes are not applied back to the index.
         */
        private boolean syncingPanels;
    }
}
