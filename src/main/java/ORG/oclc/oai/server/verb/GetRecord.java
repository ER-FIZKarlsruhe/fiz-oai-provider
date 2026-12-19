/**
 * Copyright 2006 OCLC Online Computer Library Center Licensed under the Apache
 * License, Version 2.0 (the "License"); you may not use this file except in
 * compliance with the License. You may obtain a copy of the License at
 * http://www.apache.org/licenses/LICENSE-2.0 Unless required by applicable law or
 * agreed to in writing, software distributed under the License is distributed on
 * an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and
 * limitations under the License.
 */
package ORG.oclc.oai.server.verb;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Properties;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import ORG.oclc.oai.server.catalog.AbstractCatalog;

/**
 * This class represents a GetRecord response on either the server or the
 * client.
 *
 * @author Jeffrey A. Young, OCLC Online Computer Library Center
 * @author Stefan Hofmann, FIZ Karlsruhe - Leibniz-Institut fuer Informationsinfrastruktur GmbH
 */
public class GetRecord extends ServerVerb {

  private static final Logger LOGGER = LogManager.getLogger(GetRecord.class);

  private static ArrayList validParamNames = new ArrayList();
  
  static {
    validParamNames.add("verb");
    validParamNames.add("identifier");
    validParamNames.add("metadataPrefix");
  }

  private static ArrayList requiredParamNames = new ArrayList();
  static {
    requiredParamNames.add("verb");
    requiredParamNames.add("identifier");
    requiredParamNames.add("metadataPrefix");
  }

  /**
   * Construct the xml response on the server-side.
   *
   * @param context the servlet context
   * @param request the servlet request
   * @return a String containing the XML response
   * @exception OAIInternalServerError an http 500 status error occurred
   */
  public static String construct(HashMap context, HttpServletRequest request, HttpServletResponse response,
      Transformer serverTransformer) throws OAIInternalServerError, TransformerException {
    Properties properties = (Properties) context.get("OAIHandler.properties");
    AbstractCatalog abstractCatalog = (AbstractCatalog) context.get("OAIHandler.catalog");
    String identifier = request.getParameter("identifier");
    String metadataPrefix = request.getParameter("metadataPrefix");

    LOGGER.info("GetRecord.constructGetRecord: identifier={}", identifier);
    LOGGER.info("GetRecord.constructGetRecord: metadataPrefix={}", metadataPrefix);

    String result = buildResponse(properties, request, validParamNames, true, () -> {
      if (hasBadArguments(request, requiredParamNames.iterator(), validParamNames, abstractCatalog)) {
        throw new BadArgumentException();
      }
      if (!abstractCatalog.getFormatRegistry().containsValue(metadataPrefix)) {
        throw new CannotDisseminateFormatException(metadataPrefix);
      }
      String record = abstractCatalog.getRecord(identifier, metadataPrefix);
      if (record == null) {
        throw new IdDoesNotExistException(identifier);
      }
      return "<GetRecord>" + record + "</GetRecord>";
    });
    return render(response, "text/xml; charset=UTF-8", result, serverTransformer);
  }
}
