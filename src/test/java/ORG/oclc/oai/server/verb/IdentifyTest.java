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

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.junit.Test;

import ORG.oclc.oai.server.catalog.AbstractCatalog;

public class IdentifyTest {

  @Test
  public void constructReportsTheConfiguredRepositoryDetails() throws Exception {
    AbstractCatalog catalog = VerbTestSupport.mockCatalogAcceptingAllParams();
    Properties properties = validProperties();
    Map<String, String> params = new LinkedHashMap<>();
    params.put("verb", "Identify");
    HttpServletRequest request = VerbTestSupport.mockRequest(params);
    HttpServletResponse response = mock(HttpServletResponse.class);

    String result = Identify.construct(VerbTestSupport.context(properties, catalog), request, response, null);

    assertTrue(result.contains("<repositoryName>Test Repository</repositoryName>"));
    assertTrue(result.contains("<baseURL>http://example.org/oai</baseURL>"));
    assertTrue(result.contains("<protocolVersion>2.0</protocolVersion>"));
    assertTrue(result.contains("<adminEmail>admin@example.org</adminEmail>"));
    assertTrue(result.contains("<earliestDatestamp>2000-01-01T00:00:00Z</earliestDatestamp>"));
    assertTrue(result.contains("<deletedRecord>no</deletedRecord>"));
    assertTrue(result.contains("<granularity>YYYY-MM-DDThh:mm:ssZ</granularity>"));
    assertTrue(result.contains("<compression>gzip</compression>"));
    assertTrue(result.contains("<compression>deflate</compression>"));
  }

  @Test
  public void constructEmitsOneAdminEmailElementPerCommaSeparatedAddress() throws Exception {
    AbstractCatalog catalog = VerbTestSupport.mockCatalogAcceptingAllParams();
    Properties properties = validProperties();
    properties.setProperty("Identify.adminEmail", "one@example.org, mailto:two@example.org");
    Map<String, String> params = new LinkedHashMap<>();
    params.put("verb", "Identify");
    HttpServletRequest request = VerbTestSupport.mockRequest(params);
    HttpServletResponse response = mock(HttpServletResponse.class);

    String result = Identify.construct(VerbTestSupport.context(properties, catalog), request, response, null);

    assertTrue(result.contains("<adminEmail>one@example.org</adminEmail>"));
    assertTrue(result.contains("<adminEmail>two@example.org</adminEmail>"));
  }

  @Test
  public void constructAnnouncesSecondsGranularityWhenNoneIsConfigured() throws Exception {
    AbstractCatalog catalog = VerbTestSupport.mockCatalogAcceptingAllParams();
    Map<String, String> params = new LinkedHashMap<>();
    params.put("verb", "Identify");
    HttpServletRequest request = VerbTestSupport.mockRequest(params);
    HttpServletResponse response = mock(HttpServletResponse.class);

    String result = Identify.construct(VerbTestSupport.context(validProperties(), catalog), request, response, null);

    assertTrue(result.contains("<granularity>YYYY-MM-DDThh:mm:ssZ</granularity>"));
  }

  @Test
  public void constructPrefersTheRepositoryInfoOfTheCatalogToTheConfiguration() throws Exception {
    AbstractCatalog catalog = VerbTestSupport.mockCatalogAcceptingAllParams();
    de.fiz_karlsruhe.model.RepositoryInfo info = new de.fiz_karlsruhe.model.RepositoryInfo();
    info.setDeletedRecord("persistent");
    info.setEarliestDatestamp("2019-05-01T10:00:00Z");
    org.mockito.Mockito.when(catalog.getRepositoryInfo()).thenReturn(info);
    Map<String, String> params = new LinkedHashMap<>();
    params.put("verb", "Identify");
    HttpServletRequest request = VerbTestSupport.mockRequest(params);
    HttpServletResponse response = mock(HttpServletResponse.class);

    String result = Identify.construct(VerbTestSupport.context(validProperties(), catalog), request, response, null);

    assertTrue(result, result.contains("<deletedRecord>persistent</deletedRecord>"));
    assertTrue(result, result.contains("<earliestDatestamp>2019-05-01T10:00:00Z</earliestDatestamp>"));
  }

  @Test
  public void constructUsesTheConfiguredEarliestDatestampForARepositoryWithoutRecords() throws Exception {
    AbstractCatalog catalog = VerbTestSupport.mockCatalogAcceptingAllParams();
    de.fiz_karlsruhe.model.RepositoryInfo info = new de.fiz_karlsruhe.model.RepositoryInfo();
    info.setDeletedRecord("no");
    org.mockito.Mockito.when(catalog.getRepositoryInfo()).thenReturn(info);
    Map<String, String> params = new LinkedHashMap<>();
    params.put("verb", "Identify");
    HttpServletRequest request = VerbTestSupport.mockRequest(params);
    HttpServletResponse response = mock(HttpServletResponse.class);

    String result = Identify.construct(VerbTestSupport.context(validProperties(), catalog), request, response, null);

    assertTrue(result, result.contains("<earliestDatestamp>2000-01-01T00:00:00Z</earliestDatestamp>"));
  }

  @Test(expected = OAIServiceUnavailableException.class)
  public void constructSignalsServiceUnavailableWithoutADeletedRecordPolicy() throws Exception {
    AbstractCatalog catalog = VerbTestSupport.mockCatalogAcceptingAllParams();
    Properties properties = validProperties();
    properties.remove("Identify.deletedRecord");
    Map<String, String> params = new LinkedHashMap<>();
    params.put("verb", "Identify");
    HttpServletRequest request = VerbTestSupport.mockRequest(params);
    HttpServletResponse response = mock(HttpServletResponse.class);

    Identify.construct(VerbTestSupport.context(properties, catalog), request, response, null);
  }

  @Test
  public void constructUsesTheConfiguredBaseUrlInsteadOfTheRequestUrlWhenSet() throws Exception {
    AbstractCatalog catalog = VerbTestSupport.mockCatalogAcceptingAllParams();
    Properties properties = validProperties();
    properties.setProperty("OAIHandler.baseURL", "https://oai.example.org/provider");
    Map<String, String> params = new LinkedHashMap<>();
    params.put("verb", "Identify");
    HttpServletRequest request = VerbTestSupport.mockRequest(params);
    HttpServletResponse response = mock(HttpServletResponse.class);

    String result = Identify.construct(VerbTestSupport.context(properties, catalog), request, response, null);

    assertTrue(result.contains("<baseURL>https://oai.example.org/provider</baseURL>"));
  }

  @Test
  public void constructReturnsBadArgumentWhenTheVerbParamIsMissing() throws Exception {
    AbstractCatalog catalog = VerbTestSupport.mockCatalogAcceptingAllParams();
    HttpServletRequest request = VerbTestSupport.mockRequest(new LinkedHashMap<>());
    HttpServletResponse response = mock(HttpServletResponse.class);

    String result = Identify.construct(VerbTestSupport.context(new Properties(), catalog), request, response, null);

    assertTrue(result.contains("<error code=\"badArgument\">"));
  }

  @Test
  public void constructWritesABareRequestElementOnBadArgument() throws Exception {
    AbstractCatalog catalog = VerbTestSupport.mockCatalogAcceptingAllParams();
    Map<String, String> params = new LinkedHashMap<>();
    params.put("verb", "Identify");
    params.put("metadataPrefix", "oai_dc");
    HttpServletRequest request = VerbTestSupport.mockRequest(params);
    HttpServletResponse response = mock(HttpServletResponse.class);

    String result = Identify.construct(VerbTestSupport.context(validProperties(), catalog), request, response, null);

    assertTrue(result, result.contains("<request>http://example.org/oai</request><error code=\"badArgument\">"));
  }

  @Test
  public void constructXmlEncodesTheRepositoryName() throws Exception {
    AbstractCatalog catalog = VerbTestSupport.mockCatalogAcceptingAllParams();
    Properties properties = validProperties();
    properties.setProperty("Identify.repositoryName", "Research & Data <Repository>");
    Map<String, String> params = new LinkedHashMap<>();
    params.put("verb", "Identify");
    HttpServletRequest request = VerbTestSupport.mockRequest(params);
    HttpServletResponse response = mock(HttpServletResponse.class);

    String result = Identify.construct(VerbTestSupport.context(properties, catalog), request, response, null);

    assertTrue(result,
        result.contains("<repositoryName>Research &amp; Data &lt;Repository&gt;</repositoryName>"));
  }

  @Test
  public void constructDescribesTheOaiIdentifiersOfTheRepository() throws Exception {
    AbstractCatalog catalog = VerbTestSupport.mockCatalogAcceptingAllParams();
    Properties properties = validProperties();
    properties.setProperty("Identify.repositoryIdentifier", "example.org");
    properties.setProperty("Identify.sampleIdentifier", "oai:example.org:10.1234/5678");
    // a copied sample must not replace the description of the identifiers in use
    properties.setProperty("Identify.description",
        "<oai-identifier xmlns=\"http://www.openarchives.org/OAI/2.0/oai-identifier\"><scheme>oai</scheme>"
            + "<repositoryIdentifier>lcoa1.loc.gov</repositoryIdentifier><delimiter>:</delimiter>"
            + "<sampleIdentifier>oai:lcoa1.loc.gov:loc.music/musdi.002</sampleIdentifier></oai-identifier>");
    Map<String, String> params = new LinkedHashMap<>();
    params.put("verb", "Identify");
    HttpServletRequest request = VerbTestSupport.mockRequest(params);
    HttpServletResponse response = mock(HttpServletResponse.class);

    String result = Identify.construct(VerbTestSupport.context(properties, catalog), request, response, null);

    assertTrue(result, result.contains("<repositoryIdentifier>example.org</repositoryIdentifier>"));
    assertTrue(result, result.contains("<sampleIdentifier>oai:example.org:10.1234/5678</sampleIdentifier>"));
    assertFalse(result, result.contains("lcoa1.loc.gov"));
  }

  static Properties validProperties() {
    Properties properties = new Properties();
    properties.setProperty("Identify.repositoryName", "Test Repository");
    properties.setProperty("Identify.adminEmail", "mailto:admin@example.org");
    properties.setProperty("Identify.earliestDatestamp", "2000-01-01");
    properties.setProperty("Identify.deletedRecord", "no");
    return properties;
  }
}
