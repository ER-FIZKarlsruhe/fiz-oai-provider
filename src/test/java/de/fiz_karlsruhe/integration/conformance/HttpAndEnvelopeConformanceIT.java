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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;

import org.junit.Test;

/**
 * HTTP embedding (3.1) and the response envelope (3.2): methods, content type, compression,
 * the root element, responseDate, the request element and badVerb.
 */
public class HttpAndEnvelopeConformanceIT extends ConformanceTestBase {

  /** 3.1.1: GET and POST must both be supported and answer alike. */
  @Test
  public void getAndPostGiveTheSameAnswer() throws Exception {
    String[][] requests = {
        { "verb", "Identify" },
        { "verb", "ListMetadataFormats" },
        { "verb", "ListSets" },
        { "verb", "GetRecord", "identifier", EXISTING_ID, "metadataPrefix", "oai_dc" },
        { "verb", "ListIdentifiers", "metadataPrefix", "oai_dc", "set", "fiz" },
        { "verb", "ListRecords", "metadataPrefix", "oai_dc", "set", ConformanceMockExpectations.SET_PAGED },
        { "verb", "GetRecord" },
        { "verb", "NoSuchVerb" },
    };
    for (String[] arguments : requests) {
      OaiResponse viaGet = get(arguments);
      OaiResponse viaPost = post(arguments);
      assertValidEnvelope(viaGet);
      assertValidEnvelope(viaPost);
      assertEquals(viaGet.describe() + ": GET and POST differ", withoutVolatileParts(viaGet.body()),
          withoutVolatileParts(viaPost.body()));
    }
  }

  /** 3.2: XML declaration with version 1.0 and encoding UTF-8. */
  @Test
  public void responseStartsWithXmlDeclaration() throws Exception {
    String body = get("verb", "Identify").body();
    assertTrue("XML declaration missing: " + body.substring(0, Math.min(60, body.length())),
        body.matches("(?s)^<\\?xml version=\"1\\.0\" encoding=\"UTF-8\" ?\\?>.*"));
  }

  /** 3.2: root element, namespace and schema location. */
  @Test
  public void rootElementDeclaresNamespaceAndSchemaLocation() throws Exception {
    OaiResponse response = get("verb", "Identify");
    assertSuccess(response);
    assertEquals("OAI-PMH", response.xml().getDocumentElement().getLocalName());
    assertEquals(OaiResponse.OAI_NS, response.xml().getDocumentElement().getNamespaceURI());
    assertEquals("http://www.openarchives.org/OAI/2.0/ http://www.openarchives.org/OAI/2.0/OAI-PMH.xsd",
        response.text("/o:OAI-PMH/@xsi:schemaLocation").replaceAll("\\s+", " "));
  }

  /** 3.2, 3.3.2: responseDate is the current time in UTC, YYYY-MM-DDThh:mm:ssZ. */
  @Test
  public void responseDateIsCurrentUtcTime() throws Exception {
    OaiResponse response = get("verb", "Identify");
    String responseDate = response.text("/o:OAI-PMH/o:responseDate");
    assertTrue("responseDate " + responseDate, responseDate.matches(UTC_SECONDS));
    Duration offset = Duration.between(Instant.parse(responseDate), Instant.now()).abs();
    assertTrue("responseDate " + responseDate + " is not the current UTC time", offset.toMinutes() < 5);
  }

  /** 3.2: on success the request element holds the base URL and echoes exactly the arguments. */
  @Test
  public void requestElementEchoesArgumentsOnSuccess() throws Exception {
    OaiResponse response = get("verb", "GetRecord", "identifier", EXISTING_ID, "metadataPrefix", "oai_dc");
    assertSuccess(response);
    assertEquals(BASE_URL, response.requestText());
    assertEquals(Map.of("verb", "GetRecord", "identifier", EXISTING_ID, "metadataPrefix", "oai_dc"),
        response.requestAttributes());
  }

  /** 3.6: a missing verb is a badVerb. 3.2: the request element is bare then. */
  @Test
  public void missingVerbIsBadVerb() throws Exception {
    OaiResponse response = get();
    assertOaiError(response, "badVerb");
    assertBareRequestElement(response);
  }

  /** 3.6: an unknown verb is a badVerb; verbs are case-sensitive. */
  @Test
  public void unknownVerbIsBadVerb() throws Exception {
    for (String verb : new String[] { "NoSuchVerb", "identify", "LISTRECORDS", "" }) {
      OaiResponse response = get("verb", verb);
      assertOaiError(response, "badVerb");
      assertBareRequestElement(response);
    }
  }

  /** 3.6: a repeated verb is a badVerb. */
  @Test
  public void repeatedVerbIsBadVerb() throws Exception {
    OaiResponse response = get("verb", "Identify", "verb", "ListSets");
    assertOaiError(response, "badVerb");
    assertBareRequestElement(response);
  }

  /** 3.1.3: without an Accept-Encoding header the response is not compressed. */
  @Test
  public void identityEncodingWithoutAcceptEncoding() throws Exception {
    OaiResponse response = get("verb", "Identify");
    assertFalse("Unexpected Content-Encoding " + response.header("Content-Encoding"),
        response.header("Content-Encoding").isPresent());
    assertSuccess(response);
  }

  /** 3.1.3: an encoding the harvester rules out (qvalue 0) is not used. */
  @Test
  public void identityEncodingWhenCompressionIsRuledOut() throws Exception {
    OaiResponse response = get(Map.of("Accept-Encoding", "gzip;q=0, deflate;q=0, identity"), "verb", "Identify");
    assertFalse("Unexpected Content-Encoding " + response.header("Content-Encoding"),
        response.header("Content-Encoding").isPresent());
    assertSuccess(response);
  }

  /** 3.1.3, 4.2: the encodings announced in Identify are delivered on request. */
  @Test
  public void announcedCompressionsAreDelivered() throws Exception {
    OaiResponse identify = get("verb", "Identify");
    for (String compression : identify.texts("/o:OAI-PMH/o:Identify/o:compression")) {
      OaiResponse response = get(Map.of("Accept-Encoding", compression), "verb", "Identify");
      assertEquals(200, response.status());
      assertEquals("Content-Encoding for Accept-Encoding: " + compression, compression,
          response.header("Content-Encoding").orElse("none"));
      String decoded = decode(compression, response.rawBody());
      assertTrue(compression + " body does not decode to an OAI-PMH response", decoded.contains("<Identify>"));
    }
  }

  /** 4.2: identity is implied and should not be listed as a compression. */
  @Test
  public void identityIsNotAnnouncedAsCompression() throws Exception {
    assertFalse(get("verb", "Identify").texts("/o:OAI-PMH/o:Identify/o:compression").contains("identity"));
  }

  /** S-07 (HTTP, not OAI-PMH): a response that depends on Accept-Encoding has to say so. */
  @Test
  public void compressedResponseCarriesVaryHeader() throws Exception {
    OaiResponse response = get(Map.of("Accept-Encoding", "gzip"), "verb", "Identify");
    assertTrue("Vary header is " + response.header("Vary").orElse("missing"),
        response.header("Vary").orElse("").toLowerCase().contains("accept-encoding"));
  }

  /** S-07: the uncompressed variant is the one a cache must not hand to everybody either. */
  @Test
  public void uncompressedResponseCarriesVaryHeader() throws Exception {
    OaiResponse response = get("verb", "Identify");
    assertTrue("Vary header is " + response.header("Vary").orElse("missing"),
        response.header("Vary").orElse("").toLowerCase().contains("accept-encoding"));
  }

  private static String withoutVolatileParts(String body) {
    return body.replaceAll("<responseDate>[^<]*</responseDate>", "")
        .replaceAll(" expirationDate=\"[^\"]*\"", "");
  }

  private static String decode(String compression, byte[] body) throws Exception {
    ByteArrayInputStream in = new ByteArrayInputStream(body);
    switch (compression) {
      case "gzip":
        return new String(new GZIPInputStream(in).readAllBytes(), StandardCharsets.UTF_8);
      case "deflate":
        return new String(new InflaterInputStream(in).readAllBytes(), StandardCharsets.UTF_8);
      default:
        throw new AssertionError("The test cannot decode the announced compression " + compression);
    }
  }
}
