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

import static de.fiz_karlsruhe.integration.conformance.ConformanceMockExpectations.ITEM_DELETED;
import static de.fiz_karlsruhe.integration.conformance.ConformanceMockExpectations.MARK_EMPTY_PAGE;
import static de.fiz_karlsruhe.integration.conformance.ConformanceMockExpectations.MARK_PAGE_2;
import static de.fiz_karlsruhe.integration.conformance.ConformanceMockExpectations.PAGED_TOTAL;
import static de.fiz_karlsruhe.integration.conformance.ConformanceMockExpectations.PAGE_1_DELETED;
import static de.fiz_karlsruhe.integration.conformance.ConformanceMockExpectations.PAGE_1_FIRST;
import static de.fiz_karlsruhe.integration.conformance.ConformanceMockExpectations.PAGE_2_LAST;
import static de.fiz_karlsruhe.integration.conformance.ConformanceMockExpectations.SET_PAGED;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.Test;

/**
 * Records, headers and deleted records (2.4 - 2.6), and flow control with resumption tokens
 * (3.5) for GetRecord, ListIdentifiers and ListRecords.
 *
 * <p>Not covered, because the mocked backend decides these: which records a date range or a set
 * selects (2.7), and whether a resumed list stays complete while items change (3.5.1, C-09).
 */
public class RecordsAndFlowControlConformanceIT extends ConformanceTestBase {

  private static final String[] LIST_VERBS = { "ListIdentifiers", "ListRecords" };

  private static final String SET_SPEC = "[A-Za-z0-9\\-_.!~*'()]+(:[A-Za-z0-9\\-_.!~*'()]+)*";

  private static final String OAI_DC_NAMESPACE = "http://www.openarchives.org/OAI/2.0/oai_dc/";

  // ---- records and headers ----

  /** 4.1: GetRecord returns the record of the requested identifier with its metadata. */
  @Test
  public void getRecordReturnsTheRequestedRecord() throws Exception {
    OaiResponse response = get("verb", "GetRecord", "identifier", EXISTING_ID, "metadataPrefix", "oai_dc");
    assertSuccess(response);
    assertEquals(1, response.count("/o:OAI-PMH/o:GetRecord/o:record"));
    assertEquals(EXISTING_ID, response.text("//o:record/o:header/o:identifier"));
    assertEquals(1, response.count("//o:record/o:metadata/oai_dc:dc"));
  }

  /** 2.5.1: a deleted record has a header with status deleted and no metadata. */
  @Test
  public void getRecordOfDeletedRecordHasNoMetadata() throws Exception {
    OaiResponse response = get("verb", "GetRecord", "identifier", ID_PREFIX + ITEM_DELETED, "metadataPrefix",
        "oai_dc");
    assertSuccess(response);
    assertEquals("deleted", response.text("//o:record/o:header/@status"));
    assertEquals(0, response.count("//o:record/o:metadata"));
    assertEquals(0, response.count("//o:record/o:about"));
  }

  /** 2.4, 2.5, 2.6, 3.3.2: identifier, datestamp and setSpec of every header are well-formed. */
  @Test
  public void headersAreWellFormed() throws Exception {
    String granularity = get("verb", "Identify").text("/o:OAI-PMH/o:Identify/o:granularity");
    String datestampPattern = "YYYY-MM-DD".equals(granularity) ? "\\d{4}-\\d{2}-\\d{2}" : UTC_SECONDS;
    for (String verb : LIST_VERBS) {
      OaiResponse response = get("verb", verb, "metadataPrefix", "oai_dc", "set", SET_PAGED);
      assertSuccess(response);
      assertEquals(2, response.count("//o:header"));
      for (String identifier : response.texts("//o:header/o:identifier")) {
        assertTrue(verb + ": identifier " + identifier + " is no oai-identifier of this repository",
            identifier.startsWith(ID_PREFIX));
      }
      for (String datestamp : response.texts("//o:header/o:datestamp")) {
        assertTrue(verb + ": datestamp " + datestamp + " does not have the granularity " + granularity,
            datestamp.matches(datestampPattern));
      }
      for (String setSpec : response.texts("//o:header/o:setSpec")) {
        assertTrue(verb + ": illegal setSpec " + setSpec, setSpec.matches(SET_SPEC));
      }
      assertTrue(verb + ": the header must name the set the record was selected by",
          response.texts("//o:header/o:setSpec").contains(SET_PAGED));
    }
  }

  /** 2.5.1: with deletedRecord other than "no", list responses include the deleted records. */
  @Test
  public void listsIncludeDeletedRecordsWithoutMetadata() throws Exception {
    OaiResponse identifiers = get("verb", "ListIdentifiers", "metadataPrefix", "oai_dc", "set", SET_PAGED);
    assertSuccess(identifiers);
    assertEquals(List.of(ID_PREFIX + PAGE_1_DELETED),
        identifiers.texts("//o:header[@status='deleted']/o:identifier"));

    OaiResponse records = get("verb", "ListRecords", "metadataPrefix", "oai_dc", "set", SET_PAGED);
    assertSuccess(records);
    assertEquals(0, records.count("//o:record[o:header/@status='deleted']/o:metadata"));
    assertEquals(1, records.count("//o:record[not(o:header/@status)]/o:metadata"));
  }

  /** 2.5.1: a repository that says deletedRecord "no" must not reveal a deleted status. */
  @Test
  public void deletedStatusIsOnlyRevealedIfIdentifySaysSo() throws Exception {
    String deletedRecord = get("verb", "Identify").text("/o:OAI-PMH/o:Identify/o:deletedRecord");
    OaiResponse identifiers = get("verb", "ListIdentifiers", "metadataPrefix", "oai_dc", "set", SET_PAGED);
    if (identifiers.count("//o:header[@status='deleted']") > 0) {
      assertFalse("Identify says deletedRecord=no, but headers reveal a deleted status", "no".equals(deletedRecord));
    }
  }

  /**
   * 3.4: the metadata root declares the namespace of the format and the schema location that
   * ListMetadataFormats announces for it.
   */
  @Test
  public void metadataDeclaresNamespaceAndSchemaOfItsFormat() throws Exception {
    assertMetadataMatchesFormat(get("verb", "ListRecords", "metadataPrefix", "oai_dc", "set", SET_PAGED));
  }

  /**
   * C-13: the provider passes on what the backend delivers, and the backend checks every
   * content against its format. The fixture is a content as the backend accepts it.
   */
  @Test
  public void metadataOfExistingFixtureDeclaresNamespaceAndSchemaOfItsFormat() throws Exception {
    assertMetadataMatchesFormat(get("verb", "GetRecord", "identifier", EXISTING_ID, "metadataPrefix", "oai_dc"));
  }

  /** 3.3.1: YYYY-MM-DD must be accepted for from and until, whatever the granularity. */
  @Test
  public void dayGranularityIsAccepted() throws Exception {
    for (String verb : LIST_VERBS) {
      OaiResponse response = get("verb", verb, "metadataPrefix", "oai_dc", "set", SET_PAGED, "from", "2019-01-01",
          "until", "2021-12-31");
      assertSuccess(response);
      assertEquals(Map.of("verb", verb, "metadataPrefix", "oai_dc", "set", SET_PAGED, "from", "2019-01-01", "until",
          "2021-12-31"), response.requestAttributes());
    }
  }

  // ---- flow control ----

  /** 3.5: an incomplete list carries a resumptionToken. */
  @Test
  public void incompleteListCarriesResumptionToken() throws Exception {
    for (String verb : LIST_VERBS) {
      OaiResponse firstPage = get("verb", verb, "metadataPrefix", "oai_dc", "set", SET_PAGED);
      assertSuccess(firstPage);
      assertEquals(1, firstPage.count("//o:resumptionToken"));
      assertFalse(verb + ": the token of an incomplete list must not be empty",
          firstPage.text("//o:resumptionToken").isEmpty());
      assertEquals(Long.toString(PAGED_TOTAL), firstPage.text("//o:resumptionToken/@completeListSize"));
      assertEquals("S-03, guidelines 5.5: the cursor of the first response is 0", "0",
          firstPage.text("//o:resumptionToken/@cursor"));
      assertEquals("S-02, guidelines 5.4: tokens do not expire, so there is no expirationDate", 0,
          firstPage.count("//o:resumptionToken/@expirationDate"));
    }
  }

  /**
   * S-03, guidelines 5.5: a repository that gives completeListSize and cursor does so in every
   * response of the list. The cursor counts the entries delivered before the response.
   */
  @Test
  public void cursorCountsTheEntriesDeliveredBefore() throws Exception {
    for (String verb : LIST_VERBS) {
      OaiResponse firstPage = get("verb", verb, "metadataPrefix", "oai_dc", "set", SET_PAGED);
      int onFirstPage = firstPage.count("//o:header");
      OaiResponse lastPage = get("verb", verb, "resumptionToken", firstPage.text("//o:resumptionToken"));
      assertSuccess(lastPage);
      assertEquals(verb + ": cursor of the second response", Integer.toString(onFirstPage),
          lastPage.text("//o:resumptionToken/@cursor"));
      assertEquals(verb + ": completeListSize of the second response", Long.toString(PAGED_TOTAL),
          lastPage.text("//o:resumptionToken/@completeListSize"));
    }
  }

  /** 3.5: the response that completes the list carries an empty resumptionToken. */
  @Test
  public void lastPageCarriesEmptyResumptionToken() throws Exception {
    for (String verb : LIST_VERBS) {
      String token = get("verb", verb, "metadataPrefix", "oai_dc", "set", SET_PAGED).text("//o:resumptionToken");
      OaiResponse lastPage = get("verb", verb, "resumptionToken", token);
      assertSuccess(lastPage);
      assertEquals(List.of(ID_PREFIX + PAGE_2_LAST), lastPage.texts("//o:header/o:identifier"));
      assertEquals(verb + ": the last page needs a resumptionToken element", 1, lastPage.count("//o:resumptionToken"));
      assertEquals(verb + ": the token on the last page must be empty", "", lastPage.text("//o:resumptionToken"));
      assertEquals(Map.of("verb", verb, "resumptionToken", token), lastPage.requestAttributes());
    }
  }

  /** 3.5: a harvester that follows the tokens gets every record exactly once. */
  @Test
  public void followingTheTokensYieldsTheCompleteList() throws Exception {
    for (String verb : LIST_VERBS) {
      List<String> harvested = new ArrayList<>();
      OaiResponse page = get("verb", verb, "metadataPrefix", "oai_dc", "set", SET_PAGED);
      for (int requests = 1; requests <= 10; requests++) {
        assertSuccess(page);
        harvested.addAll(page.texts("//o:header/o:identifier"));
        String token = page.text("//o:resumptionToken");
        if (token.isEmpty()) {
          break;
        }
        page = get("verb", verb, "resumptionToken", token);
      }
      assertEquals(verb, List.of(ID_PREFIX + PAGE_1_FIRST, ID_PREFIX + PAGE_1_DELETED, ID_PREFIX + PAGE_2_LAST),
          harvested);
    }
  }

  /** 3.5.1, guidelines 5.3: re-issuing a request with the same token gives the same list. */
  @Test
  public void reissuedTokenGivesTheSameList() throws Exception {
    for (String verb : LIST_VERBS) {
      String token = get("verb", verb, "metadataPrefix", "oai_dc", "set", SET_PAGED).text("//o:resumptionToken");
      OaiResponse first = get("verb", verb, "resumptionToken", token);
      OaiResponse second = get("verb", verb, "resumptionToken", token);
      assertSuccess(first);
      assertEquals(first.texts("//o:header/o:identifier"), second.texts("//o:header/o:identifier"));
      assertEquals(first.text("//o:resumptionToken"), second.text("//o:resumptionToken"));
    }
  }

  /** 3.5: a list that fits into one response needs no token; if there is one, it is empty. */
  @Test
  public void completeListHasNoPendingToken() throws Exception {
    for (String verb : LIST_VERBS) {
      OaiResponse response = get("verb", verb, "metadataPrefix", "oai_dc", "set", "fiz");
      assertSuccess(response);
      assertEquals("", response.text("//o:resumptionToken"));
    }
  }

  /** 3.6: an invalid resumptionToken is a badResumptionToken. */
  @Test
  public void invalidTokenIsBadResumptionToken() throws Exception {
    String[] invalid = {
        "garbage",
        "rows=abc@@searchMark=" + MARK_PAGE_2 + "@@total=150@@metadataPrefix=oai_dc",
        "rows=100@@total=150@@metadataPrefix=oai_dc",
        "rows=100@@searchMark=" + MARK_PAGE_2 + "@@from=2021-01-01@@until=2020-01-01@@total=150@@metadataPrefix=oai_dc",
    };
    for (String verb : LIST_VERBS) {
      for (String token : invalid) {
        assertOaiError(get("verb", verb, "resumptionToken", token), "badResumptionToken");
      }
    }
  }

  /** A token that points behind the end of the list is no longer valid. */
  @Test
  public void exhaustedTokenIsBadResumptionToken() throws Exception {
    String token = "rows=100@@searchMark=" + MARK_EMPTY_PAGE + "@@set=" + SET_PAGED
        + "@@total=150@@metadataPrefix=oai_dc";
    for (String verb : LIST_VERBS) {
      assertOaiError(get("verb", verb, "resumptionToken", token), "badResumptionToken");
    }
  }

  /** C-08: a token that lost its metadataPrefix must not end in HTTP 500. */
  @Test
  public void tokenWithoutMetadataPrefixIsBadResumptionToken() throws Exception {
    String token = "rows=100@@searchMark=" + MARK_PAGE_2 + "@@set=" + SET_PAGED + "@@total=150";
    for (String verb : LIST_VERBS) {
      assertOaiError(get("verb", verb, "resumptionToken", token), "badResumptionToken");
    }
  }

  /** C-08: a token with a metadataPrefix the repository does not have must not end in HTTP 500. */
  @Test
  public void tokenWithUnknownMetadataPrefixIsBadResumptionToken() throws Exception {
    String token = "rows=100@@searchMark=" + MARK_PAGE_2 + "@@set=" + SET_PAGED
        + "@@total=150@@metadataPrefix=no_such_format";
    for (String verb : LIST_VERBS) {
      assertOaiError(get("verb", verb, "resumptionToken", token), "badResumptionToken");
    }
  }

  private static void assertMetadataMatchesFormat(OaiResponse response) throws Exception {
    assertSuccess(response);
    String announcedSchema = get("verb", "ListMetadataFormats")
        .text("//o:metadataFormat[o:metadataPrefix='oai_dc']/o:schema");
    assertTrue(response.describe() + ": no metadata to check", response.count("//o:metadata/*") > 0);
    for (org.w3c.dom.Node root : response.nodes("//o:metadata/*")) {
      assertEquals(OAI_DC_NAMESPACE, root.getNamespaceURI());
      String schemaLocation = ((org.w3c.dom.Element) root)
          .getAttributeNS("http://www.w3.org/2001/XMLSchema-instance", "schemaLocation").trim();
      assertEquals(response.describe() + ": xsi:schemaLocation of the metadata root",
          OAI_DC_NAMESPACE + " " + announcedSchema, schemaLocation.replaceAll("\\s+", " "));
    }
  }
}
