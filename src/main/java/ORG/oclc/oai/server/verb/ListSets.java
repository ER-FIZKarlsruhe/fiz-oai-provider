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
import java.util.Map;
import java.util.Properties;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;

import ORG.oclc.oai.server.catalog.AbstractCatalog;

/**
 * A ListSets OAI verb representation.
 *
 * @author Jeffrey A. Young, OCLC Online Computer Library Center
 */
public class ListSets extends ServerVerb {
    private static ArrayList validParamNames = new ArrayList();
    static {
	validParamNames.add("verb");
	validParamNames.add("resumptionToken");
    }
    private static ArrayList requiredParamNames = new ArrayList();
    static {
		requiredParamNames.add("verb");
    }

    /**
     * construct ListSets response
     *
     * @param context the context object from the local OAI server
     * @param request the request object from the local OAI server
     * @exception OAIInternalServerError
     */
    public static String construct(HashMap context, HttpServletRequest request,
                                   HttpServletResponse response, Transformer serverTransformer)
        throws OAIInternalServerError, TransformerException {
        Properties properties = (Properties) context.get("OAIHandler.properties");
        AbstractCatalog abstractCatalog = (AbstractCatalog) context.get("OAIHandler.catalog");
        String oldResumptionToken = request.getParameter("resumptionToken");

        String result = buildResponse(properties, request, validParamNames, false, () -> {
            throwArgumentErrors(findBadArguments(request, requiredParamNames.iterator(), validParamNames,
                abstractCatalog), request, abstractCatalog, false);
            Map listSetsMap = oldResumptionToken == null
                    ? abstractCatalog.listSets()
                    : abstractCatalog.listSets(oldResumptionToken);

            StringBuilder sb = new StringBuilder();
            sb.append("<ListSets>");
            Iterator sets = (Iterator) listSetsMap.get("sets");
            while (sets.hasNext()) {
                sb.append((String) sets.next());
            }

            Map newResumptionMap = (Map) listSetsMap.get("resumptionMap");
            String newResumptionToken = (String) listSetsMap.get("resumptionToken");
            if (newResumptionMap == null && newResumptionToken != null) {
                newResumptionMap = new HashMap();
                newResumptionMap.put("resumptionToken", newResumptionToken);
            }
            appendResumptionToken(sb, newResumptionMap, oldResumptionToken);
            sb.append("</ListSets>");
            return sb.toString();
        });
        return render(response, "text/xml; charset=UTF-8", result, serverTransformer);
    }
}
