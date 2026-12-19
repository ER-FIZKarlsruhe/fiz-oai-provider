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

import static de.fiz_karlsruhe.integration.conformance.ConformanceMockExpectations.ITEM_BACKEND_500;
import static de.fiz_karlsruhe.integration.conformance.ConformanceMockExpectations.MARK_PAGE_2;
import static de.fiz_karlsruhe.integration.conformance.ConformanceMockExpectations.MARK_REJECTED;
import static de.fiz_karlsruhe.integration.conformance.ConformanceMockExpectations.SET_BACKEND_400;
import static de.fiz_karlsruhe.integration.conformance.ConformanceMockExpectations.SET_BACKEND_401;
import static de.fiz_karlsruhe.integration.conformance.ConformanceMockExpectations.SET_BACKEND_500;
import static de.fiz_karlsruhe.integration.conformance.ConformanceMockExpectations.SET_PAGED;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Finding C-03: a failing backend is a server problem and has to be reported through the HTTP
 * status (3.1.2.2). The OAI-PMH errors idDoesNotExist, noRecordsMatch and badResumptionToken
 * tell a harvester that there is nothing (more) to harvest, which is wrong in this situation:
 * an incremental harvester moves on and never returns for the records it missed.
 */
public class BackendFailureConformanceIT extends ConformanceTestBase {

  private static final String[] LIST_VERBS = { "ListIdentifiers", "ListRecords" };

  @Test
  public void getRecordReportsBackendFailureAsServerError() throws Exception {
    assertServerError(get("verb", "GetRecord", "identifier", ID_PREFIX + ITEM_BACKEND_500, "metadataPrefix",
        "oai_dc"));
  }

  @Test
  public void listMetadataFormatsReportsBackendFailureAsServerError() throws Exception {
    assertServerError(get("verb", "ListMetadataFormats", "identifier", ID_PREFIX + ITEM_BACKEND_500));
  }

  @Test
  public void listReportsBackendFailureAsServerError() throws Exception {
    for (String verb : LIST_VERBS) {
      assertServerError(get("verb", verb, "metadataPrefix", "oai_dc", "set", SET_BACKEND_500));
    }
  }

  /** The backend answers 401 if the provider's API key is missing or wrong. */
  @Test
  public void listReportsRejectedBackendCredentialsAsServerError() throws Exception {
    for (String verb : LIST_VERBS) {
      assertServerError(get("verb", verb, "metadataPrefix", "oai_dc", "set", SET_BACKEND_401));
    }
  }

  /** The request passed the provider's own checks, so a backend 400 is not the harvester's fault. */
  @Test
  public void listReportsBackendRejectionAsServerError() throws Exception {
    for (String verb : LIST_VERBS) {
      assertServerError(get("verb", verb, "metadataPrefix", "oai_dc", "set", SET_BACKEND_400));
    }
  }

  /** A failure in the middle of a harvest must not invalidate the token. */
  @Test
  public void resumedListReportsBackendFailureAsServerError() throws Exception {
    String token = "rows=100@@searchMark=" + MARK_PAGE_2 + "@@set=" + SET_BACKEND_500
        + "@@total=150@@metadataPrefix=oai_dc";
    for (String verb : LIST_VERBS) {
      assertServerError(get("verb", verb, "resumptionToken", token));
    }
  }

  /** 3.1.2.2: the harvester is told when to try again. */
  @Test
  public void backendFailureIsAnsweredWith503AndRetryAfter() throws Exception {
    OaiResponse response = get("verb", "ListIdentifiers", "metadataPrefix", "oai_dc", "set", SET_BACKEND_500);

    assertEquals(response.describe(), 503, response.status());
    assertTrue("Retry-After is missing", response.header("Retry-After").isPresent());
    assertTrue("Retry-After " + response.header("Retry-After").get(),
        response.header("Retry-After").get().matches("\\d+"));
  }

  /** C-09: a searchMark the backend cannot use is the harvester's stale or damaged token. */
  @Test
  public void resumedListReportsARejectedSearchMarkAsBadResumptionToken() throws Exception {
    String token = "rows=100@@searchMark=" + MARK_REJECTED + "@@set=" + SET_PAGED
        + "@@total=150@@metadataPrefix=oai_dc";
    for (String verb : LIST_VERBS) {
      assertOaiError(get("verb", verb, "resumptionToken", token), "badResumptionToken");
    }
  }
}
