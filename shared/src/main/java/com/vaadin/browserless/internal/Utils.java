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

import jakarta.servlet.Servlet;
import jakarta.servlet.ServletContext;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.vaadin.browserless.mocks.MockHttpSession;
import com.vaadin.browserless.mocks.MockRequest;
import com.vaadin.browserless.mocks.MockResponse;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.internal.ReflectTools;
import com.vaadin.flow.router.HasErrorParameter;
import com.vaadin.flow.router.NotFoundException;
import com.vaadin.flow.server.VaadinContext;
import com.vaadin.flow.server.VaadinRequest;
import com.vaadin.flow.server.VaadinResponse;
import com.vaadin.flow.server.VaadinService;
import com.vaadin.flow.server.VaadinServletContext;
import com.vaadin.flow.server.VaadinServletRequest;
import com.vaadin.flow.server.VaadinServletResponse;
import com.vaadin.flow.server.VaadinSession;
import com.vaadin.flow.server.WrappedHttpSession;

/**
 * General-purpose utilities: serialization, string helpers, class lookup and
 * accessors for the current request, response and UI.
 * <p>
 * For internal use only. May be renamed or removed in a future release.
 * 
 * @since 25.4
 */
public final class Utils {

    private static final Pattern REGEX_WHITESPACE = Pattern.compile("\\s+");

    private static final Pattern URL_STRIPPED_CHARACTERS = Pattern
            .compile("^[\\x00-\\x20]+|[\\x00-\\x20]+$|[\\t\\n\\r]");

    // Characters the browser percent-encodes in a link but URI rejects
    private static final Pattern ILLEGAL_URI_CHARACTER = Pattern
            .compile("[\\x00-\\x20\"<>\\\\^`{|}\\x7F]");

    // A % that does not start an escape, which the browser keeps as is
    private static final Pattern LONE_PERCENT = Pattern
            .compile("%(?![0-9a-fA-F]{2})");

    // A URL scheme the browser parses as a special one, in which a backslash
    // before the query is read as a slash
    private static final Pattern SPECIAL_SCHEME = Pattern
            .compile("(?i)(?:https?|wss?|ftp|file):");

    private static final Pattern URL_SCHEME = Pattern
            .compile("[a-zA-Z][a-zA-Z0-9+.-]*:");

    private static final Pattern QUERY_OR_FRAGMENT = Pattern.compile("[?#]");

    // A URL with a scheme (https:, mailto:) or a protocol-relative one
    // (//host/path)
    private static final Pattern ABSOLUTE_URL = Pattern
            .compile(URL_SCHEME.pattern() + "|//");

    private static final Class<?> POLYMER_TEMPLATE_CLASS = findClass(
            "com.vaadin.flow.component.polymertemplate.PolymerTemplate");

    private Utils() {
    }

    /**
     * Serializes given object into a byte array using Java serialization.
     *
     * @param obj
     *            the object to serialize, not null.
     * @return the serialized form of the object.
     */
    public static byte[] serializeToBytes(Serializable obj) {
        try {
            ByteArrayOutputStream bout = new ByteArrayOutputStream();
            try (bout) {
                new ObjectOutputStream(bout).writeObject(obj);
            }
            return bout.toByteArray();
        } catch (IOException e) {
            throw sneakyThrow(e);
        }
    }

    /**
     * Deserializes an object from given byte array using Java serialization.
     *
     * @param bytes
     *            the serialized form, not null.
     * @param <T>
     *            the type of the deserialized object
     * @return the deserialized object.
     */
    @SuppressWarnings("unchecked")
    public static <T extends Serializable> T deserialize(byte[] bytes) {
        try {
            return (T) new ObjectInputStream(new ByteArrayInputStream(bytes))
                    .readObject();
        } catch (IOException | ClassNotFoundException e) {
            throw sneakyThrow(e);
        }
    }

    /**
     * Serializes given object and deserializes it back, returning the copy.
     *
     * @param obj
     *            the object to serialize, not null.
     * @param <T>
     *            the type of the object
     * @return a deserialized copy of the object.
     */
    public static <T extends Serializable> T serializeDeserialize(T obj) {
        return deserialize(serializeToBytes(obj));
    }

    /**
     * Returns the major JVM version, e.g. 6 for Java 1.6, 8 for Java 8, 11 for
     * Java 11 etc.
     *
     * @return the major JVM version.
     */
    public static int getJvmVersion() {
        return parseJvmVersion(System.getProperty("java.version"));
    }

    /**
     * Returns the major JVM version, 1 for 1.1, 2 for 1.2, 3 for 1.3, 4 for
     * 1.4, 5 for 1.5 etc.
     *
     * @param javaVersion
     *            the value of the {@code java.version} system property.
     * @return the major JVM version.
     */
    public static int parseJvmVersion(String javaVersion) {
        // taken from
        // https://stackoverflow.com/questions/2591083/getting-java-version-at-runtime
        String version = javaVersion.startsWith("1.") ? javaVersion.substring(2)
                : javaVersion;
        int end = 0;
        while (end < version.length()
                && Character.isDigit(version.charAt(end))) {
            end++;
        }
        return Integer.parseInt(version.substring(0, end));
    }

    /**
     * Splits given string by whitespaces, omitting blank parts.
     *
     * @param string
     *            the string to split, not null.
     * @return the non-blank parts.
     */
    public static List<String> splitByWhitespaces(String string) {
        List<String> result = new ArrayList<>();
        for (String part : REGEX_WHITESPACE.split(string, -1)) {
            if (!isBlank(part)) {
                result.add(part);
            }
        }
        return result;
    }

    /**
     * Checks whether given string contains any whitespace character.
     *
     * @param string
     *            the string to check, not null.
     * @return true if the string contains a whitespace character.
     */
    public static boolean containsWhitespace(String string) {
        for (int i = 0; i < string.length(); i++) {
            if (isWhitespace(string.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Resolves given link the way the browser does against the application's
     * base URL, i.e. the current request's origin and context path, and returns
     * the location within the application that it points to.
     * <p>
     * A relative link such as {@code view?a=b}, a root-relative one such as
     * {@code /view} and an absolute URL with the application's own origin all
     * stay in the application. The request's own URL and its scheme, server
     * name and server port both count as that origin. A link to another origin,
     * such as {@code https://example.com/view} or {@code //example.com/view}, a
     * link with another scheme, such as {@code mailto:...}, and a link outside
     * the context path leave it.
     * <p>
     * As in the browser, leading and trailing spaces and any tab or newline are
     * dropped first. A backslash before the query or fragment is read as a
     * slash in a link that is relative or has an {@code http:}, {@code https:},
     * {@code ws:}, {@code wss:}, {@code ftp:} or {@code file:} scheme.
     * {@code .} and {@code ..} segments are resolved, and a {@code ..} segment
     * above the root is dropped, and a percent-encoded dot counts as a dot.
     * Empty segments are then dropped, as the client-side router does for a
     * link it handles. Other characters that are not allowed in a URI, such as
     * a space, are percent-encoded. A {@code [} or {@code ]} outside the host
     * is kept as is, and so is a {@code %} that does not start an escape. In
     * the query string, a lone {@code %} it makes navigating to the location
     * fail, as the server fails to decode it. A link that is still not a valid
     * URI is returned with only the dropped characters and backslashes changed
     * if it is relative, and leaves the application if it has a scheme or
     * starts with {@code //}.
     *
     * @param url
     *            the link to resolve, not null.
     * @return the location relative to the application root, with the query
     *         string and the fragment (dropped for a link to the root, which
     *         includes a fragment-only link), or an empty optional if following
     *         the link leaves the application.
     */
    public static Optional<String> toApplicationLocation(String url) {
        VaadinServletRequest request = (VaadinServletRequest) getCurrentRequest();
        URI requestUrl = URI.create(request.getRequestURL().toString());
        String basePath = request.getContextPath() + "/";
        String rewritten = rewriteLikeBrowser(url);
        // URI rejects a lone %, and a [ or ] outside the authority, which the
        // browser keeps as is: characters the link does not contain stand in
        // for them while the link is resolved
        char lonePercent = findUnusedCharacter(rewritten, '\uE000');
        char openingBracket = findUnusedCharacter(rewritten,
                (char) (lonePercent + 1));
        char closingBracket = findUnusedCharacter(rewritten,
                (char) (openingBracket + 1));
        URI link;
        try {
            int authorityEnd = findAuthorityEnd(rewritten);
            String parsable = rewritten.substring(0, authorityEnd) + rewritten
                    .substring(authorityEnd).replace('[', openingBracket)
                    .replace(']', closingBracket);
            parsable = LONE_PERCENT.matcher(parsable)
                    .replaceAll(String.valueOf(lonePercent));
            link = new URI(encodeIllegalCharacters(parsable));
        } catch (URISyntaxException e) {
            return ABSOLUTE_URL.matcher(rewritten).lookingAt()
                    ? Optional.empty()
                    : Optional.of(rewritten);
        }
        URI target = requestUrl.resolve(basePath).resolve(link);
        // URI keeps a ".." above the root, and drops empty segments before it
        // resolves dot segments, so "a//../b" would become "b" instead of the
        // browser's "a/b": the path is resolved separately
        String path = resolvePath(basePath, link);
        // The mocked request reports its origin both as the request URL and
        // as scheme, server name and port, which differ: either one is the
        // application's own origin
        boolean sameOrigin = hasOrigin(target, requestUrl.getScheme(),
                requestUrl.getHost(), getPort(requestUrl))
                || hasOrigin(target, request.getScheme(),
                        request.getServerName(), request.getServerPort());
        if (!sameOrigin || path == null || !(path + "/").startsWith(basePath)) {
            return Optional.empty();
        }
        String location = path.length() > basePath.length()
                ? path.substring(basePath.length())
                : "";
        if (target.getRawQuery() != null) {
            location += "?" + target.getRawQuery();
        }
        // The browser resolves a link against the base URL, so a
        // fragment-only link goes to the root. MockedUI.navigate reads an
        // empty path with a fragment as "stay on the current view", so a link
        // to the root drops its fragment.
        if (target.getRawFragment() != null && !location.isEmpty()) {
            location += "#" + target.getRawFragment();
        }
        return Optional.of(location.replace(lonePercent, '%')
                .replace(openingBracket, '[').replace(closingBracket, ']'));
    }

    /**
     * Performs the external navigation for a link that the client-side router
     * does not handle, the way the browser does, and tells whether the link was
     * one.
     * <p>
     * A link that opens in another window, i.e. with a target other than
     * {@code _self}, is opened there. A router-ignored link, or one that leaves
     * the application (see {@link #toApplicationLocation(String)}), is loaded
     * as a full page. {@link MockPage} records both as an external navigation,
     * and the current view stays as it is. The link's scheme is not checked
     * against the schemes Flow considers safe, as the browser follows any href
     * the component accepted. Any other link is left to the router, and this
     * method does nothing.
     *
     * @param url
     *            the link to follow, not null.
     * @param target
     *            the window the link opens in, or null for the current one.
     * @param routerIgnore
     *            whether the link is marked to be ignored by the router.
     * @return true if the link was an external navigation and has been
     *         performed, false if the router has to handle it.
     */
    public static boolean handleExternalNavigation(String url, String target,
            boolean routerIgnore) {
        UI ui = getCurrentUI();
        if (target != null && !target.isEmpty()
                && !"_self".equalsIgnoreCase(target)) {
            ui.getPage().openUnsafe(url, target);
            return true;
        }
        if (routerIgnore || toApplicationLocation(url).isEmpty()) {
            ui.getPage().openUnsafe(url, "_self");
            return true;
        }
        return false;
    }

    private static String rewriteLikeBrowser(String url) {
        // As the browser's URL parser, drop leading and trailing spaces and
        // control characters, and any tab or newline, and read a backslash
        // before the query of a special or relative URL as a slash
        String stripped = URL_STRIPPED_CHARACTERS.matcher(url).replaceAll("");
        if (SPECIAL_SCHEME.matcher(stripped).lookingAt()
                || !URL_SCHEME.matcher(stripped).lookingAt()) {
            Matcher queryOrFragment = QUERY_OR_FRAGMENT.matcher(stripped);
            int end = queryOrFragment.find() ? queryOrFragment.start()
                    : stripped.length();
            return stripped.substring(0, end).replace('\\', '/')
                    + stripped.substring(end);
        }
        return stripped;
    }

    private static String resolvePath(String basePath, URI link) {
        if (link.isOpaque()) {
            return null;
        }
        String path = link.getRawPath();
        if (link.getScheme() != null || link.getRawAuthority() != null) {
            path = path.isEmpty() ? "/" : path;
        } else if (path.isEmpty()) {
            path = basePath;
        } else if (!path.startsWith("/")) {
            path = basePath + path;
        }
        return removeDotSegments(path);
    }

    // Resolves "." and ".." segments of an absolute path as the browser
    // does, with a ".." above the root dropped and a percent-encoded dot
    // counted as a dot. Then drops empty segments, as the client-side router
    // does for a link it handles
    private static String removeDotSegments(String path) {
        String[] segments = path.split("/", -1);
        Deque<String> output = new ArrayDeque<>();
        for (int i = 1; i < segments.length; i++) {
            String segment = segments[i].toLowerCase(Locale.ROOT).replace("%2e",
                    ".");
            boolean last = i == segments.length - 1;
            if (segment.equals("..")) {
                output.pollLast();
                if (last) {
                    output.add("");
                }
            } else if (segment.equals(".")) {
                if (last) {
                    output.add("");
                }
            } else {
                output.add(segments[i]);
            }
        }
        return ("/" + String.join("/", output)).replaceAll("/{2,}", "/");
    }

    // The index where the authority of a link with one, such as
    // "https://host" or "//host", ends, or 0 for a link without one
    private static int findAuthorityEnd(String url) {
        Matcher scheme = URL_SCHEME.matcher(url);
        int start = scheme.lookingAt() ? scheme.end() : 0;
        if (!url.startsWith("//", start)) {
            return 0;
        }
        int end = start + 2;
        while (end < url.length() && "/?#".indexOf(url.charAt(end)) == -1) {
            end++;
        }
        return end;
    }

    private static char findUnusedCharacter(String string, char from) {
        // A private-use character, which URI accepts in a path, query or
        // fragment as is
        char candidate = from;
        while (string.indexOf(candidate) != -1) {
            candidate++;
        }
        return candidate;
    }

    private static String encodeIllegalCharacters(String url) {
        return ILLEGAL_URI_CHARACTER.matcher(url).replaceAll(
                match -> "%%%02X".formatted((int) match.group().charAt(0)));
    }

    private static boolean hasOrigin(URI uri, String scheme, String host,
            int port) {
        return scheme.equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                && uri.getHost().equalsIgnoreCase(host) && getPort(uri) == port;
    }

    private static int getPort(URI uri) {
        if (uri.getPort() != -1) {
            return uri.getPort();
        }
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    /**
     * Shortens given string to at most {@code maxLength} characters, ending it
     * with {@code ellipsize} if it had to be shortened.
     *
     * @param string
     *            the string to shorten, not null.
     * @param maxLength
     *            the maximum length of the result.
     * @param ellipsize
     *            the suffix to append to a shortened string, e.g.
     *            {@code "..."}.
     * @return the possibly shortened string.
     */
    public static String ellipsize(String string, int maxLength,
            String ellipsize) {
        if (maxLength < ellipsize.length()) {
            throw new IllegalArgumentException(
                    "maxLength must be at least the size of ellipsize "
                            + ellipsize + " but it was " + maxLength);
        }
        if (string.length() <= maxLength
                || string.length() <= ellipsize.length()) {
            return string;
        }
        return string.substring(0, maxLength - ellipsize.length()) + ellipsize;
    }

    /**
     * For a class implementing the {@link HasErrorParameter} interface,
     * determines the type of the exception handled (the type of {@code T}).
     * Returns null if the Class doesn't implement the {@link HasErrorParameter}
     * interface.
     *
     * @param clazz
     *            the class to inspect, not null.
     * @return the handled exception type, or null.
     */
    public static Class<?> getErrorParameterType(Class<?> clazz) {
        return ReflectTools.getGenericInterfaceType(clazz,
                HasErrorParameter.class);
    }

    /**
     * Checks whether given class is an error view handling
     * {@link NotFoundException}.
     *
     * @param clazz
     *            the class to inspect, not null.
     * @return true if the class handles {@link NotFoundException}.
     */
    public static boolean isRouteNotFound(Class<?> clazz) {
        return getErrorParameterType(clazz) == NotFoundException.class;
    }

    /**
     * Returns {@link VaadinService#getCurrentRequest()}; fails with an
     * informative error message if there is no current request.
     *
     * @return the current request, not null.
     */
    public static VaadinRequest getCurrentRequest() {
        VaadinRequest request = VaadinService.getCurrentRequest();
        if (request == null) {
            throw new IllegalStateException(
                    "No current request. Have you called MockVaadin.setup()?");
        }
        return request;
    }

    /**
     * Returns {@link VaadinService#getCurrentResponse()}; fails with an
     * informative error message if there is no current response.
     *
     * @return the current response, not null.
     */
    public static VaadinResponse getCurrentResponse() {
        VaadinResponse response = VaadinService.getCurrentResponse();
        if (response == null) {
            throw new IllegalStateException(
                    "No current response. Have you called MockVaadin.setup()?");
        }
        return response;
    }

    /**
     * Returns the {@link UI#getCurrent()}; fails with informative error message
     * if the UI.getCurrent() is null.
     *
     * @return the current UI, not null.
     */
    public static UI getCurrentUI() {
        UI ui = UI.getCurrent();
        if (ui == null) {
            throw new IllegalStateException(
                    "UI.getCurrent() is null. Have you called MockVaadin.setup()?");
        }
        return ui;
    }

    /**
     * Retrieves the mock request which backs up given {@link VaadinRequest}.
     *
     * <pre>
     * Utils.getMock(Utils.getCurrentRequest())
     *         .addCookie(new Cookie("foo", "bar"));
     * </pre>
     *
     * @param request
     *            the Vaadin request, not null.
     * @return the backing mock request.
     */
    public static MockRequest getMock(VaadinRequest request) {
        return (MockRequest) ((VaadinServletRequest) request).getRequest();
    }

    /**
     * Retrieves the mock response which backs up given {@link VaadinResponse}.
     *
     * <pre>
     * Utils.getMock(Utils.getCurrentResponse()).getCookie("foo").getValue();
     * </pre>
     *
     * @param response
     *            the Vaadin response, not null.
     * @return the backing mock response.
     */
    public static MockResponse getMock(VaadinResponse response) {
        return (MockResponse) ((VaadinServletResponse) response).getResponse();
    }

    /**
     * Retrieves the mock session which backs up given {@link VaadinSession}.
     *
     * <pre>
     * Utils.getMock(VaadinSession.getCurrent())
     * </pre>
     *
     * @param session
     *            the Vaadin session, not null.
     * @return the backing mock HTTP session.
     */
    public static MockHttpSession getMock(VaadinSession session) {
        return (MockHttpSession) ((WrappedHttpSession) session.getSession())
                .getHttpSession();
    }

    /**
     * Returns the servlet context which backs up given {@link VaadinContext}.
     *
     * @param context
     *            the Vaadin context, not null.
     * @return the backing servlet context.
     */
    public static ServletContext getServletContext(VaadinContext context) {
        return ((VaadinServletContext) context).getContext();
    }

    /**
     * Checks whether given servlet has been initialized.
     *
     * @param servlet
     *            the servlet, not null.
     * @return true if the servlet has a servlet config.
     */
    public static boolean isInitialized(Servlet servlet) {
        return servlet.getServletConfig() != null;
    }

    /**
     * Checks whether given class overrides {@link Object#toString()}.
     *
     * @param clazz
     *            the class to inspect, not null.
     * @return true if {@code toString()} is not declared by {@link Object}.
     */
    public static boolean hasCustomToString(Class<?> clazz) {
        try {
            return clazz.getMethod("toString")
                    .getDeclaringClass() != Object.class;
        } catch (NoSuchMethodException e) {
            throw sneakyThrow(e);
        }
    }

    /**
     * Returns the {@code PolymerTemplate} class, or null if it's not on the
     * classpath.
     *
     * @return the {@code PolymerTemplate} class, or null.
     */
    public static Class<?> getPolymerTemplateClass() {
        return POLYMER_TEMPLATE_CLASS;
    }

    /**
     * Checks whether the {@code PolymerTemplate} class is on the classpath.
     *
     * @return true if Polymer templates are available.
     */
    public static boolean hasPolymerTemplates() {
        return POLYMER_TEMPLATE_CLASS != null;
    }

    /**
     * Looks up a class by name, first via {@link Class#forName(String)} and
     * then via the context class loader.
     *
     * @param className
     *            the fully qualified class name, not null.
     * @return the class, or null if it can't be found.
     */
    public static Class<?> findClass(String className) {
        try {
            return Class.forName(className);
        } catch (ClassNotFoundException ex) {
            try {
                return Class.forName(className, true,
                        Thread.currentThread().getContextClassLoader());
            } catch (ClassNotFoundException ex2) {
                return null;
            }
        }
    }

    /**
     * Looks up a class by name like {@link #findClass(String)}, but fails if
     * the class can't be found.
     *
     * @param className
     *            the fully qualified class name, not null.
     * @return the class, not null.
     * @throws ClassNotFoundException
     *             if the class can't be found.
     */
    public static Class<?> findClassOrThrow(String className)
            throws ClassNotFoundException {
        Class<?> clazz = findClass(className);
        if (clazz == null) {
            throw new ClassNotFoundException(className);
        }
        return clazz;
    }

    /**
     * Loads a class found by a classpath scan without initializing it, through
     * the thread context class loader and then the class loader of this class,
     * and checks that it is assignable to the given type. Unlike
     * {@link #findClass(String)}, the context class loader is asked first, so
     * that an application class is loaded by the application's class loader.
     *
     * @param <T>
     *            the type the class must be assignable to
     * @param className
     *            the fully qualified name of the class, not null.
     * @param superType
     *            the type the class must be assignable to, not null.
     * @return the loaded class, not null.
     * @throws IllegalArgumentException
     *             if the class cannot be loaded or is not assignable to the
     *             given type.
     */
    public static <T> Class<? extends T> loadClass(String className,
            Class<T> superType) {
        Class<?> clazz = null;
        // Kept so that a class the context class loader found but could not
        // link is not reported only as missing
        LinkageError contextLoaderLinkageError = null;
        ClassLoader contextClassLoader = Thread.currentThread()
                .getContextClassLoader();
        if (contextClassLoader != null) {
            try {
                clazz = Class.forName(className, false, contextClassLoader);
            } catch (ClassNotFoundException e) {
                // fall back to the class loader of this class
            } catch (LinkageError e) {
                contextLoaderLinkageError = e;
            }
        }
        if (clazz == null) {
            try {
                clazz = Class.forName(className, false,
                        Utils.class.getClassLoader());
            } catch (ClassNotFoundException | LinkageError e) {
                IllegalArgumentException failure = new IllegalArgumentException(
                        "Could not load class " + className, e);
                if (contextLoaderLinkageError != null) {
                    failure.addSuppressed(contextLoaderLinkageError);
                }
                throw failure;
            }
        }
        if (!superType.isAssignableFrom(clazz)) {
            throw new IllegalArgumentException("Class " + className
                    + " is not assignable to " + superType.getName());
        }
        return clazz.asSubclass(superType);
    }

    /**
     * Checks whether given component is a {@code PolymerTemplate}.
     */
    static boolean isPolymerTemplate(Component component) {
        Class<?> polymerTemplateClass = getPolymerTemplateClass();
        return polymerTemplateClass != null
                && polymerTemplateClass.isAssignableFrom(component.getClass());
    }

    /**
     * Removes leading and trailing whitespace from given string, using the same
     * definition as Kotlin's {@code String.trim()}, which also treats
     * non-breaking spaces as whitespace.
     *
     * @param string
     *            the string to trim, not null.
     * @return the trimmed string.
     */
    static String trim(String string) {
        int start = 0;
        int end = string.length();
        while (start < end && isWhitespace(string.charAt(start))) {
            start++;
        }
        while (end > start && isWhitespace(string.charAt(end - 1))) {
            end--;
        }
        return string.substring(start, end);
    }

    /**
     * Checks whether given character is a whitespace, using the same definition
     * as Kotlin's {@code Char.isWhitespace()}.
     */
    static boolean isWhitespace(char ch) {
        return Character.isWhitespace(ch) || Character.isSpaceChar(ch);
    }

    /**
     * Checks whether given string is null, empty or consists solely of
     * whitespace characters, using the same definition as Kotlin's
     * {@code CharSequence.isNullOrBlank()}.
     */
    static boolean isBlank(CharSequence string) {
        if (string == null) {
            return true;
        }
        for (int i = 0; i < string.length(); i++) {
            if (!isWhitespace(string.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    /**
     * Rethrows given checked exception without declaring it, the same way
     * Kotlin code propagates checked exceptions.
     *
     * @param e
     *            the exception to rethrow
     * @param <E>
     *            the type the compiler is told is thrown
     * @return never returns; declared so callers can write
     *         {@code throw sneakyThrow(e)}
     * @throws E
     *             always, as {@code e}
     */
    @SuppressWarnings("unchecked")
    public static <E extends Throwable> RuntimeException sneakyThrow(
            Throwable e) throws E {
        throw (E) e;
    }
}
