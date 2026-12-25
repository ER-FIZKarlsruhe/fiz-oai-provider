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

import java.io.IOException;
import java.util.*;

import de.fiz_karlsruhe.model.*;
import de.fiz_karlsruhe.model.Set;
import org.apache.commons.lang3.StringUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import ORG.oclc.oai.server.catalog.AbstractCatalog;
import ORG.oclc.oai.server.verb.BadResumptionTokenException;
import ORG.oclc.oai.server.verb.CannotDisseminateFormatException;
import ORG.oclc.oai.server.verb.IdDoesNotExistException;
import ORG.oclc.oai.server.verb.NoItemsMatchException;
import ORG.oclc.oai.server.verb.NoMetadataFormatsException;
import ORG.oclc.oai.server.verb.NoSetHierarchyException;
import ORG.oclc.oai.server.verb.OAIInternalServerError;
import ORG.oclc.oai.server.verb.OAIServiceUnavailableException;
import ORG.oclc.oai.server.verb.ServerVerb;
import ORG.oclc.oai.util.OAIUtil;
import de.fiz_karlsruhe.service.BackendService;

/**
 * FileSystemOAICatalog is an implementation of AbstractCatalog interface with
 * the data sitting in a directory on a filesystem.
 *
 * @author Ralph LeVan, OCLC Online Computer Library Center
 */

public class FizOAICatalog extends AbstractCatalog {

  final static Logger logger = LogManager.getLogger(FizOAICatalog.class);

  /**
   * Allow-list for OAI-PMH argument values: the characters a URI may contain (RFC 3986
   * unreserved and reserved characters plus '%'). OAI identifiers are URIs, setSpecs and
   * metadataPrefixes are a subset, and resumption tokens use '@@' and '=' (provider tokens)
   * or URL-safe Base64 (backend set tokens). Characters that can break out of XML markup
   * ('<', '>', '"') and whitespace are rejected. The OAICat default regex is too narrow for
   * the resumption tokens, so it is replaced here. Overridable via AbstractCatalog.paramRegex.
   */
  static final String DEFAULT_PARAM_REGEX = "^[A-Za-z0-9\\-._~:/?#\\[\\]@!$&'()*+,;=%]*$";

  private int maxListSize;

  private String backendBaseUrl;

  private BackendService backendService;

  private static final long REPOSITORY_INFO_MILLIS_TO_LIVE = 60_000L;

  private volatile CachedRepositoryInfo repositoryInfo;

  public FizOAICatalog(Properties properties) {
    showBanner();
    logger.info("Initializing FizOAICatalog...");

    String temp = properties.getProperty("FizOAICatalog.maxListSize");
    setParamRegex(properties.getProperty("AbstractCatalog.paramRegex", DEFAULT_PARAM_REGEX));
    if (temp == null) {
      throw new IllegalArgumentException("FizOAICatalog." + "maxListSize is missing from the properties file");
    }
    maxListSize = Integer.parseInt(temp);

    logger.info("in FizOAICatalog(): maxListSize={}", maxListSize);

    backendBaseUrl = properties.getProperty("FizOaiBackend.baseURL");
    if (backendBaseUrl == null) {
      throw new IllegalArgumentException("FizOaiBackend.baseURL is missing from the properties file");
    }
    logger.info("FizOaiBackend.baseURL: {}", backendBaseUrl);

    backendService = BackendService.getInstance(backendBaseUrl);
  }

  private void showBanner() {
    logger
        .info("#######                #######    #    ###       ######                                              ");
    logger
        .info("#       # ######       #     #   # #    #        #     # #####   ####  #    # # #####  ###### #####  ");
    logger
        .info("#       #     #        #     #  #   #   #        #     # #    # #    # #    # # #    # #      #    # ");
    logger
        .info("#####   #    #   ##### #     # #     #  #  ##### ######  #    # #    # #    # # #    # #####  #    # ");
    logger
        .info("#       #   #          #     # #######  #        #       #####  #    # #    # # #    # #      #####  ");
    logger
        .info("#       #  #           #     # #     #  #        #       #   #  #    #  #  #  # #    # #      #   #  ");
    logger
        .info("#       # ######       ####### #     # ###       #       #    #  ####    ##   # #####  ###### #    # ");
  }

  /**
   * Retrieve the specified metadata for the specified oaiIdentifier
   *
   * @param oaiIdentifier  the OAI identifier
   * @param metadataPrefix the OAI metadataPrefix
   * @return the Record object containing the result.
   * @exception CannotDisseminateFormatException signals an http status code 400 problem
   * @exception IdDoesNotExistException          signals an http status code 404 problem
   * @exception OAIInternalServerError           signals an http status code 500 problem
   */
  @Override
  public String getRecord(String oaiIdentifier, String metadataPrefix)
      throws IdDoesNotExistException, CannotDisseminateFormatException, OAIInternalServerError {
    Item nativeItem = null;
    try {
      String localIdentifier = getRecordFactory().fromOAIIdentifier(oaiIdentifier);
      if (localIdentifier == null) {
        throw new IdDoesNotExistException(oaiIdentifier);
      } 

      nativeItem = backendService.getItem(localIdentifier, metadataPrefix);
      logger.debug(nativeItem);

      if (nativeItem == null) {
        throw new IdDoesNotExistException(oaiIdentifier);
      }
      
      if (!nativeItem.getDeleteFlag() && nativeItem.getContent() == null) {
          throw new CannotDisseminateFormatException(metadataPrefix);
      }

      return constructRecord(nativeItem, metadataPrefix);
    } catch (IOException e) {
      throw backendUnavailable(e);
    }
  }

  /**
   * Retrieve a list of schemaLocation values associated with the specified
   * oaiIdentifier.
   *
   * We get passed the ID for a record and are supposed to return a list of the
   * formats that we can deliver the record in. Since we are assuming that all the
   * records in the directory have the same format, the response to this is
   * static;
   *
   * @param oaiIdentifier the OAI identifier
   * @return a Vector containing schemaLocation Strings
   * @exception IdDoesNotExistException signals ID not found
   * @exception OAIInternalServerError signals an unexpected exception
   * @exception OAIInternalServerError signals an http status code 500 problem
   */
  @Override
  public List getSchemaLocations(String oaiIdentifier)
      throws IdDoesNotExistException, OAIInternalServerError, NoMetadataFormatsException {
    Item nativeItem = null;
    String localIdentifier = getRecordFactory().fromOAIIdentifier(oaiIdentifier);
    if (localIdentifier == null) {
      // not an identifier of this repository at all
      throw new IdDoesNotExistException(oaiIdentifier);
    }
    try {
      nativeItem = backendService.getItem(localIdentifier);
    } catch (IOException e) {
      throw backendUnavailable(e);
    }

    if (nativeItem != null) {
      return getRecordFactory().getSchemaLocations(nativeItem);
    } else {
      throw new IdDoesNotExistException(oaiIdentifier);
    }
  }

  /**
   * Retrieve a list of Identifiers that satisfy the criteria parameters
   *
   * @param from  beginning date in the form of YYYY-MM-DD or null if earliest
   *              date is desired
   * @param until ending date in the form of YYYY-MM-DD or null if latest date is
   *              desired
   * @param set   set name or null if no set is desired
   * @return a Map object containing an optional "resumptionToken" key/value pair
   *         and an "identifiers" Map object. The "identifiers" Map contains OAI
   *         identifier keys with corresponding values of "true" or null depending
   *         on whether the identifier is deleted or not.
   * @throws OAIInternalServerError
   * @throws CannotDisseminateFormatException
   * @exception NoItemsMatchException signals no items found
   * @exception OAIInternalServerError signals an http status code 500 problem
   * @exception CannotDisseminateFormatException signals an unknown metadataPrefix
   */
  @Override
  public Map listIdentifiers(String from, String until, String set, String metadataPrefix)
      throws NoItemsMatchException, OAIInternalServerError, CannotDisseminateFormatException {
    Map<String, Object> listIdentifiersMap = new HashMap<>();
    ArrayList<String> headers = new ArrayList<>();
    ArrayList<String> identifiers = new ArrayList<>();
    SearchResult<Item> result = null;
    String schemaLocation = getFormatRegistry().getSchemaLocation(metadataPrefix);
    if (schemaLocation == null) {
      throw new CannotDisseminateFormatException("Unknown metadataPrefix");
    }

    try {
      result = backendService.getItems(false, null, maxListSize, set, from, until, metadataPrefix);

      if (result == null || result.getData() == null || result.getData().isEmpty()) {
        throw new NoItemsMatchException();
      }

      for (Item item : result.getData()) {
        if (item != null) {
          String[] header = getRecordFactory().createHeader(item);
          headers.add(header[0]);
          identifiers.add(header[1]);
        }
      }

      if (headers.isEmpty()) {
        // a list container without entries is not a valid response
        throw new NoItemsMatchException();
      }

    } catch (IOException e) {
      throw backendUnavailable(e);
    }

    /*****************************************************************
     * Construct the resumptionToken
     *****************************************************************/
    if (result.getTotal() > maxListSize && StringUtils.isNotBlank(result.getSearchMark())) {
      ResumptionToken resumptionToken = new ResumptionToken();
      resumptionToken.setSearchMark(result.getSearchMark());
      resumptionToken.setSet(set);
      resumptionToken.setFrom(from);
      resumptionToken.setUntil(until);
      resumptionToken.setRows(maxListSize);
      resumptionToken.setTotal(result.getTotal());
      resumptionToken.setMetadataPrefix(metadataPrefix);
      resumptionToken.setCursor((long) headers.size());

      try {
        listIdentifiersMap.put("resumptionMap",
            getResumptionMap(resumptionToken.getToken(), (int) result.getTotal(), 0));
      } catch (BadResumptionTokenException e) {
        logger.error(e.getMessage(), e);
        throw new OAIInternalServerError("An error occured while creating the ResumptionToken");
      }
    }
    listIdentifiersMap.put("headers", headers.iterator());
    listIdentifiersMap.put("identifiers", identifiers.iterator());

    return listIdentifiersMap;
  }

  /**
   * Retrieve the next set of Identifiers associated with the resumptionToken
   *
   * @param resumptionTokenParam implementation-dependent format taken from the
   *                        previous listIdentifiers() Map result.
   * @return a Map object containing an optional "resumptionToken" key/value pair
   *         and an "identifiers" Map object. The "identifiers" Map contains OAI
   *         identifier keys with corresponding values of "true" or null depending
   *         on whether the identifier is deleted or not.
   * @throws OAIInternalServerError
   * @exception BadResumptionTokenException signals an invalid resumption token
   * @exception OAIInternalServerError signals an unexpected exception
   */
  @Override
  public Map listIdentifiers(String resumptionTokenParam) throws BadResumptionTokenException, OAIInternalServerError {
    Map<String, Object> listIdentifiersMap = new HashMap<>();
    ArrayList<String> headers = new ArrayList<>();
    ArrayList<String> identifiers = new ArrayList<>();

    ResumptionToken restoken = parseResumptionToken(resumptionTokenParam);

    SearchResult<Item> result = null;
    try {
      result = backendService.getItems(false, restoken.getSearchMark(), maxListSize, restoken.getSet(),
          restoken.getFrom(), restoken.getUntil(), restoken.getMetadataPrefix());

      if (result == null || result.getData() == null || result.getData().isEmpty()) {
        throw new BadResumptionTokenException();
      }

      for (Item item : result.getData()) {
        logger.debug("FizOAICatalog item: {}", item);
        if (item != null) {
          String[] header = getRecordFactory().createHeader(item);
          headers.add(header[0]);
          identifiers.add(header[1]);
        }
      }

      if (headers.isEmpty()) {
        throw new BadResumptionTokenException();
      }

    } catch (BackendService.InvalidSearchMarkException e) {
      logger.info("The backend rejected the searchMark of the resumptionToken");
      throw new BadResumptionTokenException();
    } catch (IOException e) {
      throw backendUnavailable(e);
    }

    listIdentifiersMap.put("resumptionMap", nextFlowControl(restoken, result,
        StringUtils.isNotBlank(result.getSearchMark()), headers.size()));

    listIdentifiersMap.put("headers", headers.iterator());
    listIdentifiersMap.put("identifiers", identifiers.iterator());
    return listIdentifiersMap;
  }

  /**
   * Utility method to construct a Record object for a specified metadataFormat
   * from a native record
   *
   * @param nativeItem     native item from the backend
   * @param metadataPrefix the desired metadataPrefix for performing the crosswalk
   * @return the <record/> String
   * @exception CannotDisseminateFormatException the record is not available for
   *                                             the specified metadataPrefix.
   */
  private String constructRecord(Item nativeItem, String metadataPrefix) throws CannotDisseminateFormatException {
    String schemaURL = null;
    Iterator<String> setSpecs = getSetSpecs(nativeItem);

    if (metadataPrefix != null) {
      schemaURL = getFormatRegistry().getSchemaURL(metadataPrefix);
      if (schemaURL == null)
        throw new CannotDisseminateFormatException(metadataPrefix);
    }
    return getRecordFactory().create(nativeItem, schemaURL, metadataPrefix, setSpecs, null);
  }

  /**
   * get an Iterator containing the setSpecs for the nativeItem
   *
   * @param nativeItem Item
   * @return an Iterator containing the list of setSpec values for this nativeItem
   */
  private Iterator<String> getSetSpecs(Object nativeItem) throws IllegalArgumentException {
    return FizRecordFactory.mostSpecificSetSpecs(((Item) nativeItem).getSets()).iterator();
  }

  /**
   * Retrieve a list of records that satisfy the specified criteria
   *
   * @param from           beginning date in the form of YYYY-MM-DD or null if
   *                       earliest date is desired
   * @param until          ending date in the form of YYYY-MM-DD or null if latest
   *                       date is desired
   * @param set            set name or null if no set is desired
   * @param metadataPrefix the OAI metadataPrefix
   * @return a Map object containing an optional "resumptionToken" key/value pair
   *         and a "records" Iterator object. The "records" Iterator contains a
   *         set of Records objects.
   * @exception NoItemsMatchException signals no items not found
   * @exception CannotDisseminateFormatException signals an http status code 400 problem
   * @exception OAIInternalServerError signals an http status code 500 problem
   */
  @Override
  public Map listRecords(String from, String until, String set, String metadataPrefix)
      throws CannotDisseminateFormatException, OAIInternalServerError, NoItemsMatchException {
    SearchResult<Item> result = null;
    Map<String, Object> listRecordsMap = new HashMap<>();
    ArrayList<String> records = new ArrayList<>();

    String schemaLocation = getFormatRegistry().getSchemaLocation(metadataPrefix);
    if (schemaLocation == null) {
      throw new CannotDisseminateFormatException("Unknown metadataPrefix");
    }

    try {
      result = backendService.getItems(true, null, maxListSize, set, from, until, metadataPrefix);

      if (result == null || result.getData() == null || result.getData().isEmpty()) {
        logger.info("No items found ");
        throw new NoItemsMatchException();
      } else {
        logger.info("Number of items found: {}", result.getData().size());
      }

      for (Item item : result.getData()) {
        if (item != null) {
          String record = constructRecord(item, metadataPrefix);
          records.add(record);
        } else {
          logger.info("Item is null. Skip it");
        }
      }

      if (records.isEmpty()) {
        // a list container without entries is not a valid response
        throw new NoItemsMatchException();
      }

    } catch (IOException e) {
      throw backendUnavailable(e);
    }

    /*****************************************************************
     * Construct the resumptionToken
     *****************************************************************/
    if (result.getTotal() > maxListSize && StringUtils.isNotBlank(result.getSearchMark())) {
      ResumptionToken resumptionToken = new ResumptionToken();
      resumptionToken.setSearchMark(result.getSearchMark());
      resumptionToken.setSet(set);
      resumptionToken.setFrom(from);
      resumptionToken.setUntil(until);
      resumptionToken.setTotal(result.getTotal());
      resumptionToken.setRows(result.getSize());
      resumptionToken.setMetadataPrefix(metadataPrefix);
      resumptionToken.setCursor((long) records.size());

      listRecordsMap.put("resumptionMap", getResumptionMap(resumptionToken.toString(), (int) result.getTotal(), 0));
    }

    listRecordsMap.put("records", records.iterator());
    return listRecordsMap;
  }

  /**
   * Retrieve the next set of records associated with the resumptionToken
   *
   * @param resumptionTokenParam implementation-dependent format taken from the
   *                        previous listRecords() Map result.
   * @return a Map object containing an optional "resumptionToken" key/value pair
   *         and a "records" Iterator object. The "records" Iterator contains a
   *         set of Records objects.
   * @throws NoItemsMatchException
   * @exception BadResumptionTokenException signals an invalid resumption token
   * @exception OAIInternalServerError signals an unexpected exception
   */
  @Override
  public Map listRecords(String resumptionTokenParam) throws BadResumptionTokenException, OAIInternalServerError {
    logger.debug("listRecords resumptionToken: {}", resumptionTokenParam);
    Map<String, Object> listRecordsMap = new HashMap<>();
    ArrayList<String> records = new ArrayList<>();
    SearchResult<Item> result = null;

    ResumptionToken token = parseResumptionToken(resumptionTokenParam);

    try {
      result = backendService.getItems(true, token.getSearchMark(), maxListSize, token.getSet(), token.getFrom(),
          token.getUntil(), token.getMetadataPrefix());

      if (result == null || result.getData() == null || result.getData().isEmpty()) {
          throw new BadResumptionTokenException();
      }

      for (Item item : result.getData()) {
        if (item != null) {
          String record = constructRecord(item, token.getMetadataPrefix());
          records.add(record);
        }
      }

      if (records.isEmpty()) {
        throw new BadResumptionTokenException();
      }

    } catch (BackendService.InvalidSearchMarkException e) {
      logger.info("The backend rejected the searchMark of the resumptionToken");
      throw new BadResumptionTokenException();
    } catch (IOException e) {
      throw backendUnavailable(e);
    } catch (CannotDisseminateFormatException e) {
      // the token asks for a format that is not available (any more): the token is unusable
      logger.info("Cannot disseminate format for resumptionToken {}", ServerVerb.forLog(resumptionTokenParam), e);
      throw new BadResumptionTokenException();
    }


    listRecordsMap.put("resumptionMap", nextFlowControl(token, result,
        result.getTotal() > maxListSize && StringUtils.isNotBlank(result.getSearchMark()), records.size()));

    listRecordsMap.put("records", records.iterator());
    return listRecordsMap;
  }


  /**
   * The resumptionToken element of a resumed list: the token for the next page, or an empty
   * element on the page that completes the list. Both carry completeListSize and, if the
   * token of the request knew its position, the cursor (implementation guidelines 5.5).
   *
   * @param token the token of the request; it is advanced to the next page
   * @param result the page the backend returned
   * @param hasMore whether a further page follows
   * @param delivered the number of entries in this response
   */
  private static Map nextFlowControl(ResumptionToken token, SearchResult<Item> result, boolean hasMore,
      int delivered) {
    Long cursor = token.getCursor();
    String nextToken = null;
    if (hasMore) {
      token.setSearchMark(result.getSearchMark());
      if (cursor != null) {
        token.setCursor(cursor + delivered);
      }
      nextToken = token.toString();
    }
    return getFlowControlMap(nextToken, result.getTotal(), cursor == null ? -1 : cursor);
  }

  /**
   * Parse a resumption token of ListIdentifiers or ListRecords. The token is readable text a
   * client can alter, so every field is checked, including the metadataPrefix against the
   * formats of the repository.
   *
   * @exception BadResumptionTokenException the token cannot be used
   */
  private ResumptionToken parseResumptionToken(String resumptionTokenParam) throws BadResumptionTokenException {
    ResumptionToken token = new ResumptionToken(resumptionTokenParam);
    if (!getFormatRegistry().containsValue(token.getMetadataPrefix())) {
      logger.info("The resumptionToken names the unknown metadataPrefix {}", token.getMetadataPrefix());
      throw new BadResumptionTokenException();
    }
    return token;
  }

  /**
   * A request to the backend failed. This is a problem of the server, so the harvester gets
   * HTTP 503 with Retry-After (OAI-PMH 3.1.2.2) and repeats the request later. It must never
   * be answered with idDoesNotExist, noRecordsMatch or badResumptionToken: those say that
   * there is nothing (more) to harvest.
   */
  private static OAIServiceUnavailableException backendUnavailable(IOException cause) {
    logger.error("The backend request failed: {}", cause.getMessage(), cause);
    return new OAIServiceUnavailableException("The repository is temporarily unavailable");
  }

  /**
   * The deleted-record policy and the earliest datestamp, as the backend reports them. The
   * answer is kept for a minute, so that Identify requests do not each cause a backend request.
   *
   * @return the repository info, or null if the backend does not offer it
   */
  @Override
  public RepositoryInfo getRepositoryInfo() {
    CachedRepositoryInfo cached = repositoryInfo;
    long now = System.currentTimeMillis();
    if (cached != null && now - cached.readAt < REPOSITORY_INFO_MILLIS_TO_LIVE) {
      return cached.info;
    }
    try {
      // null: a backend before 1.8, Identify then falls back to the configuration
      RepositoryInfo info = backendService.getRepositoryInfo();
      repositoryInfo = new CachedRepositoryInfo(info, now);
      return info;
    } catch (IOException e) {
      throw backendUnavailable(e);
    }
  }

  private static final class CachedRepositoryInfo {
    private final RepositoryInfo info;
    private final long readAt;

    private CachedRepositoryInfo(RepositoryInfo info, long readAt) {
      this.info = info;
      this.readAt = readAt;
    }
  }

  private String getSetXML(Set setItem) throws IllegalArgumentException {
    StringBuilder sb = new StringBuilder();
    sb.append("<set>");
    sb.append("<setSpec>");
    sb.append(setItem.getSpec() != null ? OAIUtil.xmlEncode(setItem.getSpec()) : "");
    sb.append("</setSpec>");
    sb.append("<setName>");
    sb.append(setItem.getName() != null ? OAIUtil.xmlEncode(setItem.getName()) : "");
    sb.append("</setName>");
    if (setItem.getDescription() != null) {
      sb.append("<setDescription>");
      sb.append(
          "<oai_dc:dc xmlns:oai_dc=\"http://www.openarchives.org/OAI/2.0/oai_dc/\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" xsi:schemaLocation=\"http://www.openarchives.org/OAI/2.0/oai_dc/ http://www.openarchives.org/OAI/2.0/oai_dc.xsd\">");
      sb.append("<dc:description>");
      sb.append(OAIUtil.xmlEncode(setItem.getDescription()));
      sb.append("</dc:description>");
      sb.append("</oai_dc:dc>");

      sb.append("</setDescription>");
    }
    sb.append("</set>");

    logger.debug("getSetXML: {}", sb);
    return sb.toString();
  }

    @Override
    public Map listSets() throws NoSetHierarchyException, OAIInternalServerError, BadResumptionTokenException {
        ListSetsResult backendSetList = fetchSets(null);
        if (backendSetList.getSets().isEmpty()) {
            throw new NoSetHierarchyException();
        }
        return toResultMap(backendSetList);
    }

  @Override
  public Map listSets(String resumptionToken) throws BadResumptionTokenException, OAIInternalServerError {
      logger.info("listSets with resumptionToken {}", ServerVerb.forLog(resumptionToken));
      ListSetsResult backendSetList = fetchSets(resumptionToken);
      if (backendSetList.getSets().isEmpty()) {
          // a token that leads to no further set cannot be used: <ListSets/> would be invalid
          throw new BadResumptionTokenException();
      }
      return toResultMap(backendSetList);
  }

  private ListSetsResult fetchSets(String resumptionToken) throws OAIInternalServerError, BadResumptionTokenException {
      try {
          ListSetsResult result = backendService.searchSets(resumptionToken);
          if (result == null || result.getSets() == null) {
              throw backendUnavailable(new IOException("The backend returned no set list"));
          }
          return result;
      } catch (BackendService.InvalidResumptionTokenException e) {
          logger.info("The backend rejected the ListSets resumptionToken");
          throw new BadResumptionTokenException();
      } catch (IOException e) {
          throw backendUnavailable(e);
      }
  }

  private Map toResultMap(ListSetsResult backendSetList) {
      Map<String, Object> resultMap = new HashMap<>();
      List<String> xmlSets = new ArrayList<>();

      for (Set setItem : backendSetList.getSets()) {
              xmlSets.add(getSetXML(setItem));
      }

      resultMap.put("sets", xmlSets.iterator());
      resultMap.put("resumptionToken", backendSetList.getResumptionToken());
      return resultMap;
  }


  /**
   * close the repository
   */
  @Override
  public void close() {
    if (getRecordFactory() instanceof FizRecordFactory) {
      ((FizRecordFactory) getRecordFactory()).shutdown();
    }
  }

  public BackendService getBackendService() {
    return backendService;
  }

  public void setBackendService(BackendService backendService) {
    this.backendService = backendService;
  }
}
