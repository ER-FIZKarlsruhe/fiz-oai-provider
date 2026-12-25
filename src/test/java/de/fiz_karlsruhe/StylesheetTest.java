/*
 * Copyright 2026 FIZ-Karlsruhe (https://www.fiz-karlsruhe.de/)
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
package de.fiz_karlsruhe;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.XMLConstants;
import javax.xml.transform.Templates;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.stream.StreamResult;
import javax.xml.transform.stream.StreamSource;

import org.junit.BeforeClass;
import org.junit.Test;

/**
 * Runs the HTML browse stylesheet (stylesheet.jsp) with the same TransformerFactory settings as
 * OAIHandler and checks how record metadata ends up in the HTML page.
 */
public class StylesheetTest {

  private static final Pattern TEXTAREA = Pattern.compile("<textarea[^>]*>(.*?)</textarea>", Pattern.DOTALL);

  private static Templates templates;

  @BeforeClass
  public static void compileStylesheet() throws Exception {
    // Turn the JSP into plain XSLT: drop the page directives and includes, replace the EL branding
    // values and the context path with constants.
    String jsp = Files.readString(Path.of("src/main/webapp/WEB-INF/jsp/stylesheet.jsp"), StandardCharsets.UTF_8);
    String xslt = jsp.replaceAll("<%@[^%]*%>", "")
        .replaceAll("<jsp:include[^>]*>\\s*</jsp:include>", "")
        .replaceAll("\\$\\{[^}]*\\}", "black")
        .replace("<%=request.getContextPath()%>", "/oai");

    TransformerFactory factory = TransformerFactory.newInstance();
    factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
    factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
    factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
    templates = factory.newTemplates(new StreamSource(new StringReader(xslt)));
  }

  private static String getRecord(String metadata) {
    return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
        + "<OAI-PMH xmlns=\"http://www.openarchives.org/OAI/2.0/\""
        + " xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\">"
        + "<responseDate>2026-12-13T00:00:00Z</responseDate>"
        + "<request verb=\"GetRecord\" identifier=\"id1\" metadataPrefix=\"oai_dc\">http://localhost/oai/OAIHandler</request>"
        + "<GetRecord><record><header><identifier>id1</identifier><datestamp>2026-12-13T00:00:00Z</datestamp></header>"
        + "<metadata>" + metadata + "</metadata></record></GetRecord></OAI-PMH>";
  }

  private static String renderHtml(String oaiXml) throws Exception {
    StringWriter html = new StringWriter();
    templates.newTransformer().transform(new StreamSource(new StringReader(oaiXml)), new StreamResult(html));
    return html.toString();
  }

  /** The text a browser shows in the textarea: its RCDATA content with character references decoded. */
  private static String textareaText(String html) {
    Matcher m = TEXTAREA.matcher(html);
    assertTrue("textarea expected in " + html, m.find());
    return m.group(1).replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&amp;", "&");
  }

  @Test
  public void textareaElementInMetadataCannotCloseTheTextarea() throws Exception {
    String html = renderHtml(getRecord(
        "<oai_dc:dc xmlns:oai_dc=\"http://www.openarchives.org/OAI/2.0/oai_dc/\">"
            + "<textarea xmlns=\"\">x</textarea><a xmlns=\"\" href=\"https://evil.example\">click</a></oai_dc:dc>"));

    // exactly one textarea, which the browser closes only at the stylesheet's own end tag
    assertEquals(1, html.split("</textarea>", -1).length - 1);
    assertFalse("metadata must not appear as HTML markup: " + html, html.contains("<a href=\"https://evil.example\""));
    assertTrue(textareaText(html).contains("<a xmlns=\"\" href=\"https://evil.example\">click</a>"));
  }

  @Test
  public void metadataIsShownAsXmlText() throws Exception {
    String html = renderHtml(getRecord(
        "<oai_dc:dc xmlns:oai_dc=\"http://www.openarchives.org/OAI/2.0/oai_dc/\""
            + " xmlns:dc=\"http://purl.org/dc/elements/1.1/\">"
            + "<dc:title>Fish &amp; Chips &lt;3</dc:title><dc:subject lang=\"a&quot;b\"/></oai_dc:dc>"));

    assertEquals("<oai_dc:dc xmlns:oai_dc=\"http://www.openarchives.org/OAI/2.0/oai_dc/\""
        + " xmlns:dc=\"http://purl.org/dc/elements/1.1/\">"
        + "<dc:title>Fish &amp; Chips &lt;3</dc:title><dc:subject lang=\"a&quot;b\"/></oai_dc:dc>",
        textareaText(html));
  }

  @Test
  public void textWithManyCharactersToEscapeDoesNotOverflowTheStack() throws Exception {
    // a naive recursive replace in XSLT 1.0 recurses once per occurrence and overflowed at ~10,000
    String text = "&amp;".repeat(30_000);
    String html = renderHtml(getRecord("<r xmlns=\"\">" + text + "</r>"));

    assertEquals("<r xmlns=\"\">" + text + "</r>", textareaText(html));
  }

  private static String oaiResponse(String request, String body) {
    return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
        + "<OAI-PMH xmlns=\"http://www.openarchives.org/OAI/2.0/\">"
        + "<responseDate>2026-12-13T00:00:00Z</responseDate>"
        + request + body + "</OAI-PMH>";
  }

  @Test
  public void identifierLinkIsUrlEncoded() throws Exception {
    String html = renderHtml(oaiResponse(
        "<request verb=\"ListIdentifiers\" metadataPrefix=\"oai_dc\">http://localhost/oai/OAIHandler</request>",
        "<ListIdentifiers><header><identifier>oai:x:a&amp;verb=Identify#b c/ä</identifier>"
            + "<datestamp>2026-12-13</datestamp></header></ListIdentifiers>"));

    assertTrue(html, html.contains(
        "href=\"/oai/OAIHandler?verb=GetRecord&amp;renderHtml=true&amp;metadataPrefix=oai_dc"
            + "&amp;identifier=oai%3Ax%3Aa%26verb%3DIdentify%23b%20c%2F"));
    assertFalse(html, html.contains("identifier=oai:x:a&amp;verb=Identify"));
  }

  @Test
  public void resumptionTokenAndSetSpecLinksAreUrlEncoded() throws Exception {
    String html = renderHtml(oaiResponse(
        "<request verb=\"ListSets\">http://localhost/oai/OAIHandler</request>",
        "<ListSets><set><setSpec>a:b&amp;c</setSpec><setName>A</setName></set>"
            + "<resumptionToken>rows=10@@searchMark=x+y=</resumptionToken></ListSets>"));

    assertTrue(html, html.contains("set=a%3Ab%26c\""));
    assertTrue(html, html.contains("verb=ListSets&amp;renderHtml=true&amp;resumptionToken=rows%3D10%40%40searchMark%3Dx%2By%3D\""));
  }

  @Test
  public void linksFromDataOnlyUseHttpHttpsOrMailto() throws Exception {
    String html = renderHtml(oaiResponse(
        "<request verb=\"Identify\">http://localhost/oai/OAIHandler</request>",
        "<Identify><adminEmail> JavaScript:alert(1)</adminEmail><adminEmail>mailto:a@example.org</adminEmail>"
            + "</Identify>"));

    assertFalse(html, html.toLowerCase().contains("href=\"javascript"));
    assertTrue(html, html.contains("href=\"mailto:a@example.org\""));
    assertTrue("the rejected value is still shown as text: " + html, html.contains("JavaScript:alert(1)"));
  }

  @Test
  public void metadataFormatLinksRejectNonHttpSchemes() throws Exception {
    String html = renderHtml(oaiResponse(
        "<request verb=\"ListMetadataFormats\">http://localhost/oai/OAIHandler</request>",
        "<ListMetadataFormats><metadataFormat><metadataPrefix>oai_dc</metadataPrefix>"
            + "<schema>data:text/html,x</schema><metadataNamespace>HTTPS://ns.example.org/</metadataNamespace>"
            + "</metadataFormat></ListMetadataFormats>"));

    assertFalse(html, html.contains("href=\"data:"));
    assertTrue(html, html.contains("href=\"HTTPS://ns.example.org/\""));
    assertTrue(html, html.contains("metadataPrefix=oai_dc\""));
  }
}
