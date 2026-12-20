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
import java.util.List;
import java.util.Properties;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;

import ORG.oclc.oai.server.catalog.AbstractCatalog;
import ORG.oclc.oai.server.catalog.RecordFactory;
import ORG.oclc.oai.util.OAIUtil;
import de.fiz_karlsruhe.model.Format;

/**
 * This class represents a ListMetadataFormats verb on either the client or on
 * the server.
 *
 * @author Jeffrey A. Young, OCLC Online Computer Library Center
 * @author Stefan Hofmann, FIZ Karlsruhe - Leibniz-Institut fuer Informationsinfrastruktur GmbH
 */
public class ListMetadataFormats extends ServerVerb {
  private static ArrayList validParamNames = new ArrayList();
  static {
    validParamNames.add("verb");
    validParamNames.add("identifier");
  }
  private static ArrayList requiredParamNames = new ArrayList();
  static {
    requiredParamNames.add("verb");
  }

  /**
   * Server-side construction of the xml response
   *
   * @param context the servlet context
   * @param request the servlet request
   * @exception OAIInternalServerError an http 500 status code problem
   */
  public static String construct(HashMap context, HttpServletRequest request, HttpServletResponse response,
      Transformer serverTransformer) throws OAIInternalServerError, TransformerException {
    Properties properties = (Properties) context.get("OAIHandler.properties");
    AbstractCatalog abstractCatalog = (AbstractCatalog) context.get("OAIHandler.catalog");
    String identifier = request.getParameter("identifier");

    String result = buildResponse(properties, request, validParamNames, false, () -> {
      throwArgumentErrors(findBadArguments(request, requiredParamNames.iterator(), validParamNames,
          abstractCatalog), request, abstractCatalog, false);
      List<Format> formats;
      if (identifier == null || identifier.length() == 0) {
        // copy: the registry is refreshed from another thread
        formats = new ArrayList<>(abstractCatalog.getFormatRegistry().getFormats());
        if (formats.isEmpty()) {
          // every repository has at least oai_dc: an empty registry means the formats could
          // not be read from the backend yet, and <ListMetadataFormats/> would be invalid
          throw new OAIServiceUnavailableException("The metadata formats of the repository are not available");
        }
      } else {
        formats = abstractCatalog.getSchemaLocations(identifier);
        if (formats == null || formats.isEmpty()) {
          throw new NoMetadataFormatsException();
        }
      }

      StringBuilder sb = new StringBuilder();
      sb.append("<ListMetadataFormats>");
      for (Format format : formats) {
        String namespaceURI = format.getSchemaNamespace();
        String schemaURL = format.getSchemaLocation();

        sb.append("<metadataFormat>");
        sb.append("<metadataPrefix>");
        sb.append(RecordFactory.xmlEncodeOrEmpty(format.getMetadataPrefix()));
        sb.append("</metadataPrefix>");
        sb.append("<schema>");
        if (schemaURL != null) {
          sb.append(OAIUtil.xmlEncode(schemaURL));
        }
        sb.append("</schema>");
        sb.append("<metadataNamespace>");
        if (namespaceURI != null) {
          sb.append(OAIUtil.xmlEncode(namespaceURI));
        }
        sb.append("</metadataNamespace>");
        sb.append("</metadataFormat>");
      }
      sb.append("</ListMetadataFormats>");
      return sb.toString();
    });
    return render(response, "text/xml; charset=UTF-8", result, serverTransformer);
  }
}
