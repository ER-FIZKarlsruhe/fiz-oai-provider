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
import static de.fiz_karlsruhe.integration.conformance.ConformanceMockExpectations.ITEM_RADAR_ONLY;
import static de.fiz_karlsruhe.integration.conformance.ConformanceMockExpectations.SET_TOKEN_EMPTY_PAGE;
import static de.fiz_karlsruhe.integration.conformance.ConformanceMockExpectations.SET_TOKEN_LAST_PAGE;
import static de.fiz_karlsruhe.integration.conformance.ConformanceMockExpectations.SET_TOKEN_REJECTED;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.List;

import org.junit.Test;

/**
 * The verbs that describe the repository: Identify (4.2), ListMetadataFormats (4.4) and
 * ListSets (4.6). The Identify tests check the configuration the integration tests run with
 * (src/main/webapp/WEB-INF/oaicat.properties), which is also the template for deployments.
 */
public class RepositoryDescriptionConformanceIT extends ConformanceTestBase {

  private static final String IDENTIFY = "/o:OAI-PMH/o:Identify/";

  private static final String SET_SPEC = "[A-Za-z0-9\\-_.!~*'()]+(:[A-Za-z0-9\\-_.!~*'()]+)*";

  private static final String METADATA_PREFIX = "[A-Za-z0-9\\-_.!~*'()]+";

  // ---- Identify ----

  /** 4.2: the required elements, each with a legal value. */
  @Test
  public void identifyHasTheRequiredElements() throws Exception {
    OaiResponse identify = get("verb", "Identify");
    assertSuccess(identify);
    assertFalse("repositoryName is empty", identify.text(IDENTIFY + "o:repositoryName").isEmpty());
    assertEquals("2.0", identify.text(IDENTIFY + "o:protocolVersion"));
    assertTrue("adminEmail is missing", identify.count(IDENTIFY + "o:adminEmail") >= 1);
    assertTrue("deletedRecord " + identify.text(IDENTIFY + "o:deletedRecord"),
        List.of("no", "transient", "persistent").contains(identify.text(IDENTIFY + "o:deletedRecord")));
    assertTrue("granularity " + identify.text(IDENTIFY + "o:granularity"),
        List.of("YYYY-MM-DD", "YYYY-MM-DDThh:mm:ssZ").contains(identify.text(IDENTIFY + "o:granularity")));
  }

  /** 3.1.1, 4.2: the baseURL is the URL the requests go to, and the one in the request element. */
  @Test
  public void identifyBaseUrlIsTheRequestUrl() throws Exception {
    OaiResponse identify = get("verb", "Identify");
    assertEquals(BASE_URL, identify.text(IDENTIFY + "o:baseURL"));
    assertEquals(BASE_URL, identify.requestText());
  }

  /** 4.2: earliestDatestamp is expressed in the granularity the repository announces. */
  @Test
  public void earliestDatestampHasTheAnnouncedGranularity() throws Exception {
    OaiResponse identify = get("verb", "Identify");
    String granularity = identify.text(IDENTIFY + "o:granularity");
    String earliestDatestamp = identify.text(IDENTIFY + "o:earliestDatestamp");
    String pattern = "YYYY-MM-DD".equals(granularity) ? "\\d{4}-\\d{2}-\\d{2}" : UTC_SECONDS;
    assertTrue("earliestDatestamp " + earliestDatestamp + " does not have the granularity " + granularity,
        earliestDatestamp.matches(pattern));
  }

  /** C-11, C-12: the backend knows its deleted-record policy and its earliest datestamp. */
  @Test
  public void deletedRecordAndEarliestDatestampComeFromTheBackend() throws Exception {
    OaiResponse identify = get("verb", "Identify");
    assertEquals("persistent", identify.text(IDENTIFY + "o:deletedRecord"));
    assertEquals("2000-01-01T00:00:00Z", identify.text(IDENTIFY + "o:earliestDatestamp"));
  }

  /** C-04: the backend stores datestamps with seconds, so this is the only granularity. */
  @Test
  public void granularityIsSeconds() throws Exception {
    assertEquals("YYYY-MM-DDThh:mm:ssZ", get("verb", "Identify").text(IDENTIFY + "o:granularity"));
  }

  /** C-11: adminEmail holds an e-mail address, not a mailto: URI. */
  @Test
  public void adminEmailIsAnEmailAddress() throws Exception {
    for (String adminEmail : get("verb", "Identify").texts(IDENTIFY + "o:adminEmail")) {
      assertTrue("adminEmail " + adminEmail + " is not a plain e-mail address",
          adminEmail.matches("[^\\s:@]+@([^\\s:@]+\\.)+[^\\s:@]+"));
    }
  }

  /**
   * C-11, oai-identifier guidelines 3: the oai-identifier description names the namespace this
   * repository uses in its identifiers, and its sample identifier follows the scheme.
   */
  @Test
  public void oaiIdentifierDescriptionMatchesTheIdentifiersInUse() throws Exception {
    OaiResponse identify = get("verb", "Identify");
    String description = IDENTIFY + "o:description/oid:oai-identifier/";
    assertEquals("an oai-identifier description is expected", 1,
        identify.count(IDENTIFY + "o:description/oid:oai-identifier"));
    assertEquals("oai", identify.text(description + "oid:scheme"));
    assertEquals(":", identify.text(description + "oid:delimiter"));
    assertEquals(REPOSITORY_IDENTIFIER, identify.text(description + "oid:repositoryIdentifier"));
    assertTrue("sampleIdentifier " + identify.text(description + "oid:sampleIdentifier"),
        identify.text(description + "oid:sampleIdentifier").startsWith(ID_PREFIX));
  }

  // ---- ListMetadataFormats ----

  /** 2.5, 3.4: oai_dc is mandatory, with the reserved namespace and schema. */
  @Test
  public void oaiDcIsAnnouncedWithReservedNamespaceAndSchema() throws Exception {
    OaiResponse formats = get("verb", "ListMetadataFormats");
    assertSuccess(formats);
    String oaiDc = "//o:metadataFormat[o:metadataPrefix='oai_dc']/";
    assertEquals(1, formats.count("//o:metadataFormat[o:metadataPrefix='oai_dc']"));
    assertEquals("http://www.openarchives.org/OAI/2.0/oai_dc.xsd", formats.text(oaiDc + "o:schema"));
    assertEquals("http://www.openarchives.org/OAI/2.0/oai_dc/", formats.text(oaiDc + "o:metadataNamespace"));
  }

  /** 3.4, 4.4: every format has a legal, unique prefix, a schema URL and a namespace. */
  @Test
  public void everyFormatIsFullyDescribed() throws Exception {
    OaiResponse formats = get("verb", "ListMetadataFormats");
    List<String> prefixes = formats.texts("//o:metadataFormat/o:metadataPrefix");
    assertEquals("metadataPrefixes are not unique: " + prefixes, prefixes.size(), new HashSet<>(prefixes).size());
    for (String prefix : prefixes) {
      assertTrue("illegal metadataPrefix " + prefix, prefix.matches(METADATA_PREFIX));
      String format = "//o:metadataFormat[o:metadataPrefix='" + prefix + "']/";
      assertTrue(prefix + ": schema " + formats.text(format + "o:schema"),
          formats.text(format + "o:schema").matches("https?://\\S+"));
      assertFalse(prefix + ": metadataNamespace is empty", formats.text(format + "o:metadataNamespace").isEmpty());
    }
  }

  /** 4.4: with an identifier, the formats of that item are listed. */
  @Test
  public void formatsOfAnItemAreListed() throws Exception {
    List<String> repositoryFormats = get("verb", "ListMetadataFormats").texts("//o:metadataFormat/o:metadataPrefix");

    OaiResponse existing = get("verb", "ListMetadataFormats", "identifier", EXISTING_ID);
    assertSuccess(existing);
    List<String> itemFormats = existing.texts("//o:metadataFormat/o:metadataPrefix");
    assertTrue("item formats " + itemFormats, itemFormats.contains("oai_dc"));
    assertTrue("item formats " + itemFormats + " are not all repository formats " + repositoryFormats,
        repositoryFormats.containsAll(itemFormats));

    OaiResponse radarOnly = get("verb", "ListMetadataFormats", "identifier", ID_PREFIX + ITEM_RADAR_ONLY);
    assertSuccess(radarOnly);
    assertEquals(List.of("radar"), radarOnly.texts("//o:metadataFormat/o:metadataPrefix"));
  }

  /** 4.4: a deleted item has no formats to offer. */
  @Test
  public void deletedItemHasNoMetadataFormats() throws Exception {
    assertOaiError(get("verb", "ListMetadataFormats", "identifier", ID_PREFIX + ITEM_DELETED), "noMetadataFormats");
  }

  // ---- ListSets ----

  /** 2.6, 4.6: every set has a legal, unique setSpec and a name. */
  @Test
  public void setsAreFullyDescribed() throws Exception {
    OaiResponse sets = get("verb", "ListSets");
    assertSuccess(sets);
    assertTrue("no sets listed", sets.count("//o:set") > 0);
    assertEquals(sets.count("//o:set"), sets.count("//o:set[normalize-space(o:setName) != '']"));
    List<String> setSpecs = sets.texts("//o:set/o:setSpec");
    assertEquals("setSpecs are not unique: " + setSpecs, setSpecs.size(), new HashSet<>(setSpecs).size());
    for (String setSpec : setSpecs) {
      assertTrue("illegal setSpec " + setSpec, setSpec.matches(SET_SPEC));
    }
  }

  /** 3.5: the last page of a set list carries an empty resumptionToken. */
  @Test
  public void lastPageOfSetsCarriesEmptyResumptionToken() throws Exception {
    OaiResponse lastPage = get("verb", "ListSets", "resumptionToken", SET_TOKEN_LAST_PAGE);
    assertSuccess(lastPage);
    assertEquals(List.of("institution:last"), lastPage.texts("//o:set/o:setSpec"));
    assertEquals(1, lastPage.count("//o:resumptionToken"));
    assertEquals("", lastPage.text("//o:resumptionToken"));
  }

  /** 3.6: a token the backend rejects is a badResumptionToken. */
  @Test
  public void rejectedSetTokenIsBadResumptionToken() throws Exception {
    assertOaiError(get("verb", "ListSets", "resumptionToken", SET_TOKEN_REJECTED), "badResumptionToken");
  }

  /** C-10: a resumed page without sets must not become a ListSets element without content. */
  @Test
  public void emptySetPageKeepsTheResponseValid() throws Exception {
    OaiResponse response = get("verb", "ListSets", "resumptionToken", SET_TOKEN_EMPTY_PAGE);
    assertNull(response.describe() + ": response must validate against OAI-PMH.xsd\n" + response.body(),
        response.schemaError());
  }
}
