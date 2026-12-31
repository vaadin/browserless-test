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

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

import com.vaadin.browserless.ComponentTester;
import com.vaadin.browserless.Tests;
import com.vaadin.flow.component.Component;

/**
 * Tester for Accordion components.
 *
 * @param <T>
 *            component type
 * @since 1.0
 */
@Tests(Accordion.class)
public class AccordionTester<T extends Accordion> extends ComponentTester<T> {
    /**
     * Wrap given component for testing.
     *
     * @param component
     *            target component
     */
    public AccordionTester(T component) {
        super(component);
    }

    /**
     * Open the accordion panel with the given summary, as if the user clicked
     * its summary. Use {@link #openDetails(AccordionPanel)} or
     * {@link #openDetails(int)} when more than one panel has the same summary.
     *
     * @param summary
     *            summary of accordion panel
     * @throws IllegalArgumentException
     *             if no panel or more than one panel has the summary
     * @throws IllegalStateException
     *             if the component is not usable or if the panel is hidden or
     *             disabled
     */
    public void openDetails(String summary) {
        ensureComponentIsUsable();
        openPanel(requirePanelBySummary(summary));
    }

    /**
     * Open the given accordion panel, as if the user clicked its summary.
     * Unlike {@link #openDetails(String)}, this finds the panel even when
     * another panel has the same summary.
     *
     * @param panel
     *            a panel of the accordion, not null
     * @throws IllegalArgumentException
     *             if the panel is not in the accordion
     * @throws IllegalStateException
     *             if the component is not usable or if the panel is hidden or
     *             disabled
     */
    public void openDetails(AccordionPanel panel) {
        ensureComponentIsUsable();
        openPanel(requirePanel(panel));
    }

    /**
     * Open the accordion panel at the given index, as if the user clicked its
     * summary. The index counts only the panels the user sees, so hidden panels
     * are skipped. Unlike {@link #openDetails(String)}, this finds the panel
     * even when another panel has the same summary.
     *
     * @param index
     *            the index of the panel among the visible ones, the first
     *            visible panel is at index zero
     * @throws IllegalArgumentException
     *             if there is no visible panel at the index
     * @throws IllegalStateException
     *             if the component is not usable or if the panel is hidden or
     *             disabled
     */
    public void openDetails(int index) {
        ensureComponentIsUsable();
        openPanel(requirePanelAt(index));
    }

    /**
     * Close the open accordion panel, as if the user clicked its summary.
     *
     * An exception will be thrown if no panel is open.
     *
     * @throws IllegalStateException
     *             if the component is not usable, if no panel is open or if the
     *             open panel is hidden or disabled
     * @since 25.3
     */
    public void closeDetails() {
        ensureComponentIsUsable();
        AccordionPanel openPanel = getComponent().getOpenedPanel().orElseThrow(
                () -> new IllegalStateException("No accordion panel is open"));
        ensurePanelReachable(openPanel);
        closePanel();
    }

    /**
     * Close the accordion panel with the given summary, as if the user clicked
     * its summary. Use {@link #closeDetails(AccordionPanel)} or
     * {@link #closeDetails(int)} when more than one panel has the same summary.
     *
     * An exception will be thrown if the panel is not the open one.
     *
     * @param summary
     *            summary of accordion panel
     * @throws IllegalArgumentException
     *             if no panel or more than one panel has the summary
     * @throws IllegalStateException
     *             if the component is not usable, if the panel is hidden or
     *             disabled or if the panel is not open
     * @since 25.3
     */
    public void closeDetails(String summary) {
        ensureComponentIsUsable();
        closePanel(requirePanelBySummary(summary));
    }

    /**
     * Close the given accordion panel, as if the user clicked its summary.
     * Unlike {@link #closeDetails(String)}, this finds the panel even when
     * another panel has the same summary.
     *
     * An exception will be thrown if the panel is not the open one.
     *
     * @param panel
     *            a panel of the accordion, not null
     * @throws IllegalArgumentException
     *             if the panel is not in the accordion
     * @throws IllegalStateException
     *             if the component is not usable, if the panel is hidden or
     *             disabled or if the panel is not open
     */
    public void closeDetails(AccordionPanel panel) {
        ensureComponentIsUsable();
        closePanel(requirePanel(panel));
    }

    /**
     * Close the accordion panel at the given index, as if the user clicked its
     * summary. The index counts only the panels the user sees, so hidden panels
     * are skipped. Unlike {@link #closeDetails(String)}, this finds the panel
     * even when another panel has the same summary.
     *
     * An exception will be thrown if the panel is not the open one.
     *
     * @param index
     *            the index of the panel among the visible ones, the first
     *            visible panel is at index zero
     * @throws IllegalArgumentException
     *             if there is no visible panel at the index
     * @throws IllegalStateException
     *             if the component is not usable, if the panel is hidden or
     *             disabled or if the panel is not open
     */
    public void closeDetails(int index) {
        ensureComponentIsUsable();
        closePanel(requirePanelAt(index));
    }

    /**
     * Toggle the accordion panel with the given summary, as if the user clicked
     * its summary. An open panel is closed, a closed panel is opened. Use
     * {@link #toggleDetails(AccordionPanel)} or {@link #toggleDetails(int)}
     * when more than one panel has the same summary.
     *
     * Note that an accordion has at most one open panel, so opening a panel
     * closes whichever panel was open before.
     *
     * @param summary
     *            summary of accordion panel
     * @throws IllegalArgumentException
     *             if no panel or more than one panel has the summary
     * @throws IllegalStateException
     *             if the component is not usable or if the panel is hidden or
     *             disabled
     * @since 25.3
     */
    public void toggleDetails(String summary) {
        ensureComponentIsUsable();
        togglePanel(requirePanelBySummary(summary));
    }

    /**
     * Toggle the given accordion panel, as if the user clicked its summary. An
     * open panel is closed, a closed panel is opened. Unlike
     * {@link #toggleDetails(String)}, this finds the panel even when another
     * panel has the same summary.
     *
     * Note that an accordion has at most one open panel, so opening a panel
     * closes whichever panel was open before.
     *
     * @param panel
     *            a panel of the accordion, not null
     * @throws IllegalArgumentException
     *             if the panel is not in the accordion
     * @throws IllegalStateException
     *             if the component is not usable or if the panel is hidden or
     *             disabled
     */
    public void toggleDetails(AccordionPanel panel) {
        ensureComponentIsUsable();
        togglePanel(requirePanel(panel));
    }

    /**
     * Toggle the accordion panel at the given index, as if the user clicked its
     * summary. An open panel is closed, a closed panel is opened. The index
     * counts only the panels the user sees, so hidden panels are skipped.
     * Unlike {@link #toggleDetails(String)}, this finds the panel even when
     * another panel has the same summary.
     *
     * Note that an accordion has at most one open panel, so opening a panel
     * closes whichever panel was open before.
     *
     * @param index
     *            the index of the panel among the visible ones, the first
     *            visible panel is at index zero
     * @throws IllegalArgumentException
     *             if there is no visible panel at the index
     * @throws IllegalStateException
     *             if the component is not usable or if the panel is hidden or
     *             disabled
     */
    public void toggleDetails(int index) {
        ensureComponentIsUsable();
        togglePanel(requirePanelAt(index));
    }

    /**
     * Check if the accordion panel with the summary is open. Use
     * {@link #isOpen(AccordionPanel)} or {@link #isOpen(int)} when more than
     * one panel has the same summary.
     *
     * @param summary
     *            summary of accordion panel
     * @return {@code true} if panel is open, {@code false} if it is closed or
     *         no panel has the summary
     * @throws IllegalArgumentException
     *             if more than one panel has the summary
     * @throws IllegalStateException
     *             if the component is not visible to the user
     */
    public boolean isOpen(String summary) {
        ensureVisible();
        final AccordionPanel childPanel = getPanelBySummary(summary);
        return isOpenPanel(childPanel);
    }

    /**
     * Check if the given accordion panel is the open one. Unlike
     * {@link #isOpen(String)}, this finds the panel even when another panel has
     * the same summary.
     *
     * @param panel
     *            a panel of the accordion, not null
     * @return {@code true} if panel is open
     * @throws IllegalArgumentException
     *             if the panel is not in the accordion
     * @throws IllegalStateException
     *             if the component is not visible to the user
     */
    public boolean isOpen(AccordionPanel panel) {
        ensureVisible();
        return isOpenPanel(requirePanel(panel));
    }

    /**
     * Check if the accordion panel at the given index is the open one. The
     * index counts only the panels the user sees, so hidden panels are skipped.
     * Unlike {@link #isOpen(String)}, this finds the panel even when another
     * panel has the same summary.
     *
     * @param index
     *            the index of the panel among the visible ones, the first
     *            visible panel is at index zero
     * @return {@code true} if panel is open
     * @throws IllegalArgumentException
     *             if there is no visible panel at the index
     * @throws IllegalStateException
     *             if the component is not visible to the user
     */
    public boolean isOpen(int index) {
        ensureVisible();
        return isOpenPanel(requirePanelAt(index));
    }

    /**
     * Get the panel with the summary. Throws if panel is not open.
     *
     * @param summary
     *            summary of accordion panel
     * @return {@code AccordionPanel} for the given summary
     * @throws IllegalArgumentException
     *             if more than one panel has the summary
     * @throws IllegalStateException
     *             if the component is not visible to the user, no panel has the
     *             summary or the panel is not open
     */
    public AccordionPanel getPanel(String summary) {
        ensureVisible();
        final AccordionPanel panel = getPanelBySummary(summary);
        if (!isOpenPanel(panel)) {
            throw new IllegalStateException(
                    "Requested panel is not open to the user");
        }
        return panel;
    }

    /**
     * Check if a panel for summary exists in accordion.
     *
     * @param summary
     *            summary of accordion panel
     * @return {@code true} if panel exists
     */
    public boolean hasPanel(String summary) {
        return getPanels().anyMatch(panel -> hasSummary(panel, summary));
    }

    private void openPanel(AccordionPanel childPanel) {
        ensurePanelReachable(childPanel);
        int index = getComponent().getElement()
                .indexOfChild(childPanel.getElement());
        setPropertyAsUser("opened", (double) index);
    }

    private void closePanel(AccordionPanel childPanel) {
        ensurePanelReachable(childPanel);
        if (!isOpenPanel(childPanel)) {
            throw new IllegalStateException("Accordion panel '"
                    + childPanel.getSummaryText() + "' is not open");
        }
        closePanel();
    }

    /**
     * A {@code null} index closes the accordion, which is what the client sends
     * when the summary of the open panel is clicked.
     */
    private void closePanel() {
        setPropertyAsUser("opened", null);
    }

    private void togglePanel(AccordionPanel childPanel) {
        if (isOpenPanel(childPanel)) {
            closePanel(childPanel);
        } else {
            openPanel(childPanel);
        }
    }

    private AccordionPanel requirePanelBySummary(String summary) {
        final AccordionPanel childPanel = getPanelBySummary(summary);
        if (childPanel == null) {
            throw new IllegalArgumentException(
                    "No dropdown found for '" + summary + "'");
        }
        return childPanel;
    }

    private AccordionPanel requirePanel(AccordionPanel panel) {
        Objects.requireNonNull(panel, "The panel cannot be null");
        if (getPanels().noneMatch(child -> child == panel)) {
            throw new IllegalArgumentException(
                    "The panel is not in the accordion");
        }
        return panel;
    }

    private AccordionPanel requirePanelAt(int index) {
        final List<AccordionPanel> visiblePanels = getPanels()
                .filter(Component::isVisible).toList();
        if (index < 0 || index >= visiblePanels.size()) {
            throw new IllegalArgumentException(
                    "No visible accordion panel at index " + index
                            + ", the accordion shows " + visiblePanels.size()
                            + " panels");
        }
        return visiblePanels.get(index);
    }

    /**
     * The user can only click the summary of a panel that is shown and enabled.
     */
    private void ensurePanelReachable(AccordionPanel childPanel) {
        if (!childPanel.isVisible()) {
            throw new IllegalStateException("Accordion panel '"
                    + childPanel.getSummaryText() + "' is not visible");
        }
        if (!childPanel.isEnabled()) {
            throw new IllegalStateException("Accordion panel '"
                    + childPanel.getSummaryText() + "' is disabled");
        }
    }

    private boolean isOpenPanel(@Nullable AccordionPanel childPanel) {
        return childPanel != null && getComponent().getOpenedPanel()
                .map(childPanel::equals).orElse(false);
    }

    private @Nullable AccordionPanel getPanelBySummary(String summary) {
        final List<AccordionPanel> panels = getPanels()
                .filter(panel -> hasSummary(panel, summary)).toList();
        if (panels.size() > 1) {
            throw new IllegalArgumentException("The summary '" + summary
                    + "' is ambiguous: " + panels.size()
                    + " accordion panels have it. Use the panel or its index"
                    + " instead.");
        }
        return panels.isEmpty() ? null : panels.get(0);
    }

    private Stream<AccordionPanel> getPanels() {
        return getComponent().getChildren()
                .filter(AccordionPanel.class::isInstance)
                .map(AccordionPanel.class::cast);
    }

    private static boolean hasSummary(AccordionPanel panel, String summary) {
        return panel.getSummaryText().equals(summary);
    }
}
