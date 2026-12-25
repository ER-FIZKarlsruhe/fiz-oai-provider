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

package de.fiz_karlsruhe;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Properties;
import java.util.Timer;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.apache.commons.lang3.StringUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import ORG.oclc.oai.server.catalog.RecordFactory;
import ORG.oclc.oai.server.verb.IdentifyProperties;
import de.fiz_karlsruhe.model.Format;
import de.fiz_karlsruhe.model.Item;
import de.fiz_karlsruhe.model.Transformation;
import de.fiz_karlsruhe.service.BackendService;

/**
 * FileRecordFactory converts native XML "items" to "record" Strings. This
 * factory assumes the native XML item looks exactly like the <record> element
 * of an OAI GetRecord response, with the possible exception that the <metadata>
 * element contains multiple metadataFormats from which to choose.
 */
public class FizRecordFactory extends RecordFactory {

  private String repositoryIdentifier = null;
  
  private Timer  refreshFormatTimer = null;
  
  private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);

  final static Logger logger = LogManager.getLogger(FizRecordFactory.class);

  /**
   * Construct an FileRecordFactory capable of producing the Crosswalk(s)
   * specified in the properties file.
   * 
   * @param properties Contains information to configure the factory:
   *                   specifically, the names of the crosswalk(s) supported
   * @exception IllegalArgumentException Something is wrong with the argument.
   * @throws IOException
   */
  public FizRecordFactory(Properties properties) throws IllegalArgumentException, Exception {
    super();
    
    List<Format> formats = initFormats(properties);
    List<Transformation> transformations = initTransformations(properties);
    this.formatRegistry = new FormatRegistry(formats, transformations);
    
    repositoryIdentifier = IdentifyProperties.resolveRepositoryIdentifier(properties);

    if (repositoryIdentifier == null) {
      logger.warn("{} is missing from the properties file", IdentifyProperties.REPOSITORY_IDENTIFIER);
    }

    String refreshFormatSeconds = properties.getProperty("FizRecordFactory.refreshFormatSeconds");
    if (refreshFormatSeconds == null) {
        logger.warn("FizRecordFactory.refreshFormatSeconds from the properties file. Set 2 minutes default!");
      //By default refresh every 2 minutes
      refreshFormatSeconds = "120";
    }

    RefreshFormatRegistry refreshRunnable = new RefreshFormatRegistry(this.formatRegistry, properties);
    scheduler.scheduleAtFixedRate(refreshRunnable, 60000L, (long) Integer.parseInt(refreshFormatSeconds) * 1000, TimeUnit.MILLISECONDS);
  }

  public static List<Format> initFormats(Properties properties) {
    logger.info("initFormats");

    String backendBaseUrl = properties.getProperty("FizOaiBackend.baseURL");
    logger.info("backendBaseUrl: {}", backendBaseUrl);
    if (backendBaseUrl == null) {
      throw new IllegalArgumentException("FizOaiBackend.baseURL is missing from the properties file");
    }

    List<Format> formats = null;
    try {
      formats = BackendService.getInstance(backendBaseUrl).getFormats();
    } catch (Exception e) {
      logger.error("Cannot read supported formats from backend", e);
    }

    return formats;
  }
  
  public static List<Transformation> initTransformations(Properties properties) {
    logger.info("initTransformations");

    String backendBaseUrl = properties.getProperty("FizOaiBackend.baseURL");
    logger.info("backendBaseUrl: {}", backendBaseUrl);
    if (backendBaseUrl == null) {
      throw new IllegalArgumentException("FizOaiBackend.baseURL is missing from the properties file");
    }

    List<Transformation> transformations = null;
    try {
      transformations = BackendService.getInstance(backendBaseUrl).getTransformations();
    } catch (Exception e) {
      logger.error("Cannot read supported transformations from backend", e);
    }
    
    return transformations;
  }

  /**
   * Utility method to parse the 'local identifier' from the OAI identifier
   *
   * @param identifier OAI identifier (e.g. oai:oaicat.oclc.org:ID/12345)
   * @return local identifier (e.g. ID/12345), or null if the identifier is not one of this
   *         repository
   */
  public String fromOAIIdentifier(String identifier) {
    if (StringUtils.isEmpty(repositoryIdentifier)) {
      return isDotSegment(identifier) ? null : identifier;
    }

    // oai-identifier guideline 2.3: identifiers are equal only as identical strings, so the
    // scheme and the namespace-identifier have to be exactly the ones of this repository.
    // The local identifier is everything behind them and may contain colons itself.
    String prefix = "oai:" + repositoryIdentifier + ":";
    if (identifier == null || !identifier.startsWith(prefix) || identifier.length() == prefix.length()) {
      logger.debug("{} is no identifier of this repository", identifier);
      return null;
    }
    String localIdentifier = unescapeLocalIdentifier(identifier.substring(prefix.length()));
    if (isDotSegment(localIdentifier)) {
      logger.debug("{} is no identifier of this repository", identifier);
      return null;
    }
    return localIdentifier;
  }

  /**
   * The local identifier becomes a path segment of the backend request (/item/&lt;id&gt;). A dot
   * segment would name the path above it there, not an item, so it is no identifier here.
   */
  private static boolean isDotSegment(String localIdentifier) {
    return ".".equals(localIdentifier) || "..".equals(localIdentifier);
  }

  /** The characters of a local identifier that the oai-identifier scheme allows unescaped. */
  private static final String UNESCAPED_LOCAL_IDENTIFIER_CHARS = "-_.!~*'();/?:@&=+$,";

  private static final char[] HEX = "0123456789ABCDEF".toCharArray();

  /**
   * Write a local identifier as the oai-identifier scheme demands it (guideline 2.1): every
   * character outside the URI character set is percent-escaped, as its UTF-8 bytes with
   * uppercase hex digits. The percent sign itself is escaped too, so that the escaped form
   * can be turned back without ambiguity.
   */
  public static String escapeLocalIdentifier(String localIdentifier) {
    StringBuilder sb = null;
    for (int i = 0; i < localIdentifier.length(); i++) {
      char c = localIdentifier.charAt(i);
      boolean unescaped = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
          || UNESCAPED_LOCAL_IDENTIFIER_CHARS.indexOf(c) >= 0;
      if (unescaped) {
        if (sb != null) {
          sb.append(c);
        }
        continue;
      }
      if (sb == null) {
        sb = new StringBuilder(localIdentifier.length() + 16).append(localIdentifier, 0, i);
      }
      int codePoint = localIdentifier.codePointAt(i);
      if (Character.isSupplementaryCodePoint(codePoint)) {
        i++;
      }
      for (byte b : new String(Character.toChars(codePoint)).getBytes(StandardCharsets.UTF_8)) {
        sb.append('%').append(HEX[(b >> 4) & 0xF]).append(HEX[b & 0xF]);
      }
    }
    return sb == null ? localIdentifier : sb.toString();
  }

  /**
   * Turn the local part of an oai-identifier back into the identifier of the backend.
   * <p>
   * Identifiers are equal only as identical strings (guideline 2.3). So only the exact form
   * that {@link #escapeLocalIdentifier(String)} writes is accepted: an unescaped special
   * character, lowercase hex digits or a needless escape such as %41 do not name a record of
   * this repository.
   *
   * @return the local identifier, or null if the value is not in the form this repository writes
   */
  public static String unescapeLocalIdentifier(String escaped) {
    if (escaped.indexOf('%') < 0) {
      return escaped.equals(escapeLocalIdentifier(escaped)) ? escaped : null;
    }
    String localIdentifier;
    try {
      // URLDecoder would also turn '+' into a space
      localIdentifier = URLDecoder.decode(escaped.replace("+", "%2B"), StandardCharsets.UTF_8);
    } catch (IllegalArgumentException e) {
      return null;
    }
    return escaped.equals(escapeLocalIdentifier(localIdentifier)) ? localIdentifier : null;
  }

  /**
   * Construct an OAI identifier from the native item
   *
   * @param nativeItem native Item object
   * @return OAI identifier
   */
  public String getOAIIdentifier(Object nativeItem) {
    StringBuilder sb = new StringBuilder();
    if (StringUtils.isNotEmpty(repositoryIdentifier)) {
      sb.append("oai:");
      sb.append(repositoryIdentifier);
      sb.append(":");
    }
    sb.append(escapeLocalIdentifier(getLocalIdentifier(nativeItem)));
    return sb.toString();
  }

  /**
   * Extract the local identifier from the native item
   *
   * @param nativeItem native Item object
   * @return local identifier
   */
  @Override
  public String getLocalIdentifier(Object nativeItem) {
    logger.debug("nativeItem: {}", nativeItem);
    return ((Item) nativeItem).getIdentifier();
  }
  
  public Timer  getRefreshFormatTimer() {
      return refreshFormatTimer;
  }

  /**
   * Stop the periodic format-registry refresh task.
   */
  public void shutdown() {
    scheduler.shutdown();
  }

  /**
   * get the datestamp from the item
   *
   * @param nativeItem a native item presumably containing a datestamp somewhere
   * @return a String containing the datestamp for the item
   * @exception IllegalArgumentException Something is wrong with the argument.
   */
  public String getDatestamp(Object nativeItem) throws IllegalArgumentException {
    return ((Item) nativeItem).getDatestamp();
  }

  /**
   * get the setspec from the item
   *
   * @param nativeItem a native item presumably containing a setspec somewhere
   * @return a String containing the setspec for the item
   * @exception IllegalArgumentException Something is wrong with the argument.
   */
  public Iterator getSetSpecs(Object nativeItem) throws IllegalArgumentException {
    return mostSpecificSetSpecs(((Item) nativeItem).getSets()).iterator();
  }

  /**
   * The setSpecs a header lists. The backend stores every ancestor of a set with the item
   * (KIT, KIT:IMK, KIT:IMK:ABC), which it needs to answer set=KIT. A header names only the
   * most specific sets; membership in the ancestors follows from the setSpec (OAI-PMH 2.6).
   *
   * @param setSpecs the setSpecs of an item as the backend delivers them, or null
   * @return the setSpecs that are no ancestor of another one, in their original order
   */
  public static List<String> mostSpecificSetSpecs(List<String> setSpecs) {
    List<String> result = new ArrayList<>();
    if (setSpecs == null) {
      return result;
    }
    for (String spec : setSpecs) {
      if (spec == null || result.contains(spec)) {
        continue;
      }
      String prefix = spec + ":";
      boolean implied = false;
      for (String other : setSpecs) {
        if (other != null && other.startsWith(prefix)) {
          implied = true;
          break;
        }
      }
      if (!implied) {
        result.add(spec);
      }
    }
    return result;
  }

  /**
   * Get the about elements from the item
   *
   * @param nativeItem a native item presumably containing about information
   *                   somewhere
   * @return a Iterator of Strings containing &lt;about&gt;s for the item
   * @exception IllegalArgumentException Something is wrong with the argument.
   */
  public Iterator getAbouts(Object nativeItem) throws IllegalArgumentException {
    return null;
  }

  /**
   * Is the record deleted?
   *
   * @param nativeItem a native item presumably containing a possible delete
   *                   indicator
   * @return true if record is deleted, false if not
   * @exception IllegalArgumentException Something is wrong with the argument.
   */
  public boolean isDeleted(Object nativeItem) throws IllegalArgumentException {
    if (nativeItem != null) {
      return ((Item) nativeItem).getDeleteFlag();
    }
    
    return false;
  }

  /**
   * Allows classes that implement RecordFactory to override the default create()
   * method. This is useful, for example, if the entire &lt;record&gt; is already
   * packaged as the native record. Return null if you want the default handler to
   * create it by calling the methods above individually.
   * 
   * @param nativeItem the native record
   * @return a String containing the OAI &lt;record&gt; or null if the default
   *         method should be used.
   */
  public String quickCreate(Object nativeItem, String schemaLocation, String metadataPrefix) {
    // Don't perform quick creates
    return null;
  }
  
  
  
}
