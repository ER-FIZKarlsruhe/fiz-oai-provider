/*
 * Copyright 2026 FIZ Karlsruhe - Leibniz-Institut fuer Informationsinfrastruktur GmbH
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package ORG.oclc.oai.server.verb;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.StringReader;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TimeZone;

import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.stream.StreamSource;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.junit.Test;

import ORG.oclc.oai.server.catalog.AbstractCatalog;

public class ServerVerbTest {

  @Test
  public void createResponseDateFormatsInUtc() {
    Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
    calendar.clear();
    calendar.set(2020, Calendar.MARCH, 15, 13, 30, 45);

    String responseDate = ServerVerb.createResponseDate(calendar.getTime());

    assertEquals("2020-03-15T13:30:45Z", responseDate);
  }

  @Test
  public void getVerbsListsAllStandardOaiVerbs() {
    Map verbs = ServerVerb.getVerbs();

    assertEquals(GetRecord.class, verbs.get("GetRecord"));
    assertEquals(Identify.class, verbs.get("Identify"));
    assertEquals(ListIdentifiers.class, verbs.get("ListIdentifiers"));
    assertEquals(ListMetadataFormats.class, verbs.get("ListMetadataFormats"));
    assertEquals(ListRecords.class, verbs.get("ListRecords"));
    assertEquals(ListSets.class, verbs.get("ListSets"));
    assertEquals(6, verbs.size());
  }

  @Test
  public void getExtensionVerbsReturnsEmptyMapWhenNoneAreConfigured() {
    Properties properties = new Properties();

    Map extensionVerbs = ServerVerb.getExtensionVerbs(properties);

    assertTrue(extensionVerbs.isEmpty());
  }

  @Test
  public void getExtensionVerbsSkipsEntriesThatCannotBeLoaded() {
    Properties properties = new Properties();
    properties.setProperty("ExtensionVerbs.Bogus", "this.class.does.not.Exist");

    Map extensionVerbs = ServerVerb.getExtensionVerbs(properties);

    assertTrue(extensionVerbs.isEmpty());
  }

  @Test
  public void getRequestElementRendersValidParamsAndOmitsUnknownOnes() {
    HttpServletRequest request = mock(HttpServletRequest.class);
    when(request.getParameterNames()).thenReturn(enumerationOf("verb", "metadataPrefix", "unknownParam"));
    when(request.getParameter("verb")).thenReturn("ListRecords");
    when(request.getParameter("metadataPrefix")).thenReturn("oai_dc");
    List validParamNames = Arrays.asList("verb", "metadataPrefix");

    String element = ServerVerb.getRequestElement(request, validParamNames, "http://example.org/oai");

    assertEquals("<request verb=\"ListRecords\" metadataPrefix=\"oai_dc\">http://example.org/oai</request>", element);
  }

  @Test
  public void getRequestElementAlwaysXmlEncodesTheSetParam() {
    HttpServletRequest request = mock(HttpServletRequest.class);
    when(request.getParameterNames()).thenAnswer(invocation -> enumerationOf("set"));
    when(request.getParameter("set")).thenReturn("\"><x:script xmlns:x=\"http://www.w3.org/1999/xhtml\"/><a b=\"&");
    List validParamNames = Collections.singletonList("set");

    String element = ServerVerb.getRequestElement(request, validParamNames, "http://example.org/oai");

    assertEquals("<request set=\"&quot;&gt;&lt;x:script xmlns:x=&quot;http://www.w3.org/1999/xhtml&quot;/&gt;"
        + "&lt;a b=&quot;&amp;\">http://example.org/oai</request>", element);
  }

  @Test
  public void getXmlEncodedBaseURLEncodesTheRequestUrlFallback() {
    HttpServletRequest request = mock(HttpServletRequest.class);
    when(request.getRequestURL()).thenReturn(new StringBuffer("http://evil\"><x/>/oai/OAIHandler"));

    String baseURL = ServerVerb.getXmlEncodedBaseURL(new Properties(), request);

    assertEquals("http://evil&quot;&gt;&lt;x/&gt;/oai/OAIHandler", baseURL);
  }

  @Test
  public void getXmlEncodedBaseURLPrefersTheConfiguredBaseURL() {
    HttpServletRequest request = mock(HttpServletRequest.class);
    when(request.getRequestURL()).thenReturn(new StringBuffer("http://localhost:8080/oai/OAIHandler"));
    Properties properties = new Properties();
    properties.setProperty("OAIHandler.baseURL", "https://oai.example.org/oai/OAIHandler?a=1&b=2");

    String baseURL = ServerVerb.getXmlEncodedBaseURL(properties, request);

    assertEquals("https://oai.example.org/oai/OAIHandler?a=1&amp;b=2", baseURL);
  }

  @Test
  public void hasBadArgumentsIsTrueWhenARequiredParamIsMissing() {
    HttpServletRequest request = mock(HttpServletRequest.class);
    when(request.getParameter("metadataPrefix")).thenReturn(null);
    AbstractCatalog catalog = mock(AbstractCatalog.class);
    Iterator requiredParamNames = Collections.singletonList("metadataPrefix").iterator();

    boolean bad = ServerVerb.hasBadArguments(request, requiredParamNames,
        Collections.singletonList("metadataPrefix"), catalog);

    assertTrue(bad);
  }

  @Test
  public void hasBadArgumentsIsTrueForUnknownParamNames() {
    HttpServletRequest request = mock(HttpServletRequest.class);
    when(request.getParameterNames()).thenReturn(enumerationOf("unknownParam"));
    when(request.getParameterValues("unknownParam")).thenReturn(new String[] { "x" });
    AbstractCatalog catalog = mock(AbstractCatalog.class);

    boolean bad = ServerVerb.hasBadArguments(request, Collections.emptyIterator(),
        Collections.singletonList("metadataPrefix"), catalog);

    assertTrue(bad);
  }

  @Test
  public void hasBadArgumentsIsTrueWhenCatalogRejectsTheParamValue() {
    HttpServletRequest request = mock(HttpServletRequest.class);
    when(request.getParameterNames()).thenReturn(enumerationOf("metadataPrefix"));
    when(request.getParameterValues("metadataPrefix")).thenReturn(new String[] { "bad value" });
    AbstractCatalog catalog = mock(AbstractCatalog.class);
    when(catalog.isValidParam("bad value")).thenReturn(false);

    boolean bad = ServerVerb.hasBadArguments(request, Collections.emptyIterator(),
        Collections.singletonList("metadataPrefix"), catalog);

    assertTrue(bad);
  }

  @Test
  public void hasBadArgumentsIsFalseForAWellFormedRequest() {
    HttpServletRequest request = mock(HttpServletRequest.class);
    when(request.getParameter("metadataPrefix")).thenReturn("oai_dc");
    when(request.getParameterNames()).thenReturn(enumerationOf("metadataPrefix"));
    when(request.getParameterValues("metadataPrefix")).thenReturn(new String[] { "oai_dc" });
    AbstractCatalog catalog = mock(AbstractCatalog.class);
    when(catalog.isValidParam("oai_dc")).thenReturn(true);
    Iterator requiredParamNames = Collections.singletonList("metadataPrefix").iterator();

    boolean bad = ServerVerb.hasBadArguments(request, requiredParamNames,
        Collections.singletonList("metadataPrefix"), catalog);

    assertFalse(bad);
  }

  @Test
  public void renderReturnsXmlUnchangedAndSetsTheGivenContentTypeWhenTransformerIsNull() throws Exception {
    HttpServletResponse response = mock(HttpServletResponse.class);
    String xml = "<OAI-PMH><foo>bar</foo></OAI-PMH>";

    String result = ServerVerb.render(response, "text/xml; charset=UTF-8", xml, null);

    assertEquals(xml, result);
    verify(response).setContentType("text/xml; charset=UTF-8");
  }

  @Test
  public void renderTransformsXmlToHtmlAndSetsHtmlContentTypeWhenTransformerIsProvided() throws Exception {
    HttpServletResponse response = mock(HttpServletResponse.class);
    Transformer transformer = identityHtmlTransformer();

    String result = ServerVerb.render(response, "text/xml; charset=UTF-8", "<root>hello</root>", transformer);

    assertTrue(result.contains("<body>hello</body>"));
    verify(response).setContentType("text/html; charset=UTF-8");
    // the caller-supplied content type is only used on the client-rendering (transformer==null) path
    verify(response, never()).setContentType("text/xml; charset=UTF-8");
  }

  @Test(expected = javax.xml.transform.TransformerException.class)
  public void renderPropagatesTransformerExceptionsOnMalformedXml() throws Exception {
    HttpServletResponse response = mock(HttpServletResponse.class);
    Transformer transformer = identityHtmlTransformer();

    ServerVerb.render(response, "text/xml; charset=UTF-8", "<root>not closed", transformer);
  }

  private static Transformer identityHtmlTransformer() throws Exception {
    String xslt = "<?xml version=\"1.0\"?>\n"
        + "<xsl:stylesheet version=\"1.0\" xmlns:xsl=\"http://www.w3.org/1999/XSL/Transform\">\n"
        + "  <xsl:output method=\"html\"/>\n"
        + "  <xsl:template match=\"/\"><html><body><xsl:value-of select=\"/root/text()\"/></body></html></xsl:template>\n"
        + "</xsl:stylesheet>\n";
    TransformerFactory tFactory = TransformerFactory.newInstance();
    return tFactory.newTransformer(new StreamSource(new StringReader(xslt)));
  }

  private static Enumeration enumerationOf(String... values) {
    return Collections.enumeration(Arrays.asList(values));
  }

  @Test
  public void findBadArgumentsReportsEveryProblem() {
    HttpServletRequest request = mock(HttpServletRequest.class);
    when(request.getParameter("metadataPrefix")).thenReturn(null);
    when(request.getParameterNames()).thenReturn(enumerationOf("foo", "set", "from", "<x>"));
    when(request.getParameterValues("foo")).thenReturn(new String[] { "bar" });
    when(request.getParameterValues("set")).thenReturn(new String[] { "a", "b" });
    when(request.getParameterValues("from")).thenReturn(new String[] { "bad value" });
    when(request.getParameterValues("<x>")).thenReturn(new String[] { "1" });
    AbstractCatalog catalog = mock(AbstractCatalog.class);
    when(catalog.isValidParam("bad value")).thenReturn(false);

    List<String> problems = ServerVerb.findBadArguments(request,
        Collections.singletonList("metadataPrefix").iterator(), Arrays.asList("metadataPrefix", "set", "from"),
        catalog);

    assertEquals(Arrays.asList(
        "The required argument 'metadataPrefix' is missing or empty.",
        "The argument 'foo' is not allowed in this request.",
        "The argument 'set' is repeated.",
        "The value of the argument 'from' has an illegal syntax.",
        "An argument with an illegal name is not allowed in this request."), problems);
  }

  @Test
  public void findBadArgumentsRejectsValuesThatAreTooLong() {
    String longestIdentifier = "a".repeat(ServerVerb.MAX_ARGUMENT_LENGTH);
    String longestToken = "a".repeat(ServerVerb.MAX_RESUMPTION_TOKEN_LENGTH);
    AbstractCatalog catalog = mock(AbstractCatalog.class);
    when(catalog.isValidParam(org.mockito.ArgumentMatchers.anyString())).thenReturn(true);
    List<String> valid = Arrays.asList("identifier", "resumptionToken");

    HttpServletRequest accepted = mock(HttpServletRequest.class);
    when(accepted.getParameterNames()).thenReturn(enumerationOf("identifier", "resumptionToken"));
    when(accepted.getParameterValues("identifier")).thenReturn(new String[] { longestIdentifier });
    when(accepted.getParameterValues("resumptionToken")).thenReturn(new String[] { longestToken });
    assertEquals(Collections.emptyList(),
        ServerVerb.findBadArguments(accepted, Collections.emptyIterator(), valid, catalog));

    HttpServletRequest rejected = mock(HttpServletRequest.class);
    when(rejected.getParameterNames()).thenReturn(enumerationOf("identifier", "resumptionToken"));
    when(rejected.getParameter("identifier")).thenReturn(longestIdentifier + "a");
    when(rejected.getParameterValues("identifier")).thenReturn(new String[] { longestIdentifier + "a" });
    when(rejected.getParameterValues("resumptionToken")).thenReturn(new String[] { longestToken + "a" });
    assertEquals(Arrays.asList(
        "The value of the argument 'identifier' is too long.",
        "The value of the argument 'resumptionToken' is too long."),
        ServerVerb.findBadArguments(rejected, Collections.emptyIterator(), valid, catalog));
    // the syntax of a value that is too long is not looked at
    org.mockito.Mockito.verify(catalog, org.mockito.Mockito.never()).isValidParam(longestIdentifier + "a");
  }

  @Test
  public void forLogCutsLongValues() {
    assertEquals(null, ServerVerb.forLog(null));
    assertEquals("oai:example.org:1", ServerVerb.forLog("oai:example.org:1"));
    assertEquals("a".repeat(200), ServerVerb.forLog("a".repeat(200)));
    assertEquals("a".repeat(200) + "... (5000 characters)", ServerVerb.forLog("a".repeat(5000)));
  }

  @Test
  public void badArgumentExceptionWritesOneErrorElementPerProblem() {
    String message = new BadArgumentException(Arrays.asList("first <problem>", "second"),
        new CannotDisseminateFormatException("x")).getMessage();

    assertEquals("<error code=\"badArgument\">first &lt;problem&gt;</error>"
        + "<error code=\"badArgument\">second</error>"
        + new CannotDisseminateFormatException("x").getMessage(), message);
  }

  @Test
  public void appendResumptionTokenWritesAttributesOnTheEmptyTokenOfTheLastPage() {
    StringBuilder sb = new StringBuilder();

    ServerVerb.appendResumptionToken(sb, AbstractCatalog.getFlowControlMap(null, 150, 100), "old");

    assertEquals("<resumptionToken completeListSize=\"150\" cursor=\"100\"></resumptionToken>", sb.toString());
  }
}
