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

import ORG.oclc.oai.server.catalog.AbstractCatalog;
import ORG.oclc.oai.util.OAIUtil;

/**
 * This class represents an Identify response on either the server or on the
 * client
 *
 * @author Jeffrey A. Young, OCLC Online Computer Library Center
 * @author Stefan Hofmann, FIZ Karlsruhe - Leibniz-Institut fuer Informationsinfrastruktur GmbH
 */
public class Identify extends ServerVerb {
  private static ArrayList validParamNames = new ArrayList();
  static {
    validParamNames.add("verb");
  }

  private static ArrayList requiredParamNames = new ArrayList();
  static {
    requiredParamNames.add("verb");
  }

  /**
   * Construct the xml response on the server side. The values come from the configuration,
   * which {@link IdentifyProperties} validates when the provider starts.
   *
   * @param context the servlet context
   * @param request the servlet request
   * @return a String containing the xml response
   */
  public static String construct(HashMap context, HttpServletRequest request, HttpServletResponse response,
      Transformer serverTransformer) throws OAIInternalServerError, TransformerException {
    AbstractCatalog abstractCatalog = (AbstractCatalog) context.get("OAIHandler.catalog");
    Properties properties = (Properties) context.get("OAIHandler.properties");

    String result = buildResponse(properties, request, validParamNames, false, () -> {
      if (hasBadArguments(request, requiredParamNames.iterator(), validParamNames, abstractCatalog)) {
        throw new BadArgumentException();
      }
      // checked once at startup by OAIHandler; read here only if the verb is used without it
      IdentifyProperties identify = context.get("OAIHandler.identify") instanceof IdentifyProperties checked
          ? checked : IdentifyProperties.from(properties);
      StringBuilder sb = new StringBuilder();
      sb.append("<Identify>");
      sb.append("<repositoryName>");
      sb.append(OAIUtil.xmlEncode(identify.getRepositoryName()));
      sb.append("</repositoryName>");
      sb.append("<baseURL>");
      sb.append(getXmlEncodedBaseURL(properties, request));
      sb.append("</baseURL>");
      sb.append("<protocolVersion>2.0</protocolVersion>");
      for (String adminEmail : identify.getAdminEmails()) {
        sb.append("<adminEmail>");
        sb.append(OAIUtil.xmlEncode(adminEmail));
        sb.append("</adminEmail>");
      }
      sb.append("<earliestDatestamp>");
      sb.append(identify.getEarliestDatestamp());
      sb.append("</earliestDatestamp>");
      sb.append("<deletedRecord>");
      sb.append(identify.getDeletedRecord());
      sb.append("</deletedRecord>");
      sb.append("<granularity>");
      sb.append(identify.getGranularity());
      sb.append("</granularity>");
      sb.append("<compression>gzip</compression>");
      sb.append("<compression>deflate</compression>");

      if (identify.getRepositoryIdentifier() != null && identify.getSampleIdentifier() != null) {
        sb.append("<description>");
        sb.append("<oai-identifier xmlns=\"http://www.openarchives.org/OAI/2.0/oai-identifier\"");
        sb.append(" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\"");
        sb.append(
            " xsi:schemaLocation=\"http://www.openarchives.org/OAI/2.0/oai-identifier http://www.openarchives.org/OAI/2.0/oai-identifier.xsd\">");
        sb.append("<scheme>oai</scheme>");
        sb.append("<repositoryIdentifier>");
        sb.append(OAIUtil.xmlEncode(identify.getRepositoryIdentifier()));
        sb.append("</repositoryIdentifier>");
        sb.append("<delimiter>:</delimiter>");
        sb.append("<sampleIdentifier>");
        sb.append(OAIUtil.xmlEncode(identify.getSampleIdentifier()));
        sb.append("</sampleIdentifier>");
        sb.append("</oai-identifier>");
        sb.append("</description>");
      }
      if (identify.getDescription() != null) {
        sb.append("<description>");
        sb.append(identify.getDescription());
        sb.append("</description>");
      }
      String descriptions = abstractCatalog.getDescriptions();
      if (descriptions != null) {
        sb.append(descriptions);
      }
      sb.append("</Identify>");
      return sb.toString();
    });
    return render(response, "text/xml; charset=UTF-8", result, serverTransformer);
  }
}
