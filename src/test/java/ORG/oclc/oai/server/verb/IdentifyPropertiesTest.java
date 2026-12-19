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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.Properties;

import org.junit.Test;

public class IdentifyPropertiesTest {

  private static Properties valid() {
    Properties properties = new Properties();
    properties.setProperty("Identify.repositoryName", "Test Repository");
    properties.setProperty("Identify.adminEmail", "admin@example.org");
    properties.setProperty("Identify.earliestDatestamp", "2000-01-01T00:00:00Z");
    properties.setProperty("Identify.deletedRecord", "persistent");
    properties.setProperty("AbstractCatalog.granularity", "YYYY-MM-DDThh:mm:ssZ");
    properties.setProperty("Identify.repositoryIdentifier", "example.org");
    properties.setProperty("Identify.sampleIdentifier", "oai:example.org:10.1234/5678");
    return properties;
  }

  private static String problemsOf(Properties properties) {
    return assertThrows(IllegalArgumentException.class, () -> IdentifyProperties.from(properties)).getMessage();
  }

  @Test
  public void aValidConfigurationIsRead() {
    IdentifyProperties identify = IdentifyProperties.from(valid());

    assertEquals("Test Repository", identify.getRepositoryName());
    assertEquals(List.of("admin@example.org"), identify.getAdminEmails());
    assertEquals("2000-01-01T00:00:00Z", identify.getEarliestDatestamp());
    assertEquals("persistent", identify.getDeletedRecord());
    assertEquals("YYYY-MM-DDThh:mm:ssZ", identify.getGranularity());
    assertEquals("example.org", identify.getRepositoryIdentifier());
    assertEquals("oai:example.org:10.1234/5678", identify.getSampleIdentifier());
    assertNull(identify.getDescription());
  }

  @Test
  public void everyMissingRequiredValueIsNamed() {
    String problems = problemsOf(new Properties());

    assertTrue(problems, problems.contains("Identify.repositoryName is missing"));
    assertTrue(problems, problems.contains("Identify.adminEmail is missing"));
  }

  @Test
  public void adminEmailLosesAMailtoPrefixAndMustBeAnAddress() {
    Properties properties = valid();
    properties.setProperty("Identify.adminEmail", "mailto:one@example.org, two@example.org");
    assertEquals(List.of("one@example.org", "two@example.org"), IdentifyProperties.from(properties).getAdminEmails());

    properties.setProperty("Identify.adminEmail", "nobody");
    assertTrue(problemsOf(properties).contains("Identify.adminEmail must hold e-mail addresses"));
  }

  @Test
  public void deletedRecordMustBeOneOfTheThreeValues() {
    Properties properties = valid();
    properties.setProperty("Identify.deletedRecord", "yes");

    assertTrue(problemsOf(properties).contains("Identify.deletedRecord must be one of"));
  }

  @Test
  public void anUnknownGranularityIsRejected() {
    Properties properties = valid();
    properties.setProperty("AbstractCatalog.granularity", "YYYY");

    assertTrue(problemsOf(properties).contains("AbstractCatalog.granularity must be"));
  }

  @Test
  public void dayGranularityIsRejected() {
    Properties properties = valid();
    properties.setProperty("AbstractCatalog.granularity", "YYYY-MM-DD");

    assertTrue(problemsOf(properties).contains("AbstractCatalog.granularity must be YYYY-MM-DDThh:mm:ssZ"));
  }

  @Test
  public void deletedRecordAndEarliestDatestampAreOptional() {
    Properties properties = valid();
    properties.remove("Identify.deletedRecord");
    properties.remove("Identify.earliestDatestamp");

    IdentifyProperties identify = IdentifyProperties.from(properties);

    assertNull(identify.getDeletedRecord());
    assertNull(identify.getEarliestDatestamp());
  }

  @Test
  public void earliestDatestampIsExpressedInTheGranularityOfTheRepository() {
    Properties properties = valid();
    properties.setProperty("Identify.earliestDatestamp", "2000-01-01");
    assertEquals("2000-01-01T00:00:00Z", IdentifyProperties.from(properties).getEarliestDatestamp());

    properties.setProperty("Identify.earliestDatestamp", "2000-02-30");
    assertTrue(problemsOf(properties).contains("Identify.earliestDatestamp must be a date"));
  }

  @Test
  public void theTwoRepositoryIdentifierPropertiesAreOneValue() {
    Properties properties = valid();
    properties.remove("Identify.repositoryIdentifier");
    properties.setProperty("FizRecordFactory.repositoryIdentifier", "example.org");
    assertEquals("example.org", IdentifyProperties.from(properties).getRepositoryIdentifier());

    properties.setProperty("Identify.repositoryIdentifier", "other.example.org");
    assertTrue(problemsOf(properties).contains("differ"));
  }

  @Test
  public void repositoryIdentifierMustBeADomainName() {
    Properties properties = valid();
    properties.setProperty("Identify.repositoryIdentifier", "my repository");

    assertTrue(problemsOf(properties).contains("Identify.repositoryIdentifier must be a domain name"));
  }

  @Test
  public void sampleIdentifierMustBelongToTheRepository() {
    Properties properties = valid();
    properties.setProperty("Identify.sampleIdentifier", "oai:lcoa1.loc.gov:loc.music/musdi.002");

    assertTrue(problemsOf(properties).contains("Identify.sampleIdentifier must be an identifier of this repository"));
  }

  @Test
  public void anOaiIdentifierDescriptionIsIgnoredWhenTheProviderGeneratesIt() {
    Properties properties = valid();
    properties.setProperty("Identify.description",
        "<oai-identifier xmlns=\"http://www.openarchives.org/OAI/2.0/oai-identifier\"/>");

    assertNull(IdentifyProperties.from(properties).getDescription());
  }

  @Test
  public void anotherDescriptionIsKeptAndMustBeOneWellFormedElementInItsOwnNamespace() {
    Properties properties = valid();
    String friends = "<friends xmlns=\"http://www.openarchives.org/OAI/2.0/friends/\">"
        + "<baseURL>http://oai.example.com/oai</baseURL></friends>";
    properties.setProperty("Identify.description", friends);
    assertEquals(friends, IdentifyProperties.from(properties).getDescription());

    properties.setProperty("Identify.description", "<friends>");
    assertTrue(problemsOf(properties).contains("Identify.description is not well-formed XML"));

    properties.setProperty("Identify.description", "<friends/>");
    assertTrue(problemsOf(properties).contains("Identify.description must hold exactly one XML element"));
  }
}
