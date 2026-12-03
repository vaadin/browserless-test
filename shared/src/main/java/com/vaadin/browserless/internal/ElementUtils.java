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

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

import org.jsoup.nodes.DataNode;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;

import com.vaadin.flow.dom.DomEvent;
import com.vaadin.flow.dom.Element;
import com.vaadin.flow.dom.ElementUtil;
import com.vaadin.flow.internal.nodefeature.ElementListenerMap;

/**
 * Utilities for working with {@link Element}s.
 * <p>
 * For internal use only. May be renamed or removed in a future release.
 * 
 * @since 25.4
 */
public final class ElementUtils {

    private ElementUtils() {
    }

    /**
     * This function actually works, as opposed to
     * {@link Element#getTextRecursively()}.
     *
     * @param element
     *            the element, not null.
     * @return the text contents of the element and all of its descendants.
     */
    public static String getTextIncludingInnerHtml(Element element) {
        // remove when this is fixed: https://github.com/vaadin/flow/issues/3668
        Node node = ElementUtil.toJsoup(new Document(""), element);
        return getTextRecursively(node);
    }

    /**
     * Returns the text a browser shows for the content of the given element:
     * the text of the element and all of its descendants, like
     * {@link Element#getTextRecursively()}, but without the text of a
     * descendant that the browser does not display.
     * <p>
     * A descendant is not displayed, together with everything inside it, when
     * it is invisible ({@link Element#isVisible()} is {@code false}, so Flow
     * does not send it to the browser), when it has the {@code hidden}
     * attribute, or when its inline style sets {@code display: none}. A closed
     * {@code <details>} element shows only its first {@code <summary>} child.
     * The same rules apply to the elements of an {@code innerHTML} property.
     * Content a component hides through its own state, such as a closed
     * {@code vaadin-details}, is not left out. Hiding done by a style sheet or
     * a theme is not visible on the server and is not taken into account.
     * <p>
     * Whether the element itself is displayed is not checked: the result is the
     * text the element shows when it is displayed. Use
     * {@link #isDisplayed(Element)} for that.
     *
     * @param element
     *            the element, not null.
     * @return the displayed text of the element and its descendants, text from
     *         nested elements concatenated without separators; never
     *         {@code null}
     */
    public static String getVisibleText(Element element) {
        StringBuilder builder = new StringBuilder();
        appendVisibleContentText(element, builder);
        return builder.toString();
    }

    private static void appendVisibleText(Element element,
            StringBuilder builder) {
        if (isDisplayed(element)) {
            appendVisibleContentText(element, builder);
        }
    }

    private static void appendVisibleContentText(Element element,
            StringBuilder builder) {
        if (element.isTextNode()) {
            builder.append(element.getText());
            return;
        }
        parseVisibleInnerHtml(element)
                .ifPresent(html -> appendText(html, builder));
        (isClosedDetails(element)
                ? element.getChildren().filter(ElementUtils::isSummary).limit(1)
                : element.getChildren())
                .forEach(child -> appendVisibleText(child, builder));
    }

    private static void appendText(Node node, StringBuilder builder) {
        if (node instanceof TextNode text) {
            builder.append(text.getWholeText());
        } else if (node instanceof DataNode data) {
            // Element#getTextRecursively() includes <script> and <style> too
            builder.append(data.getWholeData());
        } else {
            node.childNodes().forEach(child -> appendText(child, builder));
        }
    }

    /**
     * Checks whether a browser displays the given element, as far as the server
     * can tell: an element is not displayed when it is invisible
     * ({@link Element#isVisible()} is {@code false}), when it has the
     * {@code hidden} attribute, or when its inline style sets
     * {@code display: none}. A text node is always displayed.
     * <p>
     * Only the element itself is checked, not its ancestors. Hiding done by a
     * style sheet or a theme is not visible on the server and is not taken into
     * account.
     *
     * @param element
     *            the element, not null.
     * @return {@code true} if the element is displayed, {@code false} if it is
     *         hidden
     */
    public static boolean isDisplayed(Element element) {
        return element.isTextNode()
                || (element.isVisible() && !element.hasAttribute("hidden")
                        && !isDisplayNone(element.getStyle().get("display")));
    }

    /**
     * Parses the {@code innerHTML} property of the given element, without the
     * markup a browser would not display: elements that have the {@code hidden}
     * attribute or an inline {@code display: none} style, and everything but
     * the first {@code <summary>} of a closed {@code <details>}, including the
     * given element itself when it is a closed {@code <details>}. These are the
     * rules {@link #getVisibleText(Element)} applies.
     *
     * @param element
     *            the element, not null.
     * @return the parsed content, in an element with the tag of the given
     *         element, or an empty optional if the element has no
     *         {@code innerHTML} property
     */
    public static Optional<org.jsoup.nodes.Element> parseVisibleInnerHtml(
            Element element) {
        String innerHtml = element.isTextNode() ? null
                : element.getProperty("innerHTML");
        if (innerHtml == null) {
            return Optional.empty();
        }
        // Parsed in the context of the tag, as the browser does
        org.jsoup.nodes.Element root = new org.jsoup.nodes.Element(
                element.getTag()).html(innerHtml);
        if (isClosedDetails(element)) {
            keepOnlyFirstSummary(root);
        }
        // The root's own open state is on the server element, not in the markup
        List<org.jsoup.nodes.Element> descendants = root.getAllElements()
                .stream().filter(descendant -> descendant != root).toList();
        descendants.stream().filter(ElementUtils::isClosedDetails)
                .forEach(ElementUtils::keepOnlyFirstSummary);
        descendants.stream().filter(ElementUtils::isHidden)
                .forEach(Node::remove);
        return Optional.of(root);
    }

    private static boolean isClosedDetails(Element element) {
        // NativeDetails keeps its open state in the property
        return "details".equalsIgnoreCase(element.getTag())
                && !element.getProperty("open", false)
                && !element.hasAttribute("open");
    }

    private static boolean isClosedDetails(org.jsoup.nodes.Element element) {
        return element.nameIs("details") && !element.hasAttr("open");
    }

    private static boolean isSummary(Element element) {
        return !element.isTextNode()
                && "summary".equalsIgnoreCase(element.getTag());
    }

    /**
     * A closed {@code <details>} shows only its first {@code <summary>} child,
     * even when that summary is itself hidden.
     */
    private static void keepOnlyFirstSummary(org.jsoup.nodes.Element details) {
        Optional<org.jsoup.nodes.Element> summary = details.children().stream()
                .filter(child -> child.nameIs("summary")).findFirst();
        details.childNodes().stream()
                .filter(child -> summary.filter(s -> s == child).isEmpty())
                .toList().forEach(Node::remove);
    }

    private static boolean isHidden(org.jsoup.nodes.Element element) {
        if (element.hasAttr("hidden")) {
            return true;
        }
        String display = null;
        for (String declaration : element.attr("style").split(";")) {
            int colon = declaration.indexOf(':');
            if (colon > 0 && "display"
                    .equalsIgnoreCase(declaration.substring(0, colon).trim())) {
                // The last declaration wins, as in the browser
                display = declaration.substring(colon + 1);
            }
        }
        return isDisplayNone(display);
    }

    private static boolean isDisplayNone(String display) {
        return display != null && display.toLowerCase(Locale.ROOT)
                .replace("!important", "").trim().equals("none");
    }

    /**
     * Returns the text contents of given jsoup node and all of its descendants.
     *
     * @param node
     *            the node, not null.
     * @return the text contents.
     */
    public static String getTextRecursively(Node node) {
        if (node instanceof TextNode textNode) {
            return textNode.text();
        }
        return node.childNodes().stream().map(ElementUtils::getTextRecursively)
                .collect(Collectors.joining(""));
    }

    /**
     * Fires a DOM {@code event} on given element.
     *
     * @param element
     *            the element, not null.
     * @param event
     *            the DOM event, not null.
     */
    public static void _fireDomEvent(Element element, DomEvent event) {
        element.getNode().getFeature(ElementListenerMap.class).fireEvent(event);
    }
}
