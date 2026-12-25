/*
 * Copyright 2025 FIZ Karlsruhe - Leibniz-Institut fuer Informationsinfrastruktur GmbH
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

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Adds baseline security response headers to every request handled by this
 * webapp (the OAI-PMH XML/HTML endpoints and the static/JSP browse UI).
 */
public class SecurityHeadersFilter implements Filter {

  private static final String CONTENT_SECURITY_POLICY =
      "default-src 'self'; "
      + "script-src 'self'; "
      + "style-src 'self' 'unsafe-inline'; "
      + "img-src 'self'; "
      + "object-src 'none'; "
      + "base-uri 'self'; "
      + "form-action 'self'; "
      + "frame-ancestors 'none'";

  /**
   * The policy of the OAI-PMH XML responses. A browser shows them as a document and would run
   * an XHTML script element inside a record. The sandbox directive forbids scripts whatever
   * the script policy says.
   */
  public static final String XML_CONTENT_SECURITY_POLICY = CONTENT_SECURITY_POLICY + "; sandbox";

  /** The provider uses no browser feature that needs a permission. */
  private static final String PERMISSIONS_POLICY = "geolocation=(), camera=(), microphone=()";

  @Override
  public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
      throws IOException, ServletException {
    if (response instanceof HttpServletResponse httpResponse) {
      httpResponse.setHeader("X-Content-Type-Options", "nosniff");
      httpResponse.setHeader("X-Frame-Options", "DENY");
      httpResponse.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
      httpResponse.setHeader("Content-Security-Policy", CONTENT_SECURITY_POLICY);
      httpResponse.setHeader("Permissions-Policy", PERMISSIONS_POLICY);
      httpResponse.setHeader("Cross-Origin-Opener-Policy", "same-origin");

      if (request instanceof HttpServletRequest httpRequest && httpRequest.isSecure()) {
        // Only advertise HSTS when the current connection is actually TLS, so the
        // header is never sent for a plain-HTTP deployment/health check. Behind a proxy
        // that ends TLS the connection is secure if the RemoteIpValve of the image sees
        // X-Forwarded-Proto: https from the proxy.
        httpResponse.setHeader("Strict-Transport-Security", "max-age=31536000; includeSubDomains");
      }
    }
    chain.doFilter(request, response);
  }
}
