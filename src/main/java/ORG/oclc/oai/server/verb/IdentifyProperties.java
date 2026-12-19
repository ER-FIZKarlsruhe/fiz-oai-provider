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

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import java.util.regex.Pattern;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import ORG.oclc.oai.server.catalog.AbstractCatalog;
import ORG.oclc.oai.util.OAIUtil;

/**
 * The values of the Identify response (OAI-PMH 4.2), read from the configuration and checked
 * against the value spaces of OAI-PMH.xsd and oai-identifier.xsd. OAIHandler calls
 * {@link #from(Properties)} at startup, so a provider with an invalid Identify configuration
 * does not start instead of answering with a response harvesters cannot parse.
 */
public final class IdentifyProperties {

  private static final Logger LOGGER = LogManager.getLogger(IdentifyProperties.class);

  /** The namespace-identifier of the oai-identifiers of this repository. */
  public static final String REPOSITORY_IDENTIFIER = "Identify.repositoryIdentifier";

  /** Former second place to configure the same value; still read, so deployments keep working. */
  public static final String LEGACY_REPOSITORY_IDENTIFIER = "FizRecordFactory.repositoryIdentifier";

  private static final String OAI_IDENTIFIER_NAMESPACE = "http://www.openarchives.org/OAI/2.0/oai-identifier";

  private static final String OAI_NAMESPACE = "http://www.openarchives.org/OAI/2.0/";

  /** emailType of OAI-PMH.xsd, without the characters that would make it a URI or a list. */
  private static final Pattern EMAIL = Pattern.compile("[^\\s:@,]+@([^\\s:@,]+\\.)+[^\\s:@,]+");

  /** repositoryIdentifierType of oai-identifier.xsd. */
  private static final Pattern REPOSITORY_IDENTIFIER_PATTERN =
      Pattern.compile("[a-zA-Z][a-zA-Z0-9\\-]*(\\.[a-zA-Z][a-zA-Z0-9\\-]*)+");

  /** The local part of sampleIdentifierType of oai-identifier.xsd. */
  private static final Pattern LOCAL_IDENTIFIER_PATTERN = Pattern.compile("[a-zA-Z0-9\\-_.!~*'();/?:@&=+$,%]+");

  private static final List<String> DELETED_RECORD_VALUES = List.of("no", "transient", "persistent");

  private final String repositoryName;
  private final List<String> adminEmails;
  private final String earliestDatestamp;
  private final String deletedRecord;
  private final String granularity;
  private final String repositoryIdentifier;
  private final String sampleIdentifier;
  private final String description;

  private IdentifyProperties(String repositoryName, List<String> adminEmails, String earliestDatestamp,
      String deletedRecord, String granularity, String repositoryIdentifier, String sampleIdentifier,
      String description) {
    this.repositoryName = repositoryName;
    this.adminEmails = Collections.unmodifiableList(adminEmails);
    this.earliestDatestamp = earliestDatestamp;
    this.deletedRecord = deletedRecord;
    this.granularity = granularity;
    this.repositoryIdentifier = repositoryIdentifier;
    this.sampleIdentifier = sampleIdentifier;
    this.description = description;
  }

  /**
   * Read and check the Identify configuration.
   *
   * @param properties the OAIHandler properties
   * @throws IllegalArgumentException if a value is missing or illegal; the message names every
   *                                  problem found
   */
  public static IdentifyProperties from(Properties properties) {
    List<String> problems = new ArrayList<>();

    String repositoryName = trimmed(properties, "Identify.repositoryName");
    if (repositoryName == null) {
      problems.add("Identify.repositoryName is missing");
    }

    List<String> adminEmails = readAdminEmails(properties, problems);

    String granularity = null;
    try {
      granularity = AbstractCatalog.resolveGranularity(properties);
    } catch (IllegalArgumentException e) {
      problems.add(e.getMessage());
    }

    String earliestDatestamp = readEarliestDatestamp(properties, granularity, problems);

    String deletedRecord = trimmed(properties, "Identify.deletedRecord");
    if (deletedRecord == null) {
      problems.add("Identify.deletedRecord is missing; it must be one of " + DELETED_RECORD_VALUES);
    } else if (!DELETED_RECORD_VALUES.contains(deletedRecord)) {
      problems.add("Identify.deletedRecord must be one of " + DELETED_RECORD_VALUES + ", but is: " + deletedRecord);
    }

    String repositoryIdentifier = null;
    try {
      repositoryIdentifier = resolveRepositoryIdentifier(properties);
    } catch (IllegalArgumentException e) {
      problems.add(e.getMessage());
    }

    String sampleIdentifier = trimmed(properties, "Identify.sampleIdentifier");
    if (sampleIdentifier != null && repositoryIdentifier != null) {
      String prefix = "oai:" + repositoryIdentifier + ":";
      if (!sampleIdentifier.startsWith(prefix)
          || !LOCAL_IDENTIFIER_PATTERN.matcher(sampleIdentifier.substring(prefix.length())).matches()) {
        problems.add("Identify.sampleIdentifier must be an identifier of this repository (" + prefix
            + "<local identifier>), but is: " + sampleIdentifier);
      }
    }

    String description = readDescription(properties, repositoryIdentifier != null && sampleIdentifier != null,
        problems);

    if (!problems.isEmpty()) {
      throw new IllegalArgumentException("Invalid configuration of the Identify response: "
          + String.join("; ", problems));
    }
    return new IdentifyProperties(repositoryName, adminEmails, earliestDatestamp, deletedRecord, granularity,
        repositoryIdentifier, sampleIdentifier, description);
  }

  /**
   * The namespace-identifier used in the oai-identifiers of this repository, or null if the
   * repository uses the identifiers of the backend unchanged. Identify.repositoryIdentifier
   * and the former FizRecordFactory.repositoryIdentifier are the same value: one of them is
   * enough, and they must not differ.
   *
   * @throws IllegalArgumentException if the two properties differ or the value is illegal
   */
  public static String resolveRepositoryIdentifier(Properties properties) {
    String identifier = trimmed(properties, REPOSITORY_IDENTIFIER);
    String legacyIdentifier = trimmed(properties, LEGACY_REPOSITORY_IDENTIFIER);
    if (identifier != null && legacyIdentifier != null && !identifier.equals(legacyIdentifier)) {
      throw new IllegalArgumentException(REPOSITORY_IDENTIFIER + " (" + identifier + ") and "
          + LEGACY_REPOSITORY_IDENTIFIER + " (" + legacyIdentifier + ") differ; set only "
          + REPOSITORY_IDENTIFIER);
    }
    String resolved = identifier != null ? identifier : legacyIdentifier;
    if (resolved != null && !REPOSITORY_IDENTIFIER_PATTERN.matcher(resolved).matches()) {
      throw new IllegalArgumentException(REPOSITORY_IDENTIFIER + " must be a domain name such as"
          + " oai.example.org, but is: " + resolved);
    }
    return resolved;
  }

  /** One or more addresses, separated by commas. A mailto: prefix is dropped: the element holds an address. */
  private static List<String> readAdminEmails(Properties properties, List<String> problems) {
    List<String> adminEmails = new ArrayList<>();
    String configured = trimmed(properties, "Identify.adminEmail");
    if (configured == null) {
      problems.add("Identify.adminEmail is missing");
      return adminEmails;
    }
    for (String part : configured.split(",")) {
      String adminEmail = part.trim();
      if (adminEmail.isEmpty()) {
        continue;
      }
      if (adminEmail.regionMatches(true, 0, "mailto:", 0, 7)) {
        LOGGER.warn("Identify.adminEmail must be an e-mail address, not a mailto: URI; using {} without the prefix",
            adminEmail);
        adminEmail = adminEmail.substring(7).trim();
      }
      if (EMAIL.matcher(adminEmail).matches()) {
        adminEmails.add(adminEmail);
      } else {
        problems.add("Identify.adminEmail must hold e-mail addresses, but contains: " + part.trim());
      }
    }
    if (adminEmails.isEmpty() && problems.stream().noneMatch(problem -> problem.startsWith("Identify.adminEmail"))) {
      problems.add("Identify.adminEmail is missing");
    }
    return adminEmails;
  }

  /** The earliest datestamp, expressed in the granularity of the repository (OAI-PMH 4.2). */
  private static String readEarliestDatestamp(Properties properties, String granularity, List<String> problems) {
    String earliestDatestamp = trimmed(properties, "Identify.earliestDatestamp");
    if (earliestDatestamp == null) {
      problems.add("Identify.earliestDatestamp is missing");
      return null;
    }
    boolean isDay = AbstractCatalog.isValidDay(earliestDatestamp);
    if (!isDay && !AbstractCatalog.isValidUtcDateTime(earliestDatestamp)) {
      problems.add("Identify.earliestDatestamp must be a date (YYYY-MM-DD or YYYY-MM-DDThh:mm:ssZ), but is: "
          + earliestDatestamp);
      return null;
    }
    if (granularity == null) {
      return earliestDatestamp;
    }
    boolean dayGranularity = granularity.length() == 10;
    if (dayGranularity && !isDay) {
      LOGGER.warn("Identify.earliestDatestamp {} is cut to the granularity {} of the repository",
          earliestDatestamp, granularity);
      return earliestDatestamp.substring(0, 10);
    }
    if (!dayGranularity && isDay) {
      LOGGER.warn("Identify.earliestDatestamp {} is extended to the granularity {} of the repository",
          earliestDatestamp, granularity);
      return earliestDatestamp + "T00:00:00Z";
    }
    return earliestDatestamp;
  }

  /**
   * The optional content of an additional description container: one XML element in a
   * namespace of its own. An oai-identifier description is not taken from here if the
   * provider generates one itself, so that a copied sample cannot announce a foreign
   * repository identifier.
   */
  private static String readDescription(Properties properties, boolean oaiIdentifierIsGenerated,
      List<String> problems) {
    String description = trimmed(properties, "Identify.description");
    if (description == null) {
      return null;
    }
    Element root;
    try {
      String wrapped = "<description xmlns=\"" + OAI_NAMESPACE + "\">" + description + "</description>";
      Element container = OAIUtil.parse(new ByteArrayInputStream(wrapped.getBytes(StandardCharsets.UTF_8)))
          .getDocumentElement();
      root = onlyChildElement(container);
    } catch (Exception e) {
      problems.add("Identify.description is not well-formed XML: " + e.getMessage());
      return null;
    }
    if (root == null || root.getNamespaceURI() == null || OAI_NAMESPACE.equals(root.getNamespaceURI())) {
      problems.add("Identify.description must hold exactly one XML element in a namespace of its own");
      return null;
    }
    if (oaiIdentifierIsGenerated && OAI_IDENTIFIER_NAMESPACE.equals(root.getNamespaceURI())) {
      LOGGER.warn("Identify.description holds an oai-identifier description and is ignored: the provider"
          + " generates it from {} and Identify.sampleIdentifier. Remove Identify.description.",
          REPOSITORY_IDENTIFIER);
      return null;
    }
    return description;
  }

  /** The single child element of the container, or null if there is none, more than one, or text. */
  private static Element onlyChildElement(Element container) {
    Element only = null;
    for (Node child = container.getFirstChild(); child != null; child = child.getNextSibling()) {
      if (child.getNodeType() == Node.ELEMENT_NODE) {
        if (only != null) {
          return null;
        }
        only = (Element) child;
      } else if (child.getNodeType() == Node.TEXT_NODE && !child.getTextContent().isBlank()) {
        return null;
      }
    }
    return only;
  }

  private static String trimmed(Properties properties, String name) {
    String value = properties.getProperty(name);
    return value == null || value.isBlank() ? null : value.trim();
  }

  public String getRepositoryName() {
    return repositoryName;
  }

  public List<String> getAdminEmails() {
    return adminEmails;
  }

  public String getEarliestDatestamp() {
    return earliestDatestamp;
  }

  public String getDeletedRecord() {
    return deletedRecord;
  }

  public String getGranularity() {
    return granularity;
  }

  /** The namespace-identifier of the oai-identifiers, or null if none is configured. */
  public String getRepositoryIdentifier() {
    return repositoryIdentifier;
  }

  /** A sample oai-identifier, or null if none is configured. */
  public String getSampleIdentifier() {
    return sampleIdentifier;
  }

  /** The XML content of an additional description container, or null. */
  public String getDescription() {
    return description;
  }
}
