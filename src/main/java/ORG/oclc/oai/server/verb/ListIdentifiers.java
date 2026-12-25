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
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import ORG.oclc.oai.server.catalog.AbstractCatalog;

/**
 * This class represents a ListIdentifiers verb on either the server or on the
 * client side.
 *
 * @author Jeffrey A. Young, OCLC Online Computer Library Center
 * @author Stefan Hofmann, FIZ Karlsruhe - Leibniz-Institut fuer Informationsinfrastruktur GmbH
 */
public class ListIdentifiers extends ServerVerb {
  
  private static final Logger LOGGER = LogManager.getLogger(ListIdentifiers.class);
  private static ArrayList validParamNames1 = new ArrayList();
  
  static {
    validParamNames1.add("verb");
    validParamNames1.add("from");
    validParamNames1.add("until");
    validParamNames1.add("set");
    validParamNames1.add("metadataPrefix");
  }
  
  private static ArrayList validParamNames2 = new ArrayList();
  static {
    validParamNames2.add("verb");
    validParamNames2.add("resumptionToken");
  }
  
  private static ArrayList requiredParamNames1 = new ArrayList();
  static {
    requiredParamNames1.add("verb");
    requiredParamNames1.add("metadataPrefix");
  }
  
  private static ArrayList requiredParamNames2 = new ArrayList();
  static {
    requiredParamNames2.add("verb");
    requiredParamNames2.add("resumptionToken");
  }

  public static String construct(HashMap context, HttpServletRequest request, HttpServletResponse response,
      Transformer serverTransformer) throws OAIInternalServerError, TransformerException {
    Properties properties = (Properties) context.get("OAIHandler.properties");
    AbstractCatalog abstractCatalog = (AbstractCatalog) context.get("OAIHandler.catalog");
    boolean urlEncodeSetSpec = !"false".equalsIgnoreCase(properties.getProperty("OAIHandler.urlEncodeSetSpec"));
    String oldResumptionToken = request.getParameter("resumptionToken");
    LOGGER.info("ListIdentifiers construct: {}", forLog(oldResumptionToken));

    if (!abstractCatalog.isHarvestable()) {
      throw new OAIServiceUnavailableException("The repository is unavailable for harvesting");
    }

    // resumptionToken is an exclusive argument: with it, no other argument is legal
    ArrayList validParamNames = oldResumptionToken == null ? validParamNames1 : validParamNames2;
    ArrayList requiredParamNames = oldResumptionToken == null ? requiredParamNames1 : requiredParamNames2;

    String result = buildResponse(properties, request, validParamNames, false, () -> {
      // all arguments are checked before the backend is asked, so that an illegal argument
      // is reported whatever the query would return, and all errors are reported together
      List<String> problems = findBadArguments(request, requiredParamNames.iterator(), validParamNames,
          abstractCatalog);
      String[] dateRange = oldResumptionToken == null ? getDateRange(request, abstractCatalog, problems) : null;
      throwArgumentErrors(problems, request, abstractCatalog, oldResumptionToken == null);
      Map resultMap;
      if (oldResumptionToken == null) {
        String metadataPrefix = request.getParameter("metadataPrefix");
        String set = emptyToNull(request.getParameter("set"));
        if (set != null && urlEncodeSetSpec) {
          set = set.replace(' ', '+');
        }
        resultMap = abstractCatalog.listIdentifiers(dateRange[0], dateRange[1], set, metadataPrefix);
      } else {
        resultMap = abstractCatalog.listIdentifiers(oldResumptionToken);
      }

      StringBuilder sb = new StringBuilder();
      sb.append("<ListIdentifiers>");
      Iterator entries = (Iterator) resultMap.get("headers");
      while (entries.hasNext()) {
        sb.append((String) entries.next());
      }
      appendResumptionToken(sb, (Map) resultMap.get("resumptionMap"), oldResumptionToken);
      sb.append("</ListIdentifiers>");
      return sb.toString();
    });
    LOGGER.debug("ListIdentifiers.construct: returning: {}", result);

    return render(response, "text/xml; charset=UTF-8", result, serverTransformer);
  }
}
