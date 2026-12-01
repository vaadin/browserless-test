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
package com.vaadin.flow.component.grid;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.vaadin.browserless.BrowserlessTest;
import com.vaadin.browserless.ViewPackages;
import com.vaadin.flow.component.Text;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.router.RouteConfiguration;

@ViewPackages
class GetTextCellRendererTest extends BrowserlessTest {

    RendererGridView view;
    GridTester<Grid<Person>, Person> grid_;

    @BeforeEach
    void init() {
        RouteConfiguration.forApplicationScope()
                .setAnnotatedRoute(RendererGridView.class);

        view = navigate(RendererGridView.class);
        grid_ = test(view.grid);
    }

    @Test
    void getCellText_componentRenderer_getTextRecursively() {
        Assertions.assertEquals(
                String.format("%s%s%d", view.first.getFirstName(),
                        view.first.getLastName(), view.first.getAge()),
                grid_.getCellText(0, 0));
    }

    @Test
    void getCellText_componentRenderer_leavesOutHiddenText() {
        view.grid.addComponentColumn(p -> {
            Span away = new Span("(away)");
            away.setVisible(false);
            Span attribute = new Span("[attr]");
            attribute.getElement().setAttribute("hidden", true);
            Span none = new Span("[none]");
            none.getStyle().set("display", "none");
            return new Span(new Span(p.getFirstName()), away, attribute, none);
        });

        Assertions.assertEquals(view.first.getFirstName(),
                grid_.getCellText(0, 3));
    }

    @Test
    void getCellText_invisibleCellComponent_getsEmptyString() {
        view.grid.addComponentColumn(p -> {
            Span span = new Span(p.getFirstName());
            span.setVisible(false);
            return span;
        });

        Assertions.assertEquals("", grid_.getCellText(0, 3));
    }

    @Test
    void getCellText_renderNull_getsEmptyString() {
        // a renderer that returns no component renders an empty cell: the
        // grid puts an empty text node in its place
        Assertions.assertEquals("", grid_.getCellText(0, 1));
    }

    @Test
    void getCellComponent_renderNull_getsTheEmptyTextTheGridRenders() {
        // the grid renders an empty text node where the renderer produced
        // nothing, so there is a component to hand out
        Assertions.assertInstanceOf(Text.class, grid_.getCellComponent(0, 1));
    }

    @Test
    void getCellText_nonTextComponent_getsEmptyString() {
        Assertions.assertTrue(grid_.getCellText(0, 2).isEmpty());
    }

}
