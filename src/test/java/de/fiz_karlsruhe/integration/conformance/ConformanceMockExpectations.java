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

import static org.mockserver.model.HttpRequest.request;
import static org.mockserver.model.HttpResponse.response;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.mockserver.client.MockServerClient;
import org.mockserver.model.Parameter;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Backend answers for the conformance tests. They use their own sets, search marks and the DOI
 * prefix 10.9999, so they do not overlap with the fixtures of the other integration tests.
 * MockServer answers with the first matching expectation: register these before the general
 * ones, and keep the more specific ones first in here.
 */
public final class ConformanceMockExpectations {

  /** A set with more items than fit in one response: two pages plus an empty one. */
  public static final String SET_PAGED = "paged";

  /** A set without items. */
  public static final String SET_EMPTY = "nothing";

  /** Sets for which the backend search fails with the status in the name. */
  public static final String SET_BACKEND_500 = "backend500";
  public static final String SET_BACKEND_401 = "backend401";
  public static final String SET_BACKEND_400 = "backend400";

  /** The search mark the backend returns with the first page of {@link #SET_PAGED}. */
  public static final String MARK_PAGE_2 = "mark1";

  /** A search mark after which the backend finds nothing. */
  public static final String MARK_EMPTY_PAGE = "markEmpty";

  /** A searchMark the backend answers with 400. */
  public static final String MARK_REJECTED = "markRejected";

  /** completeListSize of {@link #SET_PAGED}; has to exceed FizOAICatalog.maxListSize (100). */
  public static final long PAGED_TOTAL = 150;

  public static final String PAGE_1_FIRST = "10.9999/page1-a";
  public static final String PAGE_1_DELETED = "10.9999/page1-deleted";
  public static final String PAGE_2_LAST = "10.9999/page2-a";

  /** An item that exists, but only in the radar format. */
  public static final String ITEM_RADAR_ONLY = "10.9999/radar-only";

  /** An item that exists and has no format at all. */
  public static final String ITEM_NO_FORMATS = "10.9999/no-formats";

  public static final String ITEM_DELETED = "10.9999/deleted";

  /** An item for which the backend answers 500. */
  public static final String ITEM_BACKEND_500 = "10.9999/error500";

  /** An identifier the backend does not know (MockServer answers 404 for it). */
  public static final String ITEM_UNKNOWN = "10.9999/unknown";

  /** ListSets resumption tokens: the last page, an empty page, and one the backend rejects. */
  public static final String SET_TOKEN_LAST_PAGE = "setTokenLastPage";
  public static final String SET_TOKEN_EMPTY_PAGE = "setTokenEmptyPage";
  public static final String SET_TOKEN_REJECTED = "setTokenRejected";

  private static final ObjectMapper JSON = new ObjectMapper();

  private ConformanceMockExpectations() {
  }

  public static void register(MockServerClient client) {
    registerItemSearch(client);
    registerItems(client);
    registerSetSearch(client);
  }

  private static void registerItemSearch(MockServerClient client) {
    whenSearch(client, SET_BACKEND_500).respond(response().withStatusCode(500));
    whenSearch(client, SET_BACKEND_401).respond(response().withStatusCode(401));
    whenSearch(client, SET_BACKEND_400).respond(response().withStatusCode(400));

    whenSearch(client, SET_EMPTY).respond(json(searchResult(null, 0, 0, List.of())));

    client.when(request().withMethod("GET").withPath("/item").withQueryStringParameters(
        new Parameter("set", SET_PAGED), new Parameter("searchMark", MARK_REJECTED)))
        .respond(response().withStatusCode(400));

    client.when(request().withMethod("GET").withPath("/item").withQueryStringParameters(
        new Parameter("set", SET_PAGED), new Parameter("searchMark", MARK_EMPTY_PAGE)))
        .respond(json(searchResult(null, PAGED_TOTAL, 0, List.of())));

    client.when(request().withMethod("GET").withPath("/item").withQueryStringParameters(
        new Parameter("set", SET_PAGED), new Parameter("searchMark", MARK_PAGE_2)))
        .respond(json(searchResult(null, PAGED_TOTAL, 1, List.of(
            item(PAGE_2_LAST, "2020-03-03T03:03:03Z", false, List.of(SET_PAGED), List.of("oai_dc"), true)))));

    whenSearch(client, SET_PAGED)
        .respond(json(searchResult(MARK_PAGE_2, PAGED_TOTAL, 2, List.of(
            item(PAGE_1_FIRST, "2020-01-01T01:01:01Z", false, List.of(SET_PAGED), List.of("oai_dc"), true),
            item(PAGE_1_DELETED, "2020-02-02T02:02:02Z", true, List.of(SET_PAGED), List.of("oai_dc"), false)))));
  }

  private static void registerItems(MockServerClient client) {
    whenItem(client, "10\\.9999%2Ferror500").respond(response().withStatusCode(500));
    whenItem(client, "10\\.9999%2Fradar-only").respond(json(
        item(ITEM_RADAR_ONLY, "2020-04-04T04:04:04Z", false, List.of(), List.of("radar"), false)));
    whenItem(client, "10\\.9999%2Fno-formats").respond(json(
        item(ITEM_NO_FORMATS, "2020-04-04T04:04:04Z", false, List.of(), List.of(), false)));
    whenItem(client, "10\\.9999%2Fdeleted").respond(json(
        item(ITEM_DELETED, "2020-05-05T05:05:05Z", true, List.of(SET_PAGED), List.of("oai_dc"), false)));
  }

  private static void registerSetSearch(MockServerClient client) {
    whenSetSearch(client, SET_TOKEN_REJECTED).respond(response().withStatusCode(400));
    whenSetSearch(client, SET_TOKEN_EMPTY_PAGE).respond(json(setResult(List.of())));
    whenSetSearch(client, SET_TOKEN_LAST_PAGE).respond(json(setResult(List.of(
        Map.of("name", "Last set", "spec", "institution:last", "description", "The set on the last page")))));
  }

  private static org.mockserver.client.ForwardChainExpectation whenSearch(MockServerClient client, String set) {
    return client.when(request().withMethod("GET").withPath("/item")
        .withQueryStringParameters(new Parameter("set", set)));
  }

  private static org.mockserver.client.ForwardChainExpectation whenItem(MockServerClient client, String pathSuffix) {
    return client.when(request().withMethod("GET").withPath("/item/" + pathSuffix));
  }

  private static org.mockserver.client.ForwardChainExpectation whenSetSearch(MockServerClient client,
      String resumptionToken) {
    return client.when(request().withMethod("GET").withPath("/set/search")
        .withQueryStringParameters(new Parameter("resumptionToken", resumptionToken)));
  }

  private static org.mockserver.model.HttpResponse json(Object body) {
    try {
      return response().withStatusCode(200)
          .withHeader("Content-Type", "application/json; charset=utf-8")
          .withBody(JSON.writeValueAsString(body));
    } catch (JsonProcessingException e) {
      throw new IllegalStateException(e);
    }
  }

  private static Map<String, Object> searchResult(String searchMark, long total, int size,
      List<Map<String, Object>> data) {
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("total", total);
    result.put("searchMark", searchMark);
    result.put("size", size);
    result.put("data", data);
    return result;
  }

  private static Map<String, Object> setResult(List<Map<String, String>> sets) {
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("sets", sets);
    result.put("resumptionToken", null);
    result.put("cursor", 0);
    result.put("completeListSize", sets.size());
    return result;
  }

  /** An item as the backend returns it; with oai_dc content if withOaiDcContent is set. */
  private static Map<String, Object> item(String identifier, String datestamp, boolean deleted, List<String> sets,
      List<String> formats, boolean withOaiDcContent) {
    Map<String, Object> item = new LinkedHashMap<>();
    item.put("identifier", identifier);
    item.put("datestamp", datestamp);
    item.put("deleteFlag", deleted);
    item.put("tags", null);
    item.put("sets", new ArrayList<>(sets));
    item.put("formats", new ArrayList<>(formats));
    item.put("ingestFormat", "radar");
    if (withOaiDcContent) {
      Map<String, Object> content = new LinkedHashMap<>();
      content.put("identifier", identifier);
      content.put("format", "oai_dc");
      content.put("content", oaiDc(identifier));
      item.put("content", content);
    } else {
      item.put("content", null);
    }
    return item;
  }

  private static String oaiDc(String identifier) {
    return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
        + "<oai_dc:dc xmlns:oai_dc=\"http://www.openarchives.org/OAI/2.0/oai_dc/\""
        + " xmlns:dc=\"http://purl.org/dc/elements/1.1/\""
        + " xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\""
        + " xsi:schemaLocation=\"http://www.openarchives.org/OAI/2.0/oai_dc/"
        + " http://www.openarchives.org/OAI/2.0/oai_dc.xsd\">"
        + "<dc:title>Conformance fixture " + identifier + "</dc:title>"
        + "<dc:identifier>" + identifier + "</dc:identifier>"
        + "</oai_dc:dc>";
  }
}
