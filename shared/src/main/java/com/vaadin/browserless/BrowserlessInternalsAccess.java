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

import com.vaadin.browserless.internal.BrowserlessInternals;
import com.vaadin.flow.component.UI;

/**
 * Implements {@link BrowserlessInternals.Access} with the package-private
 * members of this package. Installed by {@link BaseBrowserlessTest}.
 */
final class BrowserlessInternalsAccess implements BrowserlessInternals.Access {

    @Override
    public void setResolvedConfiguration(BaseBrowserlessTest test,
            BrowserlessConfiguration configuration, boolean classScoped) {
        test.setResolvedConfiguration(configuration, classScoped);
    }

    @Override
    public void initVaadinEnvironment(BaseBrowserlessTest test) {
        test.initVaadinEnvironment();
    }

    @Override
    public void cleanVaadinEnvironment(BaseBrowserlessTest test) {
        test.cleanVaadinEnvironment();
    }

    @Override
    public void runRemainingTasks(TestSignalEnvironment environment) {
        environment.runRemainingTasks();
    }

    @Override
    public ExecutedJavaScript getUICapture(UI ui) {
        return JavaScriptDispatcher.getUICapture(ui);
    }
}
