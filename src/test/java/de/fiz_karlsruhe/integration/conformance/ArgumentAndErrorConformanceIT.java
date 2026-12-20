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

import static de.fiz_karlsruhe.integration.conformance.ConformanceMockExpectations.ITEM_NO_FORMATS;
import static de.fiz_karlsruhe.integration.conformance.ConformanceMockExpectations.ITEM_RADAR_ONLY;
import static de.fiz_karlsruhe.integration.conformance.ConformanceMockExpectations.ITEM_UNKNOWN;
import static de.fiz_karlsruhe.integration.conformance.ConformanceMockExpectations.SET_EMPTY;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.List;

import org.junit.Test;

/**
 * Arguments and error conditions of the six verbs (3.6, 4.1 - 4.6): which requests have to be
 * answered with which error, and what the request element looks like then (3.2).
 */
public class ArgumentAndErrorConformanceIT extends ConformanceTestBase {

  private static final String[] LIST_VERBS = { "ListIdentifiers", "ListRecords" };

  // ---- badArgument: missing, illegal and repeated arguments (3.6) ----

  @Test
  public void getRecordWithoutIdentifierIsBadArgument() throws Exception {
    assertOaiError(get("verb", "GetRecord", "metadataPrefix", "oai_dc"), "badArgument");
  }

  @Test
  public void getRecordWithoutMetadataPrefixIsBadArgument() throws Exception {
    assertOaiError(get("verb", "GetRecord", "identifier", EXISTING_ID), "badArgument");
  }

  @Test
  public void getRecordWithIllegalArgumentIsBadArgument() throws Exception {
    assertOaiError(get("verb", "GetRecord", "identifier", EXISTING_ID, "metadataPrefix", "oai_dc", "set", "fiz"),
        "badArgument");
  }

  @Test
  public void getRecordWithRepeatedArgumentIsBadArgument() throws Exception {
    assertOaiError(get("verb", "GetRecord", "identifier", EXISTING_ID, "metadataPrefix", "oai_dc",
        "metadataPrefix", "radar"), "badArgument");
  }

  /** 4.2: Identify takes no arguments. */
  @Test
  public void identifyWithArgumentIsBadArgument() throws Exception {
    assertOaiError(get("verb", "Identify", "metadataPrefix", "oai_dc"), "badArgument");
  }

  @Test
  public void listMetadataFormatsWithIllegalArgumentIsBadArgument() throws Exception {
    assertOaiError(get("verb", "ListMetadataFormats", "metadataPrefix", "oai_dc"), "badArgument");
  }

  /** 4.6: resumptionToken is the only argument of ListSets. */
  @Test
  public void listSetsWithIllegalArgumentIsBadArgument() throws Exception {
    assertOaiError(get("verb", "ListSets", "set", "fiz"), "badArgument");
  }

  @Test
  public void listWithoutMetadataPrefixIsBadArgument() throws Exception {
    for (String verb : LIST_VERBS) {
      assertOaiError(get("verb", verb), "badArgument");
      assertOaiError(get("verb", verb, "set", "fiz"), "badArgument");
    }
  }

  /** 4: an exclusive argument must be the only one besides the verb. */
  @Test
  public void resumptionTokenWithOtherArgumentsIsBadArgument() throws Exception {
    for (String verb : LIST_VERBS) {
      assertOaiError(get("verb", verb, "resumptionToken", "anyToken", "metadataPrefix", "oai_dc"), "badArgument");
      assertOaiError(get("verb", verb, "resumptionToken", "anyToken", "set", "fiz"), "badArgument");
      assertOaiError(get("verb", verb, "resumptionToken", "anyToken", "from", "2020-01-01"), "badArgument");
    }
  }

  @Test
  public void listWithIllegalArgumentIsBadArgumentWhenRecordsMatch() throws Exception {
    for (String verb : LIST_VERBS) {
      assertOaiError(get("verb", verb, "metadataPrefix", "oai_dc", "set", "fiz", "identifier", EXISTING_ID),
          "badArgument");
    }
  }

  /** C-06: the argument check must not depend on what the query returns. */
  @Test
  public void listWithIllegalArgumentIsBadArgumentWhenNothingMatches() throws Exception {
    for (String verb : LIST_VERBS) {
      assertOaiError(get("verb", verb, "metadataPrefix", "oai_dc", "set", SET_EMPTY, "foo", "bar"), "badArgument");
    }
  }

  /** C-06: a repeated argument is a badArgument, whatever the query returns. */
  @Test
  public void listWithRepeatedArgumentIsBadArgumentWhenNothingMatches() throws Exception {
    for (String verb : LIST_VERBS) {
      assertOaiError(get("verb", verb, "metadataPrefix", "oai_dc", "metadataPrefix", "radar", "set", SET_EMPTY),
          "badArgument");
    }
  }

  /**
   * C-06: renderHtml is not an OAI-PMH argument. Whatever the provider does with it, the answer
   * to a harvester has to stay a valid OAI-PMH response.
   */
  @Test
  public void nonStandardRenderHtmlArgumentKeepsTheResponseValid() throws Exception {
    OaiResponse response = get("verb", "Identify", "renderHtml", "false");
    assertNull(response.describe() + ": response must validate against OAI-PMH.xsd\n" + response.body(),
        response.schemaError());
  }

  // ---- badArgument: dates (2.7.1, 3.3) ----

  /** 2.7.1: from must not be later than until. */
  @Test
  public void fromLaterThanUntilIsBadArgument() throws Exception {
    for (String verb : LIST_VERBS) {
      assertOaiError(get("verb", verb, "metadataPrefix", "oai_dc", "set", "fiz", "from", "2020-02-01", "until",
          "2020-01-01"), "badArgument");
      assertOaiError(get("verb", verb, "metadataPrefix", "oai_dc", "set", "fiz", "from", "2020-01-01T00:00:01Z",
          "until", "2020-01-01T00:00:00Z"), "badArgument");
    }
  }

  /** 3.3.1: from and until must have the same granularity. */
  @Test
  public void mixedGranularityIsBadArgument() throws Exception {
    for (String verb : LIST_VERBS) {
      assertOaiError(get("verb", verb, "metadataPrefix", "oai_dc", "set", "fiz", "from", "2020-01-01", "until",
          "2020-12-31T23:59:59Z"), "badArgument");
    }
  }

  @Test
  public void malformedDateIsBadArgument() throws Exception {
    String[] malformed = { "2020", "2020-01", "01.01.2020", "yesterday", "2020-01-01 00:00:00Z",
        "2020-01-01T00:00:00+01:00", "2020-01-01T00:00:00.000Z" };
    for (String verb : LIST_VERBS) {
      for (String date : malformed) {
        assertOaiError(get("verb", verb, "metadataPrefix", "oai_dc", "set", "fiz", "from", date), "badArgument");
        assertOaiError(get("verb", verb, "metadataPrefix", "oai_dc", "set", "fiz", "until", date), "badArgument");
      }
    }
  }

  /** C-05: a value that looks like a date but is none has illegal syntax. */
  @Test
  public void impossibleCalendarDateIsBadArgument() throws Exception {
    for (String verb : LIST_VERBS) {
      assertOaiError(get("verb", verb, "metadataPrefix", "oai_dc", "set", "fiz", "from", "2023-13-45"),
          "badArgument");
    }
  }

  @Test
  public void impossibleTimeIsBadArgument() throws Exception {
    for (String verb : LIST_VERBS) {
      assertOaiError(get("verb", verb, "metadataPrefix", "oai_dc", "set", "fiz", "until", "2023-02-30T25:61:61Z"),
          "badArgument");
    }
  }

  /** C-05: only YYYY-MM-DD and YYYY-MM-DDThh:mm:ssZ are legal, nothing in between. */
  @Test
  public void truncatedTimestampIsBadArgument() throws Exception {
    for (String verb : LIST_VERBS) {
      assertOaiError(get("verb", verb, "metadataPrefix", "oai_dc", "set", "fiz", "from", "2020-01-01T10"),
          "badArgument");
      assertOaiError(get("verb", verb, "metadataPrefix", "oai_dc", "set", "fiz", "until", "2020-01-01T00:00:00"),
          "badArgument");
    }
  }

  // ---- the request element on badArgument (3.2, C-01) ----

  @Test
  public void getRecordBadArgumentHasBareRequestElement() throws Exception {
    assertBareRequestElement(get("verb", "GetRecord", "metadataPrefix", "oai_dc"));
  }

  @Test
  public void identifyBadArgumentHasBareRequestElement() throws Exception {
    assertBareRequestElement(get("verb", "Identify", "metadataPrefix", "oai_dc"));
  }

  @Test
  public void listIdentifiersBadArgumentHasBareRequestElement() throws Exception {
    assertBareRequestElement(get("verb", "ListIdentifiers", "set", "fiz"));
  }

  @Test
  public void listRecordsBadArgumentHasBareRequestElement() throws Exception {
    assertBareRequestElement(get("verb", "ListRecords", "metadataPrefix", "oai_dc", "from", "2020-02-01", "until",
        "2020-01-01"));
  }

  @Test
  public void listSetsBadArgumentHasBareRequestElement() throws Exception {
    assertBareRequestElement(get("verb", "ListSets", "set", "fiz"));
  }

  @Test
  public void listMetadataFormatsBadArgumentHasBareRequestElement() throws Exception {
    assertBareRequestElement(get("verb", "ListMetadataFormats", "metadataPrefix", "oai_dc"));
  }

  @Test
  public void exclusiveResumptionTokenBadArgumentHasBareRequestElement() throws Exception {
    assertBareRequestElement(get("verb", "ListRecords", "resumptionToken", "anyToken", "metadataPrefix", "oai_dc"));
  }

  // ---- several errors in one request (3.6, guidelines 8) ----

  /** S-01: every problem of the arguments is reported with an error element of its own. */
  @Test
  public void everyArgumentProblemIsReported() throws Exception {
    for (String verb : LIST_VERBS) {
      OaiResponse response = get("verb", verb, "foo", "bar", "from", "2023-13-45", "until", "yesterday");
      assertOaiError(response, "badArgument");
      // missing metadataPrefix, illegal argument foo, illegal from, illegal until
      assertEquals(response.body(), List.of("badArgument", "badArgument", "badArgument", "badArgument"),
          response.errorCodes());
      assertBareRequestElement(response);
    }
  }

  /** S-01: errors of different kinds are reported together; the request element stays bare. */
  @Test
  public void illegalArgumentAndUnknownFormatAreBothReported() throws Exception {
    OaiResponse getRecord = get("verb", "GetRecord", "identifier", EXISTING_ID, "metadataPrefix", "no_such_format",
        "foo", "bar");
    assertOaiError(getRecord, "badArgument");
    assertEquals(getRecord.body(), List.of("badArgument", "cannotDisseminateFormat"), getRecord.errorCodes());
    assertBareRequestElement(getRecord);
    for (String verb : LIST_VERBS) {
      OaiResponse response = get("verb", verb, "metadataPrefix", "no_such_format", "from", "2023-02-30");
      assertEquals(response.body(), List.of("badArgument", "cannotDisseminateFormat"), response.errorCodes());
      assertBareRequestElement(response);
    }
  }

  /** A single problem still gives a single error. */
  @Test
  public void oneProblemGivesOneError() throws Exception {
    OaiResponse response = get("verb", "Identify", "metadataPrefix", "oai_dc");
    assertEquals(response.body(), List.of("badArgument"), response.errorCodes());
  }

  // ---- cannotDisseminateFormat (4.1, 4.3, 4.5) ----

  @Test
  public void unknownMetadataPrefixIsCannotDisseminateFormat() throws Exception {
    assertOaiError(get("verb", "GetRecord", "identifier", EXISTING_ID, "metadataPrefix", "no_such_format"),
        "cannotDisseminateFormat");
    for (String verb : LIST_VERBS) {
      assertOaiError(get("verb", verb, "metadataPrefix", "no_such_format", "set", "fiz"), "cannotDisseminateFormat");
    }
  }

  /** 4.1: the format is known to the repository, but this item does not have it. */
  @Test
  public void getRecordInFormatTheItemLacksIsCannotDisseminateFormat() throws Exception {
    assertOaiError(get("verb", "GetRecord", "identifier", ID_PREFIX + ITEM_RADAR_ONLY, "metadataPrefix", "oai_dc"),
        "cannotDisseminateFormat");
  }

  // ---- idDoesNotExist (4.1, 4.4) ----

  @Test
  public void unknownIdentifierIsIdDoesNotExist() throws Exception {
    assertOaiError(get("verb", "GetRecord", "identifier", ID_PREFIX + ITEM_UNKNOWN, "metadataPrefix", "oai_dc"),
        "idDoesNotExist");
    assertOaiError(get("verb", "ListMetadataFormats", "identifier", ID_PREFIX + ITEM_UNKNOWN), "idDoesNotExist");
  }

  /** An identifier that is no oai-identifier of this repository at all. */
  @Test
  public void getRecordWithMalformedIdentifierIsIdDoesNotExist() throws Exception {
    assertOaiError(get("verb", "GetRecord", "identifier", "abc", "metadataPrefix", "oai_dc"), "idDoesNotExist");
  }

  /** C-02: the same identifier must not make ListMetadataFormats fail with HTTP 500. */
  @Test
  public void listMetadataFormatsWithMalformedIdentifierIsIdDoesNotExist() throws Exception {
    assertOaiError(get("verb", "ListMetadataFormats", "identifier", "abc"), "idDoesNotExist");
  }

  /** C-07: an identifier with another scheme or namespace is not an identifier of this repository. */
  @Test
  public void identifierWithForeignSchemeIsIdDoesNotExist() throws Exception {
    assertOaiError(get("verb", "GetRecord", "identifier", "foo:bar:10.0133/10000386", "metadataPrefix", "oai_dc"),
        "idDoesNotExist");
  }

  @Test
  public void identifierWithForeignNamespaceIsIdDoesNotExist() throws Exception {
    assertOaiError(get("verb", "GetRecord", "identifier", "oai:example.org:10.0133/10000386", "metadataPrefix",
        "oai_dc"), "idDoesNotExist");
  }

  // ---- noRecordsMatch (4.3, 4.5) ----

  @Test
  public void emptyResultIsNoRecordsMatch() throws Exception {
    for (String verb : LIST_VERBS) {
      assertOaiError(get("verb", verb, "metadataPrefix", "oai_dc", "set", SET_EMPTY), "noRecordsMatch");
    }
  }

  // ---- noMetadataFormats (4.4) ----

  /** C-10: an item without formats must give the error, not an empty ListMetadataFormats. */
  @Test
  public void itemWithoutFormatsIsNoMetadataFormats() throws Exception {
    assertOaiError(get("verb", "ListMetadataFormats", "identifier", ID_PREFIX + ITEM_NO_FORMATS),
        "noMetadataFormats");
  }
}
