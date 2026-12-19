/*
 * Copyright 2019 FIZ Karlsruhe - Leibniz-Institut fuer Informationsinfrastruktur GmbH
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

package de.fiz_karlsruhe.integration.conformance;

import java.io.ByteArrayInputStream;
import java.net.http.HttpHeaders;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import javax.xml.XMLConstants;
import javax.xml.namespace.NamespaceContext;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathFactory;

import org.w3c.dom.Document;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * One response of the provider: HTTP status, headers and the (already decoded) body, with
 * helpers to read the OAI-PMH envelope. XPath expressions use the prefixes {@code o} (OAI-PMH),
 * {@code oai_dc}, {@code dc}, {@code oid} (oai-identifier) and {@code xsi}.
 */
public class OaiResponse {

  public static final String OAI_NS = "http://www.openarchives.org/OAI/2.0/";

  private static final Map<String, String> PREFIXES = Map.of(
      "o", OAI_NS,
      "oai_dc", "http://www.openarchives.org/OAI/2.0/oai_dc/",
      "dc", "http://purl.org/dc/elements/1.1/",
      "oid", "http://www.openarchives.org/OAI/2.0/oai-identifier",
      "xsi", XMLConstants.W3C_XML_SCHEMA_INSTANCE_NS_URI);

  private static final NamespaceContext NAMESPACES = new NamespaceContext() {
    @Override
    public String getNamespaceURI(String prefix) {
      return PREFIXES.getOrDefault(prefix, XMLConstants.NULL_NS_URI);
    }

    @Override
    public String getPrefix(String namespaceURI) {
      return null;
    }

    @Override
    public Iterator<String> getPrefixes(String namespaceURI) {
      return null;
    }
  };

  private static Schema schema;

  private final String requestDescription;
  private final int status;
  private final HttpHeaders headers;
  private final byte[] body;
  private Document document;

  OaiResponse(String requestDescription, int status, HttpHeaders headers, byte[] body) {
    this.requestDescription = requestDescription;
    this.status = status;
    this.headers = headers;
    this.body = body;
  }

  public int status() {
    return status;
  }

  public Optional<String> header(String name) {
    return headers.firstValue(name);
  }

  /** The body exactly as it was sent, i.e. still compressed if a Content-Encoding was applied. */
  public byte[] rawBody() {
    return body;
  }

  public String body() {
    return new String(body, StandardCharsets.UTF_8);
  }

  /** The request that led to this response, for assertion messages. */
  public String describe() {
    return requestDescription + " -> HTTP " + status;
  }

  /**
   * The parsed body.
   *
   * @throws AssertionError if the body is not well-formed XML
   */
  public Document xml() {
    if (document == null) {
      try {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        document = factory.newDocumentBuilder().parse(new ByteArrayInputStream(body));
      } catch (Exception e) {
        throw new AssertionError(describe() + ": body is not well-formed XML: " + e.getMessage(), e);
      }
    }
    return document;
  }

  /** @return null if the body validates against OAI-PMH.xsd, otherwise the validation error */
  public String schemaError() {
    try {
      schema().newValidator().validate(new StreamSource(new ByteArrayInputStream(body)));
      return null;
    } catch (Exception e) {
      return e.getMessage();
    }
  }

  public String text(String xpath) {
    try {
      return ((String) newXPath().evaluate(xpath, xml(), XPathConstants.STRING)).trim();
    } catch (Exception e) {
      throw new IllegalArgumentException("Cannot evaluate " + xpath, e);
    }
  }

  public List<String> texts(String xpath) {
    List<String> values = new ArrayList<>();
    for (Node node : nodes(xpath)) {
      values.add(node.getTextContent().trim());
    }
    return values;
  }

  public int count(String xpath) {
    return nodes(xpath).size();
  }

  public List<Node> nodes(String xpath) {
    try {
      NodeList nodeList = (NodeList) newXPath().evaluate(xpath, xml(), XPathConstants.NODESET);
      List<Node> nodes = new ArrayList<>();
      for (int i = 0; i < nodeList.getLength(); i++) {
        nodes.add(nodeList.item(i));
      }
      return nodes;
    } catch (Exception e) {
      throw new IllegalArgumentException("Cannot evaluate " + xpath, e);
    }
  }

  /** The codes of all error elements, empty for a successful response. */
  public List<String> errorCodes() {
    return texts("/o:OAI-PMH/o:error/@code");
  }

  /** The content of the request element. */
  public String requestText() {
    return text("/o:OAI-PMH/o:request");
  }

  /** The attributes of the request element, without namespace declarations. */
  public Map<String, String> requestAttributes() {
    Map<String, String> attributes = new LinkedHashMap<>();
    List<Node> requests = nodes("/o:OAI-PMH/o:request");
    if (!requests.isEmpty()) {
      NamedNodeMap map = requests.get(0).getAttributes();
      for (int i = 0; i < map.getLength(); i++) {
        Node attribute = map.item(i);
        if (!XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals(attribute.getNamespaceURI())) {
          attributes.put(attribute.getNodeName(), attribute.getNodeValue());
        }
      }
    }
    return attributes;
  }

  private static XPath newXPath() {
    XPath xpath = XPathFactory.newInstance().newXPath();
    xpath.setNamespaceContext(NAMESPACES);
    return xpath;
  }

  private static synchronized Schema schema() throws Exception {
    if (schema == null) {
      ClassLoader classLoader = OaiResponse.class.getClassLoader();
      StreamSource[] sources = {
          new StreamSource(classLoader.getResourceAsStream("xml.xsd")),
          new StreamSource(classLoader.getResourceAsStream("OAI-PMH.xsd")),
          new StreamSource(classLoader.getResourceAsStream("oai-identifier.xsd")),
          new StreamSource(classLoader.getResourceAsStream("oai_dc/simpledc20021212.xsd")),
          new StreamSource(classLoader.getResourceAsStream("oai_dc/oai_dc.xsd")),
      };
      schema = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI).newSchema(sources);
    }
    return schema;
  }
}
