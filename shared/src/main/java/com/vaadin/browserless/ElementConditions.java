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
package com.vaadin.browserless;

import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

import com.vaadin.browserless.internal.ComponentUtils;
import com.vaadin.browserless.internal.ElementUtils;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.HasAriaLabel;
import com.vaadin.flow.component.HasPlaceholder;
import com.vaadin.flow.component.HasText;
import com.vaadin.flow.component.HasValue;
import com.vaadin.flow.component.Html;
import com.vaadin.flow.component.HtmlComponent;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.dom.Element;

/**
 * A collection of commons predicates to be used as {@link ComponentQuery}
 * conditions.
 *
 * @see ComponentQuery#withCondition(Predicate)
 * @since 1.0
 */
public final class ElementConditions {

    /**
     * Tags of native elements that have a {@code checkValidity} method and are
     * thus treated as fields by {@code <vaadin-form-item>}.
     */
    private static final Set<String> NATIVE_FORM_CONTROL_TAGS = Set.of("input",
            "select", "textarea", "button", "fieldset", "output");

    private ElementConditions() {
        throw new AssertionError("Must not be instantiated");
    }

    /**
     * Checks if text content of the component contains the given text.
     *
     * Input text is compared with value obtained either by
     * {@link HasText#getText()}, {@link Element#getText()} if element is a text
     * node, or the normalized version of {@link Html#getInnerHtml()}. In all
     * other cases the text of the element and its descendants is used, like
     * {@link Element#getTextRecursively()} but without the text of descendants
     * a browser does not display (invisible components, elements hidden with
     * the {@code hidden} attribute or an inline {@code display: none}, and the
     * content of a closed {@code <details>} apart from its summary). Text from
     * nested elements is concatenated without space separators. Hiding done by
     * a style sheet is not visible on the server and is not taken into account,
     * and neither is content a component hides through its own state, such as a
     * closed {@code Details}. A hidden ancestor element, such as one with the
     * {@code hidden} attribute or an inline {@code display: none}, is not taken
     * into account either. The comparison is case-sensitive.
     *
     * For {@link Html} components the {@literal innerHTML} tags are stripped,
     * elements hidden with the {@code hidden} attribute or an inline
     * {@code display: none} and the content of a closed {@code <details>} apart
     * from its summary are left out, and whitespace is normalized and trimmed.
     *
     * For example, given HTML
     *
     * <pre>{@code
     * <p>
     * Hello  <b>there</b> now!
     * </p>
     * }</pre>
     *
     * the text that will be checked will be {@literal  Hello there now!}.
     *
     * @param <T>
     *            the item type
     * @param text
     *            the text the component is expected to have as its content. Not
     *            {@literal null}.
     * @return this element query instance for chaining
     * @see HasText#getText()
     * @see Element#isTextNode()
     * @see Element#getText()
     * @see Element#getTextRecursively()
     * @see Html#getInnerHtml()
     */
    public static <T extends Component> Predicate<T> containsText(String text) {
        return containsText(text, false);
    }

    /**
     * Checks if text content of the component contains the given text.
     *
     * Input text is compared with value obtained either by
     * {@link HasText#getText()}, {@link Element#getText()} if element is a text
     * node, or {@link Html#getInnerHtml()}. In all other cases the text of the
     * element and its descendants is used, like
     * {@link Element#getTextRecursively()} but without the text of descendants
     * a browser does not display (invisible components, elements hidden with
     * the {@code hidden} attribute or an inline {@code display: none}, and the
     * content of a closed {@code <details>} apart from its summary). Text from
     * nested elements is concatenated without space separators. Hiding done by
     * a style sheet is not visible on the server and is not taken into account,
     * and neither is content a component hides through its own state, such as a
     * closed {@code Details}. A hidden ancestor element, such as one with the
     * {@code hidden} attribute or an inline {@code display: none}, is not taken
     * into account either.
     *
     * For {@link Html} components the {@literal innerHTML} tags are stripped,
     * elements hidden with the {@code hidden} attribute or an inline
     * {@code display: none} and the content of a closed {@code <details>} apart
     * from its summary are left out, and whitespace is normalized and trimmed.
     *
     * For example, given HTML
     *
     * <pre>{@code
     * <p>
     * Hello  <b>there</b> now!
     * </p>
     * }</pre>
     *
     * the text that will be checked will be {@literal  Hello there now!}.
     *
     * @param <T>
     *            the item type
     * @param text
     *            the text the component is expected to have as its content. Not
     *            {@literal null}.
     * @param ignoreCase
     *            flag to indicate if comparison must be case-insensitive.
     * @return this element query instance for chaining
     * @see HasText#getText()
     * @see Element#isTextNode()
     * @see Element#getText()
     * @see Element#getTextRecursively()
     * @see Html#getInnerHtml()
     */
    public static <T extends Component> Predicate<T> containsText(String text,
            boolean ignoreCase) {
        if (text == null) {
            throw new IllegalArgumentException("text cannot be null");
        }
        return new TextContainsPredicate<>(text, ignoreCase);
    }

    /**
     * Checks if the given attribute has been set on the component.
     *
     * Attribute names are considered case-insensitive and all names will be
     * converted to lower case automatically.
     *
     * @param <T>
     *            the item type
     * @param attribute
     *            the name of the attribute, not {@literal null}
     * @return {@literal true} if the attribute has been set, {@literal false}
     *         otherwise
     */
    public static <T extends Component> Predicate<T> hasAttribute(
            String attribute) {
        return describedAs("hasAttribute('" + attribute + "')",
                component -> component.getElement().hasAttribute(attribute));
    }

    /**
     * Checks if the given attribute has been set on the component and has
     * exactly the given value.
     *
     * Attribute names are considered case-insensitive and all names will be
     * converted to lower case automatically.
     *
     * @param <T>
     *            the item type
     * @param attribute
     *            the name of the attribute, not {@literal null}
     * @param value
     *            expected value, not {@literal null}
     * @return {@literal true} if the attribute has been set, {@literal false}
     *         otherwise
     */
    public static <T extends Component> Predicate<T> hasAttribute(
            String attribute, String value) {
        if (value == null) {
            throw new IllegalArgumentException("Value cannot be null");
        }
        return describedAs("attribute '" + attribute + "'='" + value + "'",
                component -> Objects.equals(
                        component.getElement().getAttribute(attribute), value));
    }

    /**
     * Checks if the given attribute has not been set on the component.
     *
     * Attribute names are considered case-insensitive and all names will be
     * converted to lower case automatically.
     *
     * @param <T>
     *            the item type
     * @param attribute
     *            the name of the attribute, not {@literal null}
     * @return {@literal true} if the attribute has not been set,
     *         {@literal false} otherwise
     */
    public static <T extends Component> Predicate<T> hasNotAttribute(
            String attribute) {
        return describedAs("hasNotAttribute('" + attribute + "')",
                component -> !component.getElement().hasAttribute(attribute));
    }

    /**
     * Checks if the given attribute has been set on the component or has a
     * value different from given one.
     *
     * Attribute names are considered case-insensitive and all names will be
     * converted to lower case automatically.
     *
     * @param <T>
     *            the item type
     * @param attribute
     *            the name of the attribute, not {@literal null}
     * @param value
     *            value expected not to be set on attribute, not {@literal null}
     * @return {@literal true} if the attribute is not set or has a value
     *         different from given one, {@literal false} otherwise
     */
    public static <T extends Component> Predicate<T> hasNotAttribute(
            String attribute, String value) {
        if (value == null) {
            throw new IllegalArgumentException("Value cannot be null");
        }
        return describedAs("attribute '" + attribute + "'!='" + value + "'",
                component -> !Objects.equals(
                        component.getElement().getAttribute(attribute), value));
    }

    /**
     * Checks if the component is labelled by exactly the given text. A
     * component is considered labelled by a text when either:
     *
     * <ul>
     * <li>its {@code label} property (read by
     * {@link com.vaadin.flow.component.HasLabel#getLabel()}) equals the text,
     * or</li>
     * <li>some {@code <label for="componentId">} element elsewhere in the UI
     * has that text as its (recursive) content, or</li>
     * <li>the component has no label of its own (neither a {@code label}
     * property nor a referring {@code <label>} element), is the field a
     * {@link FormLayout.FormItem} labels, and the texts in the form item's
     * {@code label} slot, joined with spaces and whitespace-normalized, match
     * the text.</li>
     * </ul>
     *
     * The second form covers the HTML pattern where a separate
     * {@link com.vaadin.flow.component.html.NativeLabel} (or any
     * {@code <label>} element) targets an input via the {@code for} attribute.
     * The third form covers fields added with
     * {@link FormLayout#addFormItem(Component, String)}, where the label the
     * user sees is rendered by the form item rather than by the field. As in
     * the browser, a form item labels only the first field (a component
     * implementing {@link HasValue} or a native form control) among its direct
     * children; other children, such as a unit text next to the field or a
     * layout wrapping it, are not labelled. Wrap several fields in a
     * {@code CustomField} to label them together.
     *
     * @param <T>
     *            the item type
     * @param label
     *            the expected label, not {@literal null}
     *
     * @return {@code true} if the component is labelled by exactly the given
     *         text
     * @since 1.1
     */
    public static <T extends Component> Predicate<T> hasLabel(String label) {
        if (label == null) {
            throw new IllegalArgumentException("label cannot be null");
        }
        return describedAs("label='" + label + "'",
                component -> matchesLabel(component, label, false));
    }

    /**
     * Checks if the component's label contains the given text. The label is
     * read in the same way as {@link #hasLabel(String)} (component's
     * {@code label} property, a referring {@code <label for="...">} element or
     * the label of an enclosing {@link FormLayout.FormItem}). Comparison is
     * case-sensitive.
     *
     * @param <T>
     *            the item type
     * @param text
     *            substring to find in the label, not {@literal null}
     *
     * @return {@code true} if the component's label contains the given text
     * @since 1.1
     */
    public static <T extends Component> Predicate<T> labelContains(
            String text) {
        if (text == null) {
            throw new IllegalArgumentException("text cannot be null");
        }
        return describedAs("labelContains('" + text + "')",
                component -> matchesLabel(component, text, true));
    }

    private static boolean matchesLabel(Component component, String expected,
            boolean substring) {
        String own = component.getElement().getProperty("label");
        if (matches(own, expected, substring)) {
            return true;
        }
        String referring = component.getId()
                .map(id -> referringLabelText(component.getUI().get(), id))
                .orElse(null);
        if (matches(referring, expected, substring)) {
            return true;
        }
        // A form item label only names a field that has no visible label of
        // its own.
        if (isNullOrEmpty(own) && isNullOrEmpty(referring)) {
            return matches(formItemLabelText(component), expected, substring);
        }
        return false;
    }

    /**
     * Gets the label text of the form item that labels the given component.
     * Like the {@code <vaadin-form-item>} web component, a form item labels
     * only the first field among its direct children outside the label slot;
     * other children, such as a unit {@code Span} next to the field or a layout
     * wrapping it, are not labelled.
     */
    private static String formItemLabelText(Component component) {
        return component.getParent()
                .filter(FormLayout.FormItem.class::isInstance)
                .map(FormLayout.FormItem.class::cast)
                .filter(item -> item.getChildren()
                        .filter(child -> !"label".equals(
                                child.getElement().getAttribute("slot")))
                        .filter(ElementConditions::isFormItemField).findFirst()
                        .orElse(null) == component)
                .map(ComponentUtils::getLabel).filter(text -> !text.isEmpty())
                .orElse(null);
    }

    /**
     * Mirrors the {@code <vaadin-form-item>} field detection, which treats an
     * element with a {@code validate} or {@code checkValidity} method as a
     * field: Vaadin fields and native form controls.
     */
    private static boolean isFormItemField(Component component) {
        if (component instanceof HasValue<?, ?>) {
            return true;
        }
        Element element = component.getElement();
        return !element.isTextNode() && NATIVE_FORM_CONTROL_TAGS
                .contains(element.getTag().toLowerCase(Locale.ROOT));
    }

    private static boolean isNullOrEmpty(String text) {
        return text == null || text.isEmpty();
    }

    private static boolean matches(String actual, String expected,
            boolean substring) {
        if (actual == null) {
            return false;
        }
        return substring ? actual.contains(expected) : actual.equals(expected);
    }

    /**
     * Checks if the component's {@code placeholder} contains the given text.
     * Resolution prefers {@link HasPlaceholder#getPlaceholder()} — components
     * that don't implement {@code HasPlaceholder} are never matched (they have
     * no placeholder to test against). Comparison is case-sensitive.
     *
     * @param <T>
     *            the item type
     * @param text
     *            substring to find in the placeholder, not {@literal null}
     * @return {@code true} if the component's {@code placeholder} contains the
     *         given text
     * @since 1.1
     */
    public static <T extends Component> Predicate<T> placeholderContains(
            String text) {
        if (text == null) {
            throw new IllegalArgumentException("text cannot be null");
        }
        return describedAs("placeholderContains('" + text + "')", component -> {
            if (component instanceof HasPlaceholder hp) {
                String placeholder = hp.getPlaceholder();
                return placeholder != null && placeholder.contains(text);
            }
            return false;
        });
    }

    private static String referringLabelText(Component root, String id) {
        return ComponentUtil.streamDescendants(root).map(Component::getElement)
                // Element.getTag() throws on text nodes; skip them first.
                .filter(e -> !e.isTextNode())
                .filter(e -> "label".equalsIgnoreCase(e.getTag()))
                .filter(e -> id.equals(e.getAttribute("for")))
                .map(Element::getTextRecursively).findFirst().orElse(null);
    }

    /**
     * Checks if the component identifies itself to assistive technology via the
     * given {@code aria-label}. Useful for components like {@code Button} that
     * don't expose a {@code label} property and for field components (e.g.
     * {@code TextField}, {@code TextArea}) that surface their accessible name
     * via {@link HasAriaLabel#setAriaLabel(String)}.
     * <p>
     * Resolution prefers {@link HasAriaLabel#getAriaLabel()} when the component
     * implements it, because field components back the accessible name with a
     * property (the web component reflects it to the inner input's
     * {@code aria-label} on the client). Otherwise falls back to reading the
     * server-side element's {@code aria-label} attribute.
     *
     * @param <T>
     *            the item type
     * @param ariaLabel
     *            the expected aria-label, not {@literal null}
     *
     * @return {@code true} if the component identifies itself to assistive
     *         technology via the given {@code aria-label}
     * @since 1.1
     */
    public static <T extends Component> Predicate<T> hasAriaLabel(
            String ariaLabel) {
        if (ariaLabel == null) {
            throw new IllegalArgumentException("ariaLabel cannot be null");
        }
        return describedAs("ariaLabel='" + ariaLabel + "'",
                component -> ariaLabel.equals(resolveAriaLabel(component)));
    }

    /**
     * Checks if the component's aria-label contains the given text. Comparison
     * is case-sensitive. Resolution follows the same rules as
     * {@link #hasAriaLabel(String)} — prefer
     * {@link HasAriaLabel#getAriaLabel()} over the raw element attribute so
     * that field components are matched.
     *
     * @param <T>
     *            the item type
     * @param text
     *            substring to find in the aria-label, not {@literal null}
     *
     * @return {@code true} if the component's aria-label contains the given
     *         text
     * @since 1.1
     */
    public static <T extends Component> Predicate<T> ariaLabelContains(
            String text) {
        if (text == null) {
            throw new IllegalArgumentException("text cannot be null");
        }
        return describedAs("ariaLabelContains('" + text + "')", component -> {
            String label = resolveAriaLabel(component);
            return label != null && label.contains(text);
        });
    }

    private static String resolveAriaLabel(Component component) {
        if (component instanceof HasAriaLabel hal) {
            return hal.getAriaLabel().orElse(null);
        }
        return component.getElement().getAttribute("aria-label");
    }

    private static class TextContainsPredicate<T extends Component>
            implements Predicate<T> {

        private final String text;
        private final boolean ignoreCase;

        public TextContainsPredicate(String text, boolean ignoreCase) {
            this.text = text;
            this.ignoreCase = ignoreCase;
        }

        @Override
        public boolean test(T component) {
            String componentText;
            if (component instanceof HasText) {
                componentText = ((HasText) component).getText();
            } else if (component instanceof HtmlComponent) {
                componentText = ElementUtils
                        .getVisibleText(component.getElement());
            } else if (component instanceof Html) {
                // Strip tags and normalize text
                componentText = ElementUtils
                        .parseVisibleInnerHtml(component.getElement())
                        .map(org.jsoup.nodes.Element::text).orElse(null);
            } else if (component.getElement().isTextNode()) {
                componentText = component.getElement().getText();
            } else {
                componentText = ElementUtils
                        .getVisibleText(component.getElement());
            }
            if (componentText == null) {
                return false;
            }
            // WARN: may not work correctly with unicode chars
            if (ignoreCase) {
                return componentText.toLowerCase(Locale.ROOT)
                        .contains(text.toLowerCase(Locale.ROOT));
            }
            return componentText.contains(text);
        }

        @Override
        public String toString() {
            return (ignoreCase ? "textContainsIgnoringCase('"
                    : "textContains('") + text + "')";
        }
    }

    /**
     * Wraps the given predicate so that its {@link Object#toString()} returns
     * the given description. {@link ComponentQuery} lists the conditions of a
     * query in the message of a failed lookup, where a lambda would otherwise
     * show up as an unreadable synthetic class name.
     *
     * @param description
     *            human-readable description of the condition, not
     *            {@literal null}
     * @param predicate
     *            the predicate to wrap, not {@literal null}
     * @return a predicate that delegates to {@code predicate} and describes
     *         itself with {@code description}
     */
    static <T extends Component> Predicate<T> describedAs(String description,
            Predicate<T> predicate) {
        return new DescribedPredicate<>(description, predicate);
    }

    private record DescribedPredicate<T extends Component>(String description,
            Predicate<T> predicate) implements Predicate<T> {

        @Override
        public boolean test(T component) {
            return predicate.test(component);
        }

        @Override
        public String toString() {
            return description;
        }
    }
}
