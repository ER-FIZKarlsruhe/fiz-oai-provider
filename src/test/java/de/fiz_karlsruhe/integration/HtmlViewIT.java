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

package de.fiz_karlsruhe.integration;

import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.junit.Assert;
import org.junit.Test;

/**
 * The HTML view (renderHtml=true). The stylesheet is stylesheet.jsp, which the provider
 * renders inside the application.
 */
public class HtmlViewIT extends BaseIT {

  private static final String OAI_URL = "http://localhost:8999/oai/OAIHandler";

  @Test
  public void anOaiResponseIsRenderedAsHtmlPage() throws Exception {
    HttpGet httpGet = new HttpGet(OAI_URL + "?verb=NoSuchVerb&renderHtml=true");

    try (CloseableHttpClient client = HttpClientBuilder.create().build();
        CloseableHttpResponse response = client.execute(httpGet)) {
      String body = EntityUtils.toString(response.getEntity());

      Assert.assertEquals(body, 200, response.getCode());
      Assert.assertTrue(response.getFirstHeader("Content-Type").getValue().startsWith("text/html"));
      Assert.assertTrue(body, body.contains("<html"));
      Assert.assertTrue(body, body.contains("badVerb"));
      // the header and footer fragments are part of the page
      Assert.assertTrue(body, body.contains("ListMetadataFormats"));
      Assert.assertTrue(body, body.contains("Open Archives Initiative"));
      // no stylesheet instruction survives into the page
      Assert.assertFalse(body, body.contains("xsl:"));
    }
  }
}
