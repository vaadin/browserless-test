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
package com.vaadin.flow.component.messages;

import tools.jackson.databind.node.ObjectNode;

import com.vaadin.browserless.ComponentTester;
import com.vaadin.browserless.Tests;
import com.vaadin.flow.internal.JacksonUtils;

/**
 * Tester for MessageInput components.
 *
 * @param <T>
 *            component type
 * @since 1.0
 */
@Tests(MessageInput.class)
public class MessageInputTester<T extends MessageInput>
        extends ComponentTester<T> {
    /**
     * Wrap given component for testing.
     *
     * @param component
     *            target component
     */
    public MessageInputTester(T component) {
        super(component);
    }

    /**
     * Send an input message through the MessageInput component.
     * <p>
     * The message is submitted the same way the browser submits it, so the
     * submit listeners receive an event that reports
     * {@code isFromClient() == true}. An empty message is not sent.
     *
     * @param message
     *            message from component
     * @throws IllegalStateException
     *             if the component is not usable, or if submitting is disabled
     *             with {@link MessageInput#setSubmitDisabled(boolean)}
     */
    public void send(String message) {
        ensureComponentIsUsable();
        if (getComponent().isSubmitDisabled()) {
            throw new IllegalStateException(
                    "Cannot send a message because submitting is disabled");
        }
        if (message == null || message.isEmpty()) {
            return;
        }
        ObjectNode eventData = JacksonUtils.createObjectNode();
        eventData.put("event.detail.value", message);
        fireDomEvent("submit", eventData);
    }
}
