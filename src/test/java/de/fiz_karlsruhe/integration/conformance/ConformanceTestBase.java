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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.junit.Rule;

import de.fiz_karlsruhe.integration.BaseIT;

/**
 * Base class of the OAI-PMH conformance tests: sends requests to the provider started for the
 * integration tests and offers the assertions every test needs.
 *
 * <p>Section numbers in the tests refer to the OAI-PMH 2.0 specification
 * (https://www.openarchives.org/OAI/openarchivesprotocol.html); "guidelines" refers to the
 * implementation guidelines for repositories. Finding ids (C-01, ...) refer to the conformance
 * report. The backend answers come from {@code ConformanceMockExpectations}.
 */
public abstract class ConformanceTestBase {

  protected static final String BASE_URL = BaseIT.TEST_OAI_URL;

  /** The namespace-identifier the integration test configuration uses for oai-identifiers. */
  protected static final String REPOSITORY_IDENTIFIER = "fiz-karlsruhe.de";

  protected static final String ID_PREFIX = "oai:" + REPOSITORY_IDENTIFIER + ":";

  /** An item of the existing integration test fixtures that has oai_dc and radar content. */
  protected static final String EXISTING_ID = ID_PREFIX + "10.0133/10000386";

  protected static final String UTC_SECONDS = "\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z";

  private static final HttpClient HTTP = HttpClient.newBuilder()
      .followRedirects(HttpClient.Redirect.NEVER)
      .build();

  @Rule
  public final KnownDeviationRule knownDeviations = new KnownDeviationRule();

  /**
   * Sends a GET request.
   *
   * @param arguments alternating argument names and values; a name may occur more than once
   */
  protected static OaiResponse get(String... arguments) throws Exception {
    return get(Map.of(), arguments);
  }

  protected static OaiResponse get(Map<String, String> headers, String... arguments) throws Exception {
    String query = encode(arguments);
    HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(BASE_URL + (query.isEmpty() ? "" : "?" + query)))
        .GET();
    headers.forEach(request::header);
    return send("GET ?" + String.join(" ", arguments), request.build());
  }

  /** Sends a POST request with the arguments as application/x-www-form-urlencoded body. */
  protected static OaiResponse post(String... arguments) throws Exception {
    HttpRequest request = HttpRequest.newBuilder(URI.create(BASE_URL))
        .header("Content-Type", "application/x-www-form-urlencoded")
        .POST(HttpRequest.BodyPublishers.ofString(encode(arguments)))
        .build();
    return send("POST " + String.join(" ", arguments), request);
  }

  private static OaiResponse send(String description, HttpRequest request) throws Exception {
    HttpResponse<byte[]> response = HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
    return new OaiResponse(description, response.statusCode(), response.headers(), response.body());
  }

  private static String encode(String... arguments) {
    if (arguments.length % 2 != 0) {
      throw new IllegalArgumentException("Arguments must be name/value pairs");
    }
    StringBuilder query = new StringBuilder();
    for (int i = 0; i < arguments.length; i += 2) {
      if (query.length() > 0) {
        query.append('&');
      }
      query.append(URLEncoder.encode(arguments[i], StandardCharsets.UTF_8))
          .append('=')
          .append(URLEncoder.encode(arguments[i + 1], StandardCharsets.UTF_8));
    }
    return query.toString();
  }

  /** 3.1.2.1, 3.2: HTTP 200, text/xml, UTF-8 and valid against OAI-PMH.xsd. */
  protected static void assertValidEnvelope(OaiResponse response) {
    assertEquals(response.describe() + ": HTTP status", 200, response.status());
    String contentType = response.header("Content-Type").orElse("").toLowerCase();
    assertTrue(response.describe() + ": Content-Type must be text/xml but is " + contentType,
        contentType.startsWith("text/xml"));
    assertTrue(response.describe() + ": charset must be UTF-8 but Content-Type is " + contentType,
        contentType.contains("charset=utf-8"));
    assertNull(response.describe() + ": response must validate against OAI-PMH.xsd\n" + response.body(),
        response.schemaError());
  }

  /** A valid response without error elements. */
  protected static void assertSuccess(OaiResponse response) {
    assertValidEnvelope(response);
    assertEquals(response.describe() + ": unexpected error", List.of(), response.errorCodes());
  }

  /** 3.6: a valid response that reports the given error (the schema rules out a verb container). */
  protected static void assertOaiError(OaiResponse response, String code) {
    assertValidEnvelope(response);
    assertTrue(response.describe() + ": expected error " + code + " but got " + response.errorCodes()
        + "\n" + response.body(), response.errorCodes().contains(code));
  }

  /**
   * 3.2: for badVerb and badArgument the request element holds the base URL only and has no
   * attributes.
   */
  protected static void assertBareRequestElement(OaiResponse response) {
    assertEquals(response.describe() + ": request element content", BASE_URL, response.requestText());
    assertEquals(response.describe() + ": request element must not have attributes", Map.of(),
        response.requestAttributes());
  }

  /** An HTTP 5xx answer: the provider could not process the request (3.1.2.2). */
  protected static void assertServerError(OaiResponse response) {
    assertTrue(response.describe() + ": a backend failure must be answered with HTTP 5xx, not with an OAI-PMH"
        + " response. Body: " + response.body(), response.status() >= 500);
  }
}
