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
package com.vaadin.browserless.mocks;

import jakarta.servlet.http.HttpSession;

import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;

/**
 * A live map of all attributes in this session. Modifications to the map will
 * be reflected to the session and vice versa.
 * <p>
 * For internal use only. May be renamed or removed in a future release.
 * 
 * @since 25.4
 */
public class SessionAttributeMap extends AbstractMap<String, Object> {

    private final HttpSession session;
    private final Set<Entry<String, Object>> entries;

    /**
     * Exposes the given session's attributes as a map.
     *
     * @param session
     *            the session to wrap
     */
    public SessionAttributeMap(HttpSession session) {
        this.session = session;
        this.entries = new SessionAttributeEntrySet(session);
    }

    @Override
    public Set<Entry<String, Object>> entrySet() {
        return entries;
    }

    @Override
    public Object get(Object key) {
        if (!(key instanceof String)) {
            return null;
        }
        return session.getAttribute((String) key);
    }

    @Override
    public Object put(String key, Object value) {
        Object old = session.getAttribute(key);
        session.setAttribute(key, value);
        return old;
    }

    @Override
    public Object remove(Object key) {
        if (!(key instanceof String)) {
            return null;
        }
        Object old = session.getAttribute((String) key);
        session.removeAttribute((String) key);
        return old;
    }

    @Override
    public boolean remove(Object key, Object value) {
        Object current = get(key);
        if (Objects.equals(current, value)) {
            remove(key);
            return true;
        }
        return false;
    }

    @Override
    public boolean isEmpty() {
        return !session.getAttributeNames().hasMoreElements();
    }

    @Override
    public boolean containsKey(Object key) {
        if (!(key instanceof String)) {
            return false;
        }
        return session.getAttribute((String) key) != null;
    }

    private static class SessionAttributeEntrySet
            extends AbstractSet<Entry<String, Object>> {
        private final HttpSession session;

        SessionAttributeEntrySet(HttpSession session) {
            this.session = session;
        }

        @Override
        public int size() {
            int count = 0;
            for (Iterator<String> it = listAttrNames(session).iterator(); it
                    .hasNext();) {
                it.next();
                count++;
            }
            return count;
        }

        @Override
        public boolean isEmpty() {
            return !session.getAttributeNames().hasMoreElements();
        }

        @Override
        public boolean add(Entry<String, Object> element) {
            boolean modified = !Objects.equals(
                    session.getAttribute(element.getKey()), element.getValue());
            if (modified) {
                session.setAttribute(element.getKey(), element.getValue());
            }
            return modified;
        }

        @Override
        public Iterator<Entry<String, Object>> iterator() {
            return new SessionAttributeEntrySetIterator(session);
        }

        @Override
        public boolean remove(Object element) {
            if (!(element instanceof Entry)) {
                return false;
            }
            Entry<?, ?> e = (Entry<?, ?>) element;
            if (contains(e)) {
                session.removeAttribute((String) e.getKey());
                return true;
            }
            return false;
        }

        @Override
        public boolean contains(Object element) {
            if (!(element instanceof Entry)) {
                return false;
            }
            Entry<?, ?> e = (Entry<?, ?>) element;
            return Objects.equals(session.getAttribute((String) e.getKey()),
                    e.getValue());
        }
    }

    private static class SessionAttributeEntrySetIterator
            implements Iterator<Entry<String, Object>> {
        private final HttpSession session;
        /**
         * Copy the attribute names, otherwise {@link #remove()} would throw
         * {@link java.util.ConcurrentModificationException}.
         */
        private final Iterator<String> attrNames;
        private String lastAttributeName;

        SessionAttributeEntrySetIterator(HttpSession session) {
            this.session = session;
            this.attrNames = listAttrNames(session).iterator();
        }

        @Override
        public boolean hasNext() {
            return attrNames.hasNext();
        }

        @Override
        public Entry<String, Object> next() {
            if (!hasNext()) {
                throw new NoSuchElementException();
            }
            lastAttributeName = attrNames.next();
            return new SimpleEntry<>(lastAttributeName,
                    session.getAttribute(lastAttributeName));
        }

        @Override
        public void remove() {
            if (lastAttributeName == null) {
                throw new IllegalStateException();
            }
            session.removeAttribute(lastAttributeName);
            lastAttributeName = null;
        }
    }

    private static List<String> listAttrNames(HttpSession session) {
        return new ArrayList<>(Collections.list(session.getAttributeNames()));
    }
}
