/**
 * Copyright 2006 OCLC Online Computer Library Center Licensed under the Apache
 * License, Version 2.0 (the "License"); you may not use this file except in
 * compliance with the License. You may obtain a copy of the License at
 * http://www.apache.org/licenses/LICENSE-2.0 Unless required by applicable law or
 * agreed to in writing, software distributed under the License is distributed on
 * an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and
 * limitations under the License.
 */
package ORG.oclc.oai.server.verb;

import java.io.StringReader;
import java.io.StringWriter;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URI;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TimeZone;
import java.util.regex.Pattern;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.stream.StreamResult;
import javax.xml.transform.stream.StreamSource;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import ORG.oclc.oai.server.catalog.AbstractCatalog;
import ORG.oclc.oai.util.OAIUtil;
import de.fiz_karlsruhe.FormatRegistry;
import de.fiz_karlsruhe.OaiRuntimeException;

/**
 * ServerVerb is the parent class for each of the server-side OAI verbs.
 *
 * @author Jefffrey A. Young, OCLC Online Computer Library Center
 * @author Stefan Hofmann, FIZ Karlsruhe - Leibniz-Institut fuer Informationsinfrastruktur GmbH
 */
public abstract class ServerVerb {
    protected final static Logger LOGGER = LogManager.getLogger(ServerVerb.class);
    private int statusCode = HttpServletResponse.SC_OK; // http status
    private String message = null; // http response message

    /**
     * Complete XML response String
     */
    protected String xmlText = null;

    /**
     * Constructor
     */
    protected ServerVerb() { }

    public static void init(Properties properties) throws Exception {}

    /**
     * initialize the Verb from the specified xml text
     *
     * @param xmlText complete XML response string
     */
    protected void init(String xmlText) {
        LOGGER.info("ServerVerb.init: xmlText={}", xmlText);
        this.xmlText = xmlText;
    }

    /**
     * Server-side verb constructor
     *
     * @param xmlText complete XML response string
     */
    public ServerVerb(String xmlText) {
        init(xmlText);
    }

    /**
     * Retrieve the http status code
     *
     * @return the http status code;
     */
    public int getStatus() { return statusCode; }

    /**
     * Retrieve the http status message
     *
     * @return the http status message;
     */
    public String getMessage() { return message; }

    /**
     * set the http status code and message
     *
     * @param statusCode the http status code
     * @param message the http status message
     */
    protected void setError(int statusCode, String message) {
        this.statusCode = statusCode;
        this.message = message;
    }

    /**
     * Create an OAI response date from the specified date
     *
     * @param date the date to be transformed to an OAI response date
     * @return a String representation of the OAI response Date.
     */
    public static String createResponseDate(Date date) {
        StringBuilder sb = new StringBuilder();
        SimpleDateFormat formatter = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'");
        TimeZone tz = TimeZone.getTimeZone("UTC");
        formatter.setTimeZone(tz);
        sb.append(formatter.format(date));
        return sb.toString();
    }

    /**
     * The repository's baseURL, XML-encoded so it can be appended to the response as is.
     * Uses the configured OAIHandler.baseURL, which OAIHandler requires at startup. The fallback
     * to the request URL only remains for callers outside OAIHandler (unit tests): it contains
     * the client-supplied Host header and therefore must never reach the response unencoded.
     *
     * @param properties the OAIHandler properties
     * @param request the servlet request
     * @return the XML-encoded baseURL
     */
    protected static String getXmlEncodedBaseURL(Properties properties, HttpServletRequest request) {
        String baseURL = properties == null ? null : properties.getProperty("OAIHandler.baseURL");
        if (baseURL == null) {
            baseURL = request.getRequestURL().toString();
        }
        return OAIUtil.xmlEncode(baseURL);
    }

    /**
     * Build the OAI-PMH &lt;request&gt; element. Every echoed parameter value is XML-encoded:
     * they are client input, and an unencoded value lets a client inject markup into the response.
     *
     * @param request the servlet request
     * @param validParamNames the parameters to echo
     * @param xmlEncodedBaseURL the baseURL, already XML-encoded (see getXmlEncodedBaseURL)
     * @return the &lt;request&gt; element
     */
    protected static String getRequestElement(HttpServletRequest request,
            List validParamNames,
            String xmlEncodedBaseURL) {
      StringBuilder sb = new StringBuilder();
        sb.append("<request");
        Enumeration params = request.getParameterNames();
        while (params.hasMoreElements()) {
            String name = (String)params.nextElement();
            if (validParamNames.contains(name)) {
                String value = request.getParameter(name);
                if (value != null && value.length() > 0) {
                    sb.append(" ");
                    sb.append(name);
                    sb.append("=\"");
                    sb.append(OAIUtil.xmlEncode(value));
                    sb.append("\"");
                }
            }
        }
        sb.append(">");
        sb.append(xmlEncodedBaseURL);
        sb.append("</request>");
        return sb.toString();
    }

    /** Builds the content of a response: the verb container, e.g. &lt;Identify&gt;...&lt;/Identify&gt;. */
    @FunctionalInterface
    protected interface ResponseContent {
        String build() throws Exception;
    }

    /**
     * The one way a verb builds its response: the content is built first, and only then is
     * the &lt;request&gt; element written, because its form depends on the outcome. For
     * badArgument it holds the base URL only, without attributes (OAI-PMH 3.2); in all other
     * cases it echoes the arguments. The responseDate is taken before the content is built.
     *
     * @param properties the OAIHandler properties
     * @param request the servlet request
     * @param validParamNames the arguments to echo in the request element
     * @param withExtraXmlns whether OAIHandler.extraXmlns is added to the root element
     * @param content builds the verb container; throws the OAI exception to report instead
     * @return the complete OAI-PMH response
     * @exception OAIInternalServerError signals an http status code 500 problem
     */
    protected static String buildResponse(Properties properties,
            HttpServletRequest request,
            List validParamNames,
            boolean withExtraXmlns,
            ResponseContent content) throws OAIInternalServerError {
        String baseURL = getXmlEncodedBaseURL(properties, request);
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" ?>");
        sb.append("<OAI-PMH xmlns=\"http://www.openarchives.org/OAI/2.0/\"");
        sb.append(" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\"");
        String extraXmlns = withExtraXmlns && properties != null
                ? properties.getProperty("OAIHandler.extraXmlns") : null;
        if (extraXmlns != null) {
            sb.append(" ").append(extraXmlns);
        }
        sb.append(" xsi:schemaLocation=\"http://www.openarchives.org/OAI/2.0/");
        sb.append(" http://www.openarchives.org/OAI/2.0/OAI-PMH.xsd\">");
        sb.append("<responseDate>");
        sb.append(createResponseDate(new Date()));
        sb.append("</responseDate>");
        try {
            String verbContainer = content.build();
            sb.append(getRequestElement(request, validParamNames, baseURL));
            sb.append(verbContainer);
        } catch (BadArgumentException e) {
            LOGGER.debug(e.getMessage(), e);
            sb.append("<request>").append(baseURL).append("</request>");
            sb.append(e.getMessage());
        } catch (BadResumptionTokenException | CannotDisseminateFormatException | IdDoesNotExistException
                | NoItemsMatchException | NoMetadataFormatsException | NoSetHierarchyException e) {
            LOGGER.debug(e.getMessage(), e);
            sb.append(getRequestElement(request, validParamNames, baseURL));
            sb.append(e.getMessage());
        } catch (OAIInternalServerError | RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new OaiRuntimeException(e);
        }
        sb.append("</OAI-PMH>");
        return sb.toString();
    }

    /**
     * The from and until arguments of a list request, expanded to the granularity of the
     * repository. A missing argument becomes the earliest or latest possible date.
     *
     * @return from at index 0, until at index 1
     * @exception BadArgumentException a value is no legal date, the granularities differ,
     * or from is later than until
     */
    protected static String[] getDateRange(HttpServletRequest request, AbstractCatalog catalog)
            throws BadArgumentException {
        List<String> problems = new ArrayList<>();
        String[] dateRange = getDateRange(request, catalog, problems);
        if (dateRange == null) {
            throw new BadArgumentException(problems, null);
        }
        return dateRange;
    }

    /**
     * As getDateRange, but every problem is added to the given list instead of being thrown,
     * so that it can be reported together with the other errors of the request.
     *
     * @return from at index 0, until at index 1, or null if a problem was added
     */
    protected static String[] getDateRange(HttpServletRequest request, AbstractCatalog catalog,
            List<String> problems) {
        String from = emptyToNull(request.getParameter("from"));
        String until = emptyToNull(request.getParameter("until"));
        String finestFrom = toFinest(catalog, "from", from, problems);
        String finestUntil = toFinest(catalog, "until", until, problems);
        if (finestFrom == null || finestUntil == null) {
            return null;
        }
        if (from != null && until != null && from.length() != until.length()) {
            problems.add("The arguments 'from' and 'until' have different granularities.");
            return null;
        }
        if (finestFrom.compareTo(finestUntil) > 0) {
            problems.add("The 'from' date is later than the 'until' date.");
            return null;
        }
        return new String[] { finestFrom, finestUntil };
    }

    private static String toFinest(AbstractCatalog catalog, String name, String value, List<String> problems) {
        try {
            if ("from".equals(name)) {
                return catalog.toFinestFrom(value == null ? "0001-01-01" : value);
            }
            return catalog.toFinestUntil(value == null ? "9999-12-31" : value);
        } catch (BadArgumentException e) {
            problems.add("The value of the argument '" + name
                    + "' is not a legal date (YYYY-MM-DD or YYYY-MM-DDThh:mm:ssZ).");
            return null;
        }
    }

    protected static String emptyToNull(String value) {
        return value == null || value.isEmpty() ? null : value;
    }

    /**
     * Append the resumptionToken element of a list response.
     *
     * @param sb the response under construction
     * @param resumptionMap the token and its attributes, or null if the list is complete
     * @param oldResumptionToken the token of the request, or null for an initial request
     */
    protected static void appendResumptionToken(StringBuilder sb, Map resumptionMap, String oldResumptionToken) {
        if (resumptionMap != null) {
            String completeListSize = (String) resumptionMap.get("completeListSize");
            String cursor = (String) resumptionMap.get("cursor");
            String resumptionToken = (String) resumptionMap.get("resumptionToken");
            sb.append("<resumptionToken");
            if (completeListSize != null) {
                sb.append(" completeListSize=\"").append(completeListSize).append("\"");
            }
            if (cursor != null) {
                sb.append(" cursor=\"").append(cursor).append("\"");
            }
            sb.append(">");
            if (resumptionToken != null) {
                sb.append(OAIUtil.xmlEncode(resumptionToken));
            }
            sb.append("</resumptionToken>");
        } else if (oldResumptionToken != null) {
            // the response that completes the list carries an empty token (OAI-PMH 3.5)
            sb.append("<resumptionToken />");
        }
    }

    protected static boolean hasBadArguments(HttpServletRequest request,
            Iterator requiredParamNames,
            List validParamNames,
            AbstractCatalog catalog) {
        return !findBadArguments(request, requiredParamNames, validParamNames, catalog).isEmpty();
    }

    /** Argument names that are echoed in an error text; any other name is client input we do not repeat. */
    private static final Pattern ECHOABLE_NAME = Pattern.compile("[A-Za-z0-9_.-]{1,64}");

    /**
     * The longest value an argument may have. Every identifier, setSpec, metadataPrefix and
     * date of a repository is far shorter. Without a limit a client could send megabytes in a
     * POST body, which would then be logged and sent on to the backend.
     */
    static final int MAX_ARGUMENT_LENGTH = 2048;

    /**
     * The longest resumptionToken. A token carries a searchMark of the backend next to the
     * arguments of the request, so it may be longer than any other value. The limit is what a
     * GET request can carry at all.
     */
    static final int MAX_RESUMPTION_TOKEN_LENGTH = 8192;

    /** The number of characters of a request value that are written to the log. */
    private static final int MAX_LOGGED_LENGTH = 200;

    static int maxLength(String argumentName) {
        return "resumptionToken".equals(argumentName) ? MAX_RESUMPTION_TOKEN_LENGTH : MAX_ARGUMENT_LENGTH;
    }

    /**
     * A request value as it is written to the log: cut off after 200 characters, so that a
     * value of any length costs one short log line.
     */
    public static String forLog(String value) {
        if (value == null || value.length() <= MAX_LOGGED_LENGTH) {
            return value;
        }
        return value.substring(0, MAX_LOGGED_LENGTH) + "... (" + value.length() + " characters)";
    }

    /**
     * Check the arguments of a request: required ones present, no unknown or repeated ones,
     * every value of legal length and syntax. All problems are collected, because a repository should
     * report all errors of a request (OAI-PMH 3.6).
     *
     * @return one plain-text sentence per problem; empty if the arguments are legal
     */
    protected static List<String> findBadArguments(HttpServletRequest request,
            Iterator requiredParamNames,
            List validParamNames,
            AbstractCatalog catalog) {
        Set<String> problems = new LinkedHashSet<>();
        while (requiredParamNames.hasNext()) {
            String name = (String)requiredParamNames.next();
            String value = request.getParameter(name);
            if (value == null || value.length() == 0) {
                problems.add("The required argument '" + name + "' is missing or empty.");
            }
        }
        Enumeration params = request.getParameterNames();
        while (params != null && params.hasMoreElements()) {
            String name = (String)params.nextElement();
            String[] values = request.getParameterValues(name);
            String argument = ECHOABLE_NAME.matcher(name).matches()
                    ? "The argument '" + name + "'" : "An argument with an illegal name";
            if (!validParamNames.contains(name)) {
                problems.add(argument + " is not allowed in this request.");
            } else if (values.length > 1) {
                problems.add(argument + " is repeated.");
            } else if (values.length == 1 && values[0].length() > maxLength(name)) {
                // checked before the syntax, so that the pattern never runs over a huge value
                problems.add("The value of the argument '" + name + "' is too long.");
            } else if (values.length == 1 && !catalog.isValidParam(values[0])) {
                problems.add(illegalSyntax(name));
            }
        }
        String identifier = request.getParameter("identifier");
        try {
            if (identifier != null && identifier.length() > 0 && identifier.length() <= MAX_ARGUMENT_LENGTH) {
                identifier = URLEncoder.encode(identifier, "UTF-8");
                new URI(identifier);
            }
        } catch (Exception e) {
            LOGGER.debug(e.getMessage(), e);
            problems.add(illegalSyntax("identifier"));
        }
        return new ArrayList<>(problems);
    }

    private static String illegalSyntax(String name) {
        return "The value of the argument '" + name + "' has an illegal syntax.";
    }

    /**
     * Report the argument errors of a request, all of them in one response. An unknown
     * metadataPrefix is an error that can be told without asking the database, so it is
     * reported together with the illegal arguments.
     *
     * @param problems the problems found so far, see findBadArguments and getDateRange
     * @param checkMetadataPrefix whether the request has a metadataPrefix argument to check
     * @exception BadArgumentException there is at least one problem
     * @exception CannotDisseminateFormatException the only error is an unknown metadataPrefix
     */
    protected static void throwArgumentErrors(List<String> problems, HttpServletRequest request,
            AbstractCatalog catalog, boolean checkMetadataPrefix)
            throws BadArgumentException, CannotDisseminateFormatException {
        CannotDisseminateFormatException unknownFormat = null;
        if (checkMetadataPrefix) {
            String metadataPrefix = request.getParameter("metadataPrefix");
            String[] values = request.getParameterValues("metadataPrefix");
            boolean repeated = values != null && values.length > 1;
            FormatRegistry formats = catalog.getFormatRegistry();
            if (metadataPrefix != null && !metadataPrefix.isEmpty() && !repeated
                    && catalog.isValidParam(metadataPrefix)
                    && formats != null && !formats.containsValue(metadataPrefix)) {
                unknownFormat = new CannotDisseminateFormatException(metadataPrefix);
            }
        }
        if (!problems.isEmpty()) {
            throw new BadArgumentException(problems, unknownFormat);
        }
        if (unknownFormat != null) {
            throw unknownFormat;
        }
    }

    /**
     * Get the complete XML response for the verb request
     *
     * @return the complete XML response for the verb request
     */
    public String toString() {
        return xmlText;
    }

    protected static String render(HttpServletResponse response, String contentType, String result,
            Transformer transformer) throws TransformerException {
        String renderedResult = null;
        if (transformer != null) { // render on the server
            response.setContentType("text/html; charset=UTF-8");
            StringReader stringReader = new StringReader(result);
            StreamSource streamSource = new StreamSource(stringReader);
            StringWriter stringWriter = new StringWriter();
            transformer.transform(streamSource, new StreamResult(stringWriter));
            renderedResult = stringWriter.toString();
        } else { // render on the client
            response.setContentType(contentType);
            renderedResult = result;
        }
        return renderedResult;
    }

    public static Map getVerbs() {
        HashMap serverVerbsMap = new HashMap();
        serverVerbsMap.put("ListRecords", ListRecords.class);
        serverVerbsMap.put("ListIdentifiers", ListIdentifiers.class);
        serverVerbsMap.put("GetRecord", GetRecord.class);
        serverVerbsMap.put("Identify", Identify.class);
        serverVerbsMap.put("ListMetadataFormats", ListMetadataFormats.class);
        serverVerbsMap.put("ListSets", ListSets.class);
        return serverVerbsMap;
    }

    public static Map getExtensionVerbs(Properties properties) {
        HashMap extensionVerbsMap = new HashMap();
        String propertyPrefix = "ExtensionVerbs.";
        Enumeration propNames = properties.propertyNames();
        while (propNames.hasMoreElements()) {
            String propertyName = (String)propNames.nextElement();
            if (propertyName.startsWith(propertyPrefix)) {
                String verb = propertyName.substring(propertyPrefix.length());
                String verbClassName = (String)properties.get(propertyName);
                LOGGER.debug("ExtensionVerb.getVerbs: verb={}", verb);
                LOGGER.debug("ExtensionVerb.verbClassName={}", verbClassName);
                
                try {
                    Class serverVerbClass = Class.forName(verbClassName);
                    Method init =
                        serverVerbClass.getMethod("init",
                                new Class[] {Properties.class});
                    invokeInit(init, properties);
                    extensionVerbsMap.put(verb, serverVerbClass);
                    LOGGER.debug("ExtensionVerb.getVerbs: " + verb + "=" + verbClassName);
                } catch (Exception e) {
                    LOGGER.error("ExtensionVerb: couldn't construct: " + verbClassName, e);
                }
            }
        }
        return extensionVerbsMap;
    }

    private static void invokeInit(Method init, Properties properties) throws IllegalAccessException {
        try {
            init.invoke(null, new Object[] {properties});
        } catch (InvocationTargetException e) {
            LOGGER.error(e.getMessage(), e);
            throw new OaiRuntimeException(e.getTargetException());
        }
    }
}
