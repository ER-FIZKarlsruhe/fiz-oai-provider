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

/**
 * An OAI badArgumentException
 *
 * @author Jeffrey A. Young, OCLC Online Computer Library Center
 */
import java.util.List;

import ORG.oclc.oai.util.OAIUtil;

public class BadArgumentException extends Exception {
    private static final long serialVersionUID = 1L;

    private static final String GENERAL = "The request includes illegal arguments, is missing required"
            + " arguments, includes a repeated argument, or values for arguments have an illegal syntax.";

    public BadArgumentException() {
        super(error(GENERAL));
    }

    /**
     * Report every problem of the arguments with an error element of its own (OAI-PMH 3.6:
     * a repository should report all errors of a request).
     *
     * @param reasons one plain-text sentence per problem
     * @param furtherError another OAI error of the same request, e.g. cannotDisseminateFormat,
     * or null
     */
    public BadArgumentException(List<String> reasons, Exception furtherError) {
        super(errors(reasons) + (furtherError == null ? "" : furtherError.getMessage()));
    }

    private static String errors(List<String> reasons) {
        if (reasons == null || reasons.isEmpty()) {
            return error(GENERAL);
        }
        StringBuilder sb = new StringBuilder();
        for (String reason : reasons) {
            sb.append(error(reason));
        }
        return sb.toString();
    }

    private static String error(String text) {
        return "<error code=\"badArgument\">" + OAIUtil.xmlEncode(text) + "</error>";
    }
}
