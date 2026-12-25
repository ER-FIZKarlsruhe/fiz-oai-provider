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

package de.fiz_karlsruhe.service;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import de.fiz_karlsruhe.OaiRuntimeException;
import de.fiz_karlsruhe.model.*;
import org.apache.commons.lang3.StringUtils;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.core5.http.ParseException;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.ObjectMapper;

public class BackendService {

  private static String backendBaseUrl;

  private static BackendService INSTANCE;

  private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

  private static final CloseableHttpClient HTTP_CLIENT = buildHttpClient();

  final static Logger logger = LogManager.getLogger(BackendService.class);

  /** Header carrying the backend API key, see ApiKeyFilter in fiz-oai-backend. */
  public static final String API_KEY_HEADER = "X-API-Key";

  private static final AtomicBoolean MISSING_API_KEY_LOGGED = new AtomicBoolean();

  private static final AtomicBoolean UNENCRYPTED_API_KEY_LOGGED = new AtomicBoolean();

  /**
   * The longest answer of the backend that is read, in characters. A page of records is far
   * smaller; the limit keeps a faulty answer from filling the heap.
   */
  static final int MAX_RESPONSE_LENGTH = 64 * 1024 * 1024;

  private static CloseableHttpClient buildHttpClient() {
    PoolingHttpClientConnectionManager connectionManager = new PoolingHttpClientConnectionManager();
    connectionManager.setMaxTotal(100);
    connectionManager.setDefaultMaxPerRoute(20);

    return HttpClientBuilder.create()
        .setConnectionManager(connectionManager)
        // the backend API never redirects; following one would send the API key to its target
        .disableRedirectHandling()
        .build();
  }

  private BackendService(String backendBaseUrl) {
    // Every path below is appended as "/xyz", so a trailing slash here would produce a
    // double slash in the request path. HttpClient 4.x silently normalized that away;
    // HttpClient 5.x does not, so it now matters.
    BackendService.backendBaseUrl = backendBaseUrl.endsWith("/")
        ? backendBaseUrl.substring(0, backendBaseUrl.length() - 1)
        : backendBaseUrl;
  }

  public static BackendService getInstance(String backendBaseUrl) {
    if (INSTANCE == null) {
      INSTANCE = new BackendService(backendBaseUrl);
    }

    return INSTANCE;
  }

  public static BackendService getInstance() {
	    if (INSTANCE == null) {
	      throw new OaiRuntimeException("Service must be initialized with backendUrl first!");
	    }

	    return INSTANCE;
	  }

  /**
   * @return the item with its content in the given format, or null if the backend does not know it
   * @throws IOException if the backend cannot be reached or does not answer properly
   */
  public Item getItem(String localIdentifier, String metadataPrefix) throws IOException {
    if (localIdentifier == null || localIdentifier.isEmpty()) {
      throw new IllegalArgumentException("localIdentifier must not be null");
    }

    if (metadataPrefix == null || metadataPrefix.isEmpty()) {
      throw new IllegalArgumentException("metadataPrefix must not be null");
    }

    String url = backendBaseUrl + "/item/" + URLEncoder.encode(localIdentifier, StandardCharsets.UTF_8)
            + "?format=" + URLEncoder.encode(metadataPrefix, StandardCharsets.UTF_8) + "&content=true";

    logger.info("getItem localIdentifier + metadataPrefix  url: {}", url);
    return get("getItem", url, true, json -> OBJECT_MAPPER.readValue(json, Item.class));
  }

  /**
   * @return the item, or null if the backend does not know it
   * @throws IOException if the backend cannot be reached or does not answer properly
   */
  public Item getItem(String localIdentifier) throws IOException {
    if (localIdentifier == null || localIdentifier.isEmpty()) {
      throw new IllegalArgumentException("localIdentifier must not be null");
    }

    String url = backendBaseUrl + "/item/" + URLEncoder.encode(localIdentifier, StandardCharsets.UTF_8);

    logger.debug("getItem localIdentifier url: {}", url);
    return get("getItem", url, true, json -> OBJECT_MAPPER.readValue(json, Item.class));
  }

  /**
   * @throws InvalidSearchMarkException if the backend rejects the searchMark (HTTP 400)
   * @throws IOException if the backend cannot be reached or does not answer properly
   */
  public SearchResult<Item> getItems(boolean withContent, String searchMark, long rows, String set, String from, String until, String metadataPrefix)
      throws IOException {
    if (metadataPrefix == null || metadataPrefix.isEmpty()) {
      throw new IllegalArgumentException("metadataPrefix must not be null");
    }

    StringBuilder url = new StringBuilder();
    url.append(backendBaseUrl).append("/item?content=").append(withContent);
    url.append("&format=").append(URLEncoder.encode(metadataPrefix, StandardCharsets.UTF_8));
    if (StringUtils.isNotEmpty(searchMark)) {
      url.append("&searchMark=").append(URLEncoder.encode(searchMark, StandardCharsets.UTF_8));
    }
    url.append("&rows=").append(rows);
    if (StringUtils.isNotEmpty(set)) {
      url.append("&set=").append(URLEncoder.encode(set, StandardCharsets.UTF_8));
    }

    if (StringUtils.isNotEmpty(from)) {
      url.append("&from=").append(URLEncoder.encode(from, StandardCharsets.UTF_8));
    }

    if (StringUtils.isNotEmpty(until)) {
      url.append("&until=").append(URLEncoder.encode(until, StandardCharsets.UTF_8));
    }

    logger.info("getItems url: {}", url);
    JavaType type = OBJECT_MAPPER.getTypeFactory().constructParametricType(SearchResult.class, Item.class);
    try {
      return get("getItems", url.toString(), false, json -> OBJECT_MAPPER.<SearchResult<Item>>readValue(json, type));
    } catch (BackendStatusException e) {
      // from, until, set and metadataPrefix were checked by the provider, so a 400 for a
      // request with a searchMark means the backend cannot use the searchMark
      if (e.getStatusCode() == 400 && StringUtils.isNotEmpty(searchMark)) {
        throw new InvalidSearchMarkException();
      }
      throw e;
    }
  }

  public List<Format> getFormats() throws IOException {
    String url = backendBaseUrl + "/format";

    logger.info("getFormats url: {}", url);
    return get("getFormats", url, false,
        json -> new ArrayList<Format>(Arrays.asList(OBJECT_MAPPER.readValue(json, Format[].class))));
  }

  /** @return the format, or null if the backend does not know it */
  public Format getFormat(String metadataPrefix) throws IOException {
    String url = backendBaseUrl + "/format/" + URLEncoder.encode(metadataPrefix, StandardCharsets.UTF_8);

    logger.info("getFormat url: {}", url);
    return get("getFormat", url, true, json -> OBJECT_MAPPER.readValue(json, Format.class));
  }


  public List<Transformation> getTransformations() throws IOException {
    String url = backendBaseUrl + "/crosswalk";

    logger.info("getTransformations url: {}", url);
    return get("getTransformations", url, false,
        json -> new ArrayList<Transformation>(Arrays.asList(OBJECT_MAPPER.readValue(json, Transformation[].class))));
  }


  public List<Set> getSets() throws IOException {
    String url = backendBaseUrl + "/set";
    logger.info("getSets url {}", url);

    return get("getSets", url, false,
        json -> new ArrayList<Set>(Arrays.asList(OBJECT_MAPPER.readValue(json, Set[].class))));
  }

  /**
   * @throws InvalidResumptionTokenException if the backend rejects the token (HTTP 400)
   * @throws IOException if the backend cannot be reached or does not answer properly
   */
  public ListSetsResult searchSets(String resumptionToken) throws IOException {
    String url = backendBaseUrl + "/set/search";

    if (StringUtils.isNotEmpty(resumptionToken)) {
      url = url + "?resumptionToken=" + URLEncoder.encode(resumptionToken, StandardCharsets.UTF_8);
    }

    logger.info("searchSets url {}", url);

    try {
      return get("searchSets", url, false, json -> OBJECT_MAPPER.readValue(json, ListSetsResult.class));
    } catch (BackendStatusException e) {
      if (e.getStatusCode() == 400) {
        // The backend answers 400 for a resumption token it cannot read
        throw new InvalidResumptionTokenException();
      }
      throw e;
    }
  }

  /**
   * What the backend knows about the repository as a whole: its policy for deleted records
   * and the earliest datestamp. Identify announces these values.
   *
   * @return the repository info, or null if the backend does not offer it (before 1.8)
   */
  public RepositoryInfo getRepositoryInfo() throws IOException {
    String url = backendBaseUrl + "/info/repository";

    logger.debug("getRepositoryInfo url {}", url);
    return get("getRepositoryInfo", url, true, json -> OBJECT_MAPPER.readValue(json, RepositoryInfo.class));
  }

  /** Reads the JSON body of a backend answer. */
  @FunctionalInterface
  private interface JsonReader<T> {
    T read(String json);
  }

  /**
   * Send a GET request to the backend and read its answer. Only 200 is a result, and 404 means
   * "does not exist" only where the request names a single resource. Every other status is a
   * failure of the backend: it must not be mistaken for an empty result, because a harvester
   * that is told "no records" does not come back for them.
   *
   * @param notFoundIsNull whether 404 is an answer (null) instead of a failure
   * @throws BackendStatusException if the backend answers with an unexpected status
   * @throws IOException if the backend cannot be reached or its answer cannot be read
   */
  private <T> T get(String operation, String url, boolean notFoundIsNull, JsonReader<T> reader) throws IOException {
    try (CloseableHttpResponse response = HTTP_CLIENT.execute(getHttpGet(url))) {
      int statusCode = response.getCode();
      logger.debug("{} response code: {}", operation, statusCode);
      if (statusCode == 200) {
        String json = EntityUtils.toString(response.getEntity(), MAX_RESPONSE_LENGTH);
        if (json != null && json.length() >= MAX_RESPONSE_LENGTH) {
          throw new IOException("The answer of the backend for " + operation + " exceeds "
              + MAX_RESPONSE_LENGTH + " characters");
        }
        return reader.read(json);
      }
      EntityUtils.consumeQuietly(response.getEntity());
      if (statusCode == 404 && notFoundIsNull) {
        return null;
      }
      throw new BackendStatusException(operation, statusCode);
    } catch (IOException e) {
      logger.error("Error on {}: {}", operation, e.getMessage());
      throw e;
    } catch (ParseException | JacksonException e) {
      logger.error("Error on {}", operation, e);
      throw new IOException("Cannot read the answer of the backend for " + operation, e);
    }
  }

  private HttpGet getHttpGet(String url) {
    ConfigurationService configurationService = ConfigurationService.getInstance();

    int socketTimeout = configurationService.getHttpSocketTimeout();
    int connectionTimeout = configurationService.getHttpConnectionTimeout();
    logger.debug("Init Http cient");
    logger.debug("Set socket timout " + socketTimeout);
    logger.debug("Set connection timout " + connectionTimeout);

    HttpGet httpGet = new HttpGet(url);
    httpGet.setConfig(RequestConfig.custom()
            .setResponseTimeout(socketTimeout, TimeUnit.MILLISECONDS)
            .setConnectTimeout(connectionTimeout, TimeUnit.MILLISECONDS)
            // the HttpClient default is 3 minutes: requests waiting that long for a pooled
            // connection would occupy every server thread, including the ones for /health
            .setConnectionRequestTimeout(configurationService.getHttpConnectionRequestTimeout(), TimeUnit.MILLISECONDS)
            .build());

    String apiKey = configurationService.getBackendApiKey();
    if (apiKey != null) {
      httpGet.setHeader(API_KEY_HEADER, apiKey);
    } else if (MISSING_API_KEY_LOGGED.compareAndSet(false, true)) {
      logger.warn("No backend API key configured (OAI_PROVIDER_BACKEND_API_KEY / FizOaiBackend.apiKey): "
          + "the backend will reject the provider's requests");
    }
    return httpGet;
  }

  /** The backend answered with a status that is neither a result nor "not found". */
  public static class BackendStatusException extends IOException {
    private static final long serialVersionUID = 1L;

    private final int statusCode;

    public BackendStatusException(String operation, int statusCode) {
      super("Unexpected status " + statusCode + " from the backend for " + operation);
      this.statusCode = statusCode;
    }

    public int getStatusCode() {
      return statusCode;
    }
  }

  /** The backend rejected the searchMark of an item search (HTTP 400). */
  public static class InvalidSearchMarkException extends IOException {
    private static final long serialVersionUID = 1L;

    public InvalidSearchMarkException() {
      super("The backend rejected the searchMark");
    }
  }

  /** The backend rejected the resumption token of a set search (HTTP 400). */
  public static class InvalidResumptionTokenException extends IOException {
    private static final long serialVersionUID = 1L;

    public InvalidResumptionTokenException() {
      super("The backend rejected the resumption token");
    }
  }

}
