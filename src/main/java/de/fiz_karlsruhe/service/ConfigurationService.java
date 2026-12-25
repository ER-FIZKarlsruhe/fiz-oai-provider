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

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.regex.Pattern;

import jakarta.servlet.ServletContext;

import de.fiz_karlsruhe.OaiRuntimeException;
import org.apache.commons.lang3.StringUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class ConfigurationService {

  private static Properties properties;

  private static ConfigurationService INSTANCE;

  static final Logger logger = LogManager.getLogger(ConfigurationService.class);

  static final int SOCKET_TIMEOUT = 15000;
  static final int CONNECTION_TIMEOUT = 15000;
  static final int CONNECTION_REQUEST_TIMEOUT = 5000;
  
  private ConfigurationService(Properties properties) {
    ConfigurationService.properties = properties;
  }

  public static ConfigurationService getInstance() {
    if (INSTANCE == null) {
      throw new OaiRuntimeException("Service must be initialized with backendUrl first!");
    }

    return INSTANCE;
  }

  public static ConfigurationService getInstance(Properties properties) {
    if (INSTANCE == null) {
      INSTANCE = new ConfigurationService(properties);
    }

    return INSTANCE;
  }

  public Properties getProperties() {
    return properties;
  }

  public String getBrandingServiceName() {
    String name = properties.getProperty("branding.service.name");

    if (StringUtils.isEmpty(name)) {
      name = "fiz-oai-provider";
    }

    return name;
  }
  
  public String getBrandingServiceUrl() {
    return webUrl("branding.service.url", "https://www.fiz-karlsruhe.de");
  }
  
  public String getBrandingLogo(ServletContext context) {
    String url = properties.getProperty("branding.logo");

    if (StringUtils.isEmpty(url)) {
      url = context.getRealPath("/banner02.gif");
    }

    return url;
  }
  
  public String getBrandingColor() {
    return cssColor("branding.header.color", "#659932");
  }
  
  public String getBrandingWelcomeText() {
    String text = properties.getProperty("branding.welcome.text");

    if (StringUtils.isEmpty(text)) {
      text = "This is the OAI provider for FIZ Karlsruhe";
    }

    return text;
  }

  public String getBrandingImpressum() {
    return webUrl("branding.imprint.url", "https://www.fiz-karlsruhe.de/de/ueber-uns/impressum-rechtliches");
  }
  
  public String getBrandingPrivacy() {
    return webUrl("branding.privacy.url", "https://www.fiz-karlsruhe.de/de/ueber-uns/datenschutzerklaerung");
  }
  
  public String getBrandingFontFamily() {
    return cssFontFamily("branding.font.family", "Arial, Helvetica, Geneva, Verdana, sans-serif;");
  }

  public String getBrandingFontColor() {
    return cssColor("branding.font.color", "#000;");
  }
  
  /** A colour as CSS writes it: a hex value, a name or rgb()/rgba(); a trailing ';' is tolerated. */
  private static final Pattern CSS_COLOR =
      Pattern.compile("(#[0-9A-Fa-f]{3,8}|[A-Za-z]{1,32}|rgba?\\([0-9., %]{1,40}\\));*");

  /** A list of font names; a trailing ';' is tolerated. */
  private static final Pattern CSS_FONT_FAMILY = Pattern.compile("[A-Za-z0-9 ,'_-]{1,200};*");

  private static final java.util.Set<String> REPORTED_PROPERTIES = ConcurrentHashMap.newKeySet();

  /**
   * The branding values are written into the pages, the colours and fonts into style sheets
   * and style attributes. A value that is no colour, font list or web address could break
   * out of that place, so it is replaced by the default and reported once.
   */
  private String cssColor(String name, String defaultValue) {
    return checked(name, defaultValue, value -> CSS_COLOR.matcher(value).matches());
  }

  private String cssFontFamily(String name, String defaultValue) {
    return checked(name, defaultValue, value -> CSS_FONT_FAMILY.matcher(value).matches());
  }

  private String webUrl(String name, String defaultValue) {
    return checked(name, defaultValue, ConfigurationService::isWebUrl);
  }

  private static boolean isWebUrl(String value) {
    try {
      URI uri = new URI(value);
      return ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
          && uri.getHost() != null;
    } catch (URISyntaxException e) {
      return false;
    }
  }

  private String checked(String name, String defaultValue, Predicate<String> legal) {
    String value = properties.getProperty(name);
    if (StringUtils.isBlank(value)) {
      return defaultValue;
    }
    value = value.trim();
    if (legal.test(value)) {
      return value;
    }
    if (REPORTED_PROPERTIES.add(name)) {
      logger.warn("{} has an illegal value and is ignored, the default {} is used instead", name, defaultValue);
    }
    return defaultValue;
  }

  /**
   * Escape a value for HTML and XML text and attribute values. The pages call this for every
   * branding value they write, except the welcome text, which may hold HTML.
   */
  public static String escapeHtml(String value) {
    if (value == null) {
      return "";
    }
    StringBuilder sb = new StringBuilder(value.length() + 16);
    for (int i = 0; i < value.length(); i++) {
      char c = value.charAt(i);
      switch (c) {
        case '&' -> sb.append("&amp;");
        case '<' -> sb.append("&lt;");
        case '>' -> sb.append("&gt;");
        case '"' -> sb.append("&quot;");
        case '\'' -> sb.append("&#39;");
        default -> sb.append(c);
      }
    }
    return sb.toString();
  }

  static final String BACKEND_API_KEY_ENV = "OAI_PROVIDER_BACKEND_API_KEY";
  static final String BACKEND_API_KEY_PROPERTY = "FizOaiBackend.apiKey";

  /**
   * The API key the provider sends to the backend in the X-API-Key header. The environment
   * variable OAI_PROVIDER_BACKEND_API_KEY takes precedence over the property
   * FizOaiBackend.apiKey. Configure the backend's read-only key here, so a compromised
   * provider cannot change backend data.
   *
   * @return the key, or null if none is configured
   */
  public String getBackendApiKey() {
    String key = System.getenv(BACKEND_API_KEY_ENV);
    if (StringUtils.isBlank(key)) {
      key = properties.getProperty(BACKEND_API_KEY_PROPERTY);
    }
    return StringUtils.isBlank(key) ? null : key.trim();
  }

  /** Whether a property holds a secret (password, API key) that must never be logged. */
  public static boolean isSecret(String propertyName) {
    String name = propertyName.toLowerCase();
    return name.contains("password") || name.contains("apikey") || name.contains("secret");
  }

  public int getHttpSocketTimeout() {
      String property = properties.getProperty("http.socket.timeout");
      int timeout = SOCKET_TIMEOUT;
      
      if (StringUtils.isNotEmpty(property)) {
          timeout = Integer.valueOf(property);
      }

      return timeout;
    }
  
  /**
   * How long a request waits for a free connection to the backend, in milliseconds
   * (http.connection.request.timeout, default 5000). All connections are in use when the
   * backend is slow or the provider is flooded with requests. A request that gets none in
   * this time is answered with HTTP 503 and Retry-After instead of holding a server thread.
   */
  public int getHttpConnectionRequestTimeout() {
      String property = properties.getProperty("http.connection.request.timeout");
      int timeout = CONNECTION_REQUEST_TIMEOUT;

      if (StringUtils.isNotEmpty(property)) {
          timeout = Integer.valueOf(property);
      }

      return timeout;
    }

  public int getHttpConnectionTimeout() {
      String property = properties.getProperty("http.connection.timeout");
      int timeout = CONNECTION_TIMEOUT;
      
      if (StringUtils.isNotEmpty(property)) {
          timeout = Integer.valueOf(property);
      }

      return timeout;
    }
  
  
}
