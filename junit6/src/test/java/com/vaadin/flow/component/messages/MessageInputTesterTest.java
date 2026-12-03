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

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.node.ObjectNode;

import com.vaadin.browserless.BrowserlessTest;
import com.vaadin.browserless.ViewPackages;
import com.vaadin.browserless.internal.BasicUtils;
import com.vaadin.flow.internal.JacksonUtils;
import com.vaadin.flow.router.RouteConfiguration;

@ViewPackages
class MessageInputTesterTest extends BrowserlessTest {

    MessagesView view;

    @BeforeEach
    void init() {
        RouteConfiguration.forApplicationScope()
                .setAnnotatedRoute(MessagesView.class);
        view = navigate(MessagesView.class);
    }

    @Test
    void emptyMessage_noEventIsFired() {
        AtomicReference<String> message = new AtomicReference<>();

        view.input.addSubmitListener(submitEvent -> message.compareAndSet(null,
                submitEvent.getValue()));

        final String testMessage = "";
        test(view.input).send(testMessage);
        Assertions.assertNull(message.get());
    }

    @Test
    void sendMessage_eventIsReceivedFromClient() {
        AtomicReference<MessageInput.SubmitEvent> event = new AtomicReference<>();

        view.input.addSubmitListener(
                submitEvent -> event.compareAndSet(null, submitEvent));

        final String testMessage = "Hello";
        test(view.input).send(testMessage);
        Assertions.assertEquals(testMessage, event.get().getValue());
        Assertions.assertTrue(event.get().isFromClient());
    }

    @Test
    void submitDisabled_throwsAndNoEventIsFired() {
        AtomicReference<String> message = new AtomicReference<>();

        view.input.addSubmitListener(submitEvent -> message.compareAndSet(null,
                submitEvent.getValue()));
        view.input.setSubmitDisabled(true);

        Assertions.assertThrows(IllegalStateException.class,
                () -> test(view.input).send("Hello"));
        Assertions.assertNull(message.get());
    }

    @Test
    void sendAfterIgnoredClientSubmit_eventIsReceived() {
        List<String> messages = new ArrayList<>();
        view.input.addSubmitListener(
                submitEvent -> messages.add(submitEvent.getValue()));

        // A browser submit that arrives while submitting is disabled is
        // ignored by the component
        view.input.setSubmitDisabled(true);
        ObjectNode eventData = JacksonUtils.createObjectNode();
        eventData.put("event.detail.value", "ignored");
        BasicUtils._fireDomEvent(view.input, "submit", eventData);
        view.input.setSubmitDisabled(false);

        test(view.input).send("Hello");
        Assertions.assertEquals(List.of("Hello"), messages);
    }

    @Test
    void disabledMessage_throwsException() {
        AtomicReference<String> message = new AtomicReference<>();

        view.input.addSubmitListener(submitEvent -> message.compareAndSet(null,
                submitEvent.getValue()));
        view.input.setEnabled(false);

        final String testMessage = "Hello";
        Assertions.assertThrows(IllegalStateException.class,
                () -> test(view.input).send(testMessage));
    }
}
