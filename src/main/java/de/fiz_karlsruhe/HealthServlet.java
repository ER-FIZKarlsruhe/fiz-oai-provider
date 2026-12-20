/*
 * Copyright 2026 FIZ Karlsruhe - Leibniz-Institut fuer Informationsinfrastruktur GmbH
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
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import jakarta.servlet.ServletContext;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import ORG.oclc.oai.server.catalog.AbstractCatalog;
import de.fiz_karlsruhe.model.Format;

/**
 * Kubernetes liveness/readiness probe endpoints, mapped to /health/live and /health/ready.
 *
 * Liveness only confirms the servlet container can serve a request; it never depends on the
 * backend, so a transient backend outage cannot trigger a pod restart. Readiness additionally
 * requires that OAIHandler finished initializing the AbstractCatalog and that its FormatRegistry
 * holds at least one format. That proves the backend has been reachable (at startup, or via the
 * periodic RefreshFormatRegistry) without this probe making its own backend call.
 *
 * Every OAI-PMH repository must offer the format oai_dc with its reserved namespace and schema
 * (OAI-PMH 2.5 and 3.4). A repository that does not is still ready, because it can answer
 * harvesters as it did before; the readiness probe writes a warning to the log instead, once
 * for each state it finds.
 */
public class HealthServlet extends HttpServlet {

  private static final long serialVersionUID = 1L;

  private static final Logger logger = LogManager.getLogger(HealthServlet.class);

  /** The oai_dc warning that was logged last, so that a probe every few seconds does not repeat it. */
  private static final AtomicReference<String> lastOaiDcWarning = new AtomicReference<>();

  @Override
  public void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
    boolean readinessCheck = request.getServletPath().endsWith("/ready");

    if (readinessCheck) {
      String problem = findReadinessProblem(request.getServletContext());
      if (problem != null) {
        response.sendError(HttpServletResponse.SC_SERVICE_UNAVAILABLE, problem);
        return;
      }
    }

    response.setContentType("text/plain;charset=UTF-8");
    response.getWriter().write("OK");
  }

  /** The metadataPrefix, namespace and schema that OAI-PMH reserves for unqualified Dublin Core. */
  static final String OAI_DC_PREFIX = "oai_dc";

  static final String OAI_DC_NAMESPACE = "http://www.openarchives.org/OAI/2.0/oai_dc/";

  static final String OAI_DC_SCHEMA = "http://www.openarchives.org/OAI/2.0/oai_dc.xsd";

  /** @return why the provider is not ready, or null if it is */
  private String findReadinessProblem(ServletContext servletContext) {
    Object catalogAttribute = servletContext.getAttribute("OAIHandler.catalog");
    if (!(catalogAttribute instanceof AbstractCatalog)) {
      return "Catalog not yet initialized";
    }

    AbstractCatalog catalog = (AbstractCatalog) catalogAttribute;
    if (catalog.getRecordFactory() == null || catalog.getRecordFactory().getFormatRegistry() == null) {
      return "Catalog not yet initialized";
    }

    List<Format> formats = catalog.getRecordFactory().getFormatRegistry().getFormats();
    if (formats == null || formats.isEmpty()) {
      return "No metadata formats read from the backend yet";
    }

    warnOnce(findOaiDcProblem(formats));
    return null;
  }

  /** @return what is wrong with the oai_dc format of the repository, or null if it is as OAI-PMH requires */
  static String findOaiDcProblem(List<Format> formats) {
    for (Format format : formats) {
      if (format != null && OAI_DC_PREFIX.equals(format.getMetadataPrefix())) {
        if (OAI_DC_NAMESPACE.equals(format.getSchemaNamespace()) && OAI_DC_SCHEMA.equals(format.getSchemaLocation())) {
          return null;
        }
        return "The format oai_dc has the namespace " + format.getSchemaNamespace() + " and the schema "
            + format.getSchemaLocation() + ". OAI-PMH requires the namespace " + OAI_DC_NAMESPACE + " and the schema "
            + OAI_DC_SCHEMA;
      }
    }
    return "The backend has no format oai_dc. OAI-PMH requires every repository to offer it";
  }

  private static void warnOnce(String problem) {
    String previous = lastOaiDcWarning.getAndSet(problem);
    if (problem != null && !problem.equals(previous)) {
      logger.warn("{}. The repository is not OAI-PMH conformant until this is corrected in the backend.", problem);
    } else if (problem == null && previous != null) {
      logger.info("The format oai_dc now has the namespace and schema that OAI-PMH requires.");
    }
  }
}
