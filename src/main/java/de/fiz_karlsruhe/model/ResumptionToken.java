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

package de.fiz_karlsruhe.model;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;

import  org.apache.logging.log4j.LogManager;
import  org.apache.logging.log4j.Logger;

import ORG.oclc.oai.server.catalog.AbstractCatalog;
import ORG.oclc.oai.server.verb.BadResumptionTokenException;

/**
 * The resumption token of ListIdentifiers and ListRecords: the arguments of the request and the
 * searchMark of the backend as readable text.
 * <p>
 * The token is neither signed nor encrypted. A client can change every field, so a token is
 * treated like any other request argument: all fields are validated, and nothing is granted
 * because a token says so. That is safe as long as every record of the repository is public.
 * If access to records is ever restricted (e.g. per set), the restriction must be enforced
 * on every page, or the token must be signed.
 */
public class ResumptionToken {

  final static Logger logger = LogManager.getLogger(ResumptionToken.class);

  enum ResumptionTokenParameters {
    METADATAPREFIX, FROM, UNTIL, SET, SEARCHMARK, ROWS, TOTAL, CURSOR
  }

  private String metadataPrefix;
  private String from;
  private String until;
  private String set;
  private Integer rows;
  private Long total;
  private String searchMark;
  /** The number of entries delivered before the page this token asks for; null if unknown. */
  private Long cursor;

  public ResumptionToken() {
  }

  public ResumptionToken(String token) throws BadResumptionTokenException {
    if (token == null || token.isEmpty()) {
      logger.error("token is empty");
      throw new BadResumptionTokenException();
    }

    String[] parameterSplits = token.split("@@");

    for (String keyValueSplit : parameterSplits) {
      try {
        String key = keyValueSplit.split("=", 2)[0];

        // Check parameter is in enum
        ResumptionTokenParameters.valueOf(key.toUpperCase());
        if (parameterSplits.length == 1) {
          continue;
        }

        String value = keyValueSplit.split("=", 2)[1];

        setParameter(key, value);
      } catch (Exception e) {
        logger.error("cannot extract token parameters", e);
        throw new BadResumptionTokenException();
      }
    }

    validate();

  }

  /**
   * Set one token parameter. Replaces the former reflective BeanUtils.setProperty call: the
   * keys are a fixed set, so no reflection (and no commons-beanutils) is needed. As before,
   * keys are matched case-sensitively and a key that passes the enum check only in another
   * case (e.g. "ROWS") is ignored. A non-numeric rows or total value now makes the token
   * invalid instead of silently becoming 0.
   *
   * @throws NumberFormatException if rows or total is not a number
   */
  private void setParameter(String key, String value) {
    switch (key) {
      case "metadataPrefix" -> this.metadataPrefix = value;
      case "from" -> this.from = value;
      case "until" -> this.until = value;
      case "set" -> this.set = value;
      case "searchMark" -> this.searchMark = value;
      case "rows" -> this.rows = Integer.valueOf(value);
      case "total" -> this.total = Long.valueOf(value);
      case "cursor" -> this.cursor = Long.valueOf(value);
      default -> logger.debug("Ignoring resumption token parameter {}", key);
    }
  }

  public String getSearchMark() {
    return searchMark;
  }

  public void setSearchMark(String searchMark) {
    this.searchMark = searchMark;
  }

  public String getMetadataPrefix() {
    return metadataPrefix;
  }

  public void setMetadataPrefix(String metadataPrefix) {
    this.metadataPrefix = metadataPrefix;
  }

  public String getFrom() {
    return from;
  }

  public void setFrom(String from) {
    this.from = from;
  }

  public String getUntil() {
    return until;
  }

  public void setUntil(String until) {
    this.until = until;
  }

  public String getSet() {
    return set;
  }

  public void setSet(String set) {
    this.set = set;
  }

  public Integer getRows() {
    return rows;
  }

  public void setRows(Integer cursor) {
    this.rows = cursor;
  }

  public Long getTotal() {
    return total;
  }

  public void setTotal(Long total) {
    this.total = total;
  }

  /**
   * The number of entries delivered before the page this token asks for. Null for a token
   * without this field, as written by a version before 1.8.
   */
  public Long getCursor() {
    return cursor;
  }

  public void setCursor(Long cursor) {
    this.cursor = cursor;
  }

  public String getToken() throws BadResumptionTokenException {
    validate();

    StringBuilder tokenSb = new StringBuilder();
    tokenSb.append("rows=" + rows);

    tokenSb.append("@@searchMark=" + searchMark);
    
    if (set != null) {
      tokenSb.append("@@set=" + set);
    }

    if (from != null) {
      tokenSb.append("@@from=" + from);
    }

    if (total != null) {
      tokenSb.append("@@total=" + total);
    }

    if (until != null) {
      tokenSb.append("@@until=" + until);
    }

    if (metadataPrefix != null) {
      tokenSb.append("@@metadataPrefix=" + metadataPrefix);
    }

    if (cursor != null) {
      tokenSb.append("@@cursor=" + cursor);
    }

    return tokenSb.toString();
  }

  public void validate() throws BadResumptionTokenException {
    if (searchMark == null || searchMark.isBlank() || rows == null || total == null) {
      logger.error("token searchMark, rows and total must not be null");
      throw new BadResumptionTokenException();
    }

    if (metadataPrefix == null || metadataPrefix.isBlank()) {
      logger.error("token metadataPrefix must not be empty");
      throw new BadResumptionTokenException();
    }

    if (rows <= 0 || total < 0) {
      logger.error("rows and total must have positive values");
      throw new BadResumptionTokenException();
    }

    if (cursor != null && cursor < 0) {
      logger.error("cursor must not be negative");
      throw new BadResumptionTokenException();
    }

    Instant frominstant = null;
    Instant untilinstant = null;

    try {

      if (from != null && !from.isEmpty()) {
        frominstant = parseAsInstant(from);
      }

      if (until != null && !until.isEmpty()) {
        untilinstant = parseAsInstant(until);
      }

    } catch (DateTimeParseException e) {
        logger.error("Invalid from or until date", e);
      throw new BadResumptionTokenException();
    }

    if (frominstant != null && untilinstant != null && frominstant.compareTo(untilinstant) > 0) {
        logger.error("Invalid date rage. From date is older than until date!");
        throw new BadResumptionTokenException();
    }

  }

  /**
   * from and until are stored in the granularity of the repository, so they are either
   * YYYY-MM-DDThh:mm:ssZ or YYYY-MM-DD (AbstractCatalog.granularity). Any other form is not
   * a value the provider has written into a token.
   */
  private static Instant parseAsInstant(String value) throws DateTimeParseException {
    if (AbstractCatalog.isValidUtcDateTime(value)) {
      return Instant.parse(value);
    }
    if (AbstractCatalog.isValidDay(value)) {
      return LocalDate.parse(value).atStartOfDay(ZoneOffset.UTC).toInstant();
    }
    throw new DateTimeParseException("Neither YYYY-MM-DD nor YYYY-MM-DDThh:mm:ssZ", value, 0);
  }

  @Override
  public String toString() {
    try {
      return getToken();
    } catch (BadResumptionTokenException e) {
      logger.debug(e.getMessage(), e);
      return "InvalidToken";
    }
  }

}
