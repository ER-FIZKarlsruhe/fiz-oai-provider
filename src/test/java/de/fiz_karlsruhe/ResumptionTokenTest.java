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

package de.fiz_karlsruhe;

import static org.junit.Assert.assertEquals;

import org.junit.Assert;
import org.junit.Test;

import ORG.oclc.oai.server.verb.BadResumptionTokenException;
import de.fiz_karlsruhe.model.ResumptionToken;

public class ResumptionTokenTest {

  @Test
  public void testDefaultConstruktor() throws Exception {
    try {
      ResumptionToken token = new ResumptionToken();
      token.setFrom("2018-06-24T08:25:30Z");
      token.setUntil("2019-06-23T08:25:30Z");
      token.setSearchMark("jkhskajhdkasjd");
      token.setRows(200);
      token.setTotal(50000000l);
      token.setSet("ABC");
      token.setMetadataPrefix("sd");
      
      token.getToken();
    } catch (BadResumptionTokenException e) {
      Assert.fail("BadResumptionTokenException not expected");
    }
  }

  @Test
  public void testBadResumptionWithDefaultConstruktor() throws Exception {
    try {
      ResumptionToken token = new ResumptionToken();
      token.setSearchMark("jkhskajhdkasjd");
      token.setRows(null);//Must not be null!
      token.setTotal(50000000l);
      token.setSet("ABC");
      token.setMetadataPrefix("sd");
      
      String tokenString = token.getToken();
      Assert.fail("BadResumptionTokenException expected");
    } catch (BadResumptionTokenException e) {
      //
    }
    
    try {
      ResumptionToken token = new ResumptionToken();
      token.setSearchMark(null);//Must not be null!
      token.setRows(200);
      token.setTotal(-50000000l);
      token.setSet("ABC");
      token.setMetadataPrefix("sd");
      
      String tokenString = token.getToken();
      Assert.fail("BadResumptionTokenException expected");
    } catch (BadResumptionTokenException e) {
      //
    }
    
    try {
      ResumptionToken token = new ResumptionToken();
      token.setSearchMark(null);//Must not be null!
      token.setRows(200);
      token.setTotal(50000000l);
      token.setSet("ABC");
      token.setMetadataPrefix("sd");
      
      String tokenString = token.getToken();
      Assert.fail("BadResumptionTokenException expected");
    } catch (BadResumptionTokenException e) {
      //
    }
    
    
    try {
      ResumptionToken token = new ResumptionToken();
      token.setFrom("2018-06-24T08:25:30Z");
      token.setUntil("2019-06-23T08:25:30Z");
      token.setSearchMark("jkhskajhdkasjd");
      token.setRows(-200);//Must not be negative!
      token.setTotal(50000000l);
      token.setSet("ABC");
      token.setMetadataPrefix("sd");
      
      String tokenString = token.getToken();
      Assert.fail("BadResumptionTokenException expected");
    } catch (BadResumptionTokenException e) {
      //
    }
    
    try {
      ResumptionToken token = new ResumptionToken();
      token.setFrom("2018-06-24T08:25:30Z");
      token.setUntil("2019-06-23T08:25:30Z");
      token.setSearchMark("jkhskajhdkasjd");
      token.setRows(200);
      token.setTotal(-50000000l);
      token.setSet("ABC");
      token.setMetadataPrefix("sd");
      
      String tokenString = token.getToken();
      Assert.fail("BadResumptionTokenException expected");
    } catch (BadResumptionTokenException e) {
      //
    }
    

    
    try {
      ResumptionToken token = new ResumptionToken();
      token.setFrom("Hallo");//invalid!
      token.setUntil("2019-06-23T08:25:30Z");
      token.setSearchMark("jkhskajhdkasjd");
      token.setRows(200);
      token.setTotal(50000000l);
      token.setSet("ABC");
      token.setMetadataPrefix("sd");
      
      String tokenString = token.getToken();
      Assert.fail("BadResumptionTokenException expected");
    } catch (BadResumptionTokenException e) {
      //
    }
    
    try {
      ResumptionToken token = new ResumptionToken();
      token.setFrom("2018-06-24T08:25:30Z");
      token.setUntil("2019-16-23T08:25:30Z");//invalid!
      token.setSearchMark("jkhskajhdkasjd");
      token.setRows(200);
      token.setTotal(50000000l);
      token.setSet("ABC");
      token.setMetadataPrefix("sd");
      
      String tokenString = token.getToken();
      Assert.fail("BadResumptionTokenException expected");
    } catch (BadResumptionTokenException e) {
      //
    }
    
    try {
      ResumptionToken token = new ResumptionToken();
      token.setUntil("2018-06-24T08:25:30Z");
      token.setFrom("2019-11-23T08:25:30Z");//from > until is invalid!
      token.setSearchMark("jkhskajhdkasjd");
      token.setRows(200);
      token.setTotal(50000000l);
      token.setSet("ABC");
      token.setMetadataPrefix("sd");
      
      String tokenString = token.getToken();
      Assert.fail("BadResumptionTokenException expected");
    } catch (BadResumptionTokenException e) {
      //
    }
    
  }
  

  @Test
  public void testDateOnlyGranularityFromAndUntilAreAccepted() throws Exception {
    // AbstractCatalog.granularity=YYYY-MM-DD (this project's documented default) makes
    // AbstractCatalog pass plain "YYYY-MM-DD" from/until values, with no time component,
    // into the resumption token. Instant.parse alone rejects those; without the LocalDate
    // fallback, any harvest needing pagination under date-only granularity would fail with
    // BadResumptionTokenException instead of returning a token.
    ResumptionToken token = new ResumptionToken();
    token.setFrom("0001-01-01");
    token.setUntil("9999-12-31");
    token.setSearchMark("jkhskajhdkasjd");
    token.setRows(200);
    token.setTotal(50000000L);
    token.setSet("ABC");
    token.setMetadataPrefix("sd");

    String tokenString = token.getToken();

    ResumptionToken roundTripped = new ResumptionToken(tokenString);
    assertEquals("0001-01-01", roundTripped.getFrom());
    assertEquals("9999-12-31", roundTripped.getUntil());
  }

  @Test
  public void testDateOnlyGranularityStillRejectsFromAfterUntil() throws Exception {
    ResumptionToken token = new ResumptionToken();
    token.setFrom("2020-06-01");
    token.setUntil("2020-01-01"); // from > until is invalid, even for plain dates
    token.setSearchMark("jkhskajhdkasjd");
    token.setRows(200);
    token.setTotal(50000000L);

    try {
      token.getToken();
      Assert.fail("BadResumptionTokenException expected");
    } catch (BadResumptionTokenException e) {
      // expected
    }
  }

  @Test
  public void testTokenConstruktor() throws Exception {
    try {
      final String token = "total=50000000@@searchMark=lkjasldjadaw@@rows=200@@set=ABC@@from=2018-06-24T08:25:30Z@@until=2019-06-23T08:25:30Z@@metadataPrefix=sd";
      ResumptionToken tokenObj = new ResumptionToken(token);
      
      String tokenString = tokenObj.getToken();
      assertEquals(tokenString, tokenString);
    } catch (BadResumptionTokenException e) {
      Assert.fail("BadResumptionTokenException not expected");
    }
  }
  
  
  
  @Test
  public void testBadResumptionTokenException() throws Exception {
    try {
      ResumptionToken token = new ResumptionToken(null);
      Assert.fail("BadResumptionTokenException expected");
    } catch (BadResumptionTokenException e) {
      //Expected exception
    }

    try {
      ResumptionToken token = new ResumptionToken("");
      Assert.fail("BadResumptionTokenException expected");
    } catch (BadResumptionTokenException e) {
      //Expected exception
    }

    try {
      ResumptionToken token = new ResumptionToken("asdasdyxc");
      Assert.fail("BadResumptionTokenException expected");
    } catch (BadResumptionTokenException e) {
      //Expected exception
    }

    try {
      ResumptionToken token = new ResumptionToken("set");
      Assert.fail("BadResumptionTokenException expected");
    } catch (BadResumptionTokenException e) {
      //Expected exception
    }

  }

  @Test
  public void testTokenConstructorParsesEveryParameter() throws Exception {
    ResumptionToken token = new ResumptionToken(
        "rows=50@@searchMark=10.5072/38238@@set=a:b@@from=2000-01-01T00:00:00Z@@total=120"
            + "@@until=2001-01-01T00:00:00Z@@metadataPrefix=oai_dc");

    assertEquals(Integer.valueOf(50), token.getRows());
    assertEquals("10.5072/38238", token.getSearchMark());
    assertEquals("a:b", token.getSet());
    assertEquals("2000-01-01T00:00:00Z", token.getFrom());
    assertEquals(Long.valueOf(120), token.getTotal());
    assertEquals("2001-01-01T00:00:00Z", token.getUntil());
    assertEquals("oai_dc", token.getMetadataPrefix());
  }

  @Test(expected = BadResumptionTokenException.class)
  public void testNonNumericTotalIsRejected() throws Exception {
    new ResumptionToken("rows=50@@searchMark=abc@@total=many");
  }

  @Test(expected = BadResumptionTokenException.class)
  public void testNonNumericRowsIsRejected() throws Exception {
    new ResumptionToken("rows=x@@searchMark=abc@@total=1");
  }

  @Test(expected = BadResumptionTokenException.class)
  public void testParameterNameInOtherCaseIsIgnored() throws Exception {
    // "ROWS" passes the enum check but is not the field name, so rows stays unset
    new ResumptionToken("ROWS=50@@searchMark=abc@@total=1");
  }

  @Test
  public void cursorSurvivesTheRoundTrip() throws Exception {
    ResumptionToken token = new ResumptionToken();
    token.setSearchMark("abc");
    token.setRows(100);
    token.setTotal(250L);
    token.setMetadataPrefix("oai_dc");
    token.setCursor(100L);

    ResumptionToken parsed = new ResumptionToken(token.getToken());

    assertEquals(Long.valueOf(100), parsed.getCursor());
  }

  /** A token of a version before 1.8 has no cursor; it stays usable. */
  @Test
  public void tokenWithoutCursorIsValid() throws Exception {
    ResumptionToken parsed = new ResumptionToken("rows=100@@searchMark=abc@@total=250@@metadataPrefix=oai_dc");

    Assert.assertNull(parsed.getCursor());
    assertEquals("rows=100@@searchMark=abc@@total=250@@metadataPrefix=oai_dc", parsed.getToken());
  }

  @Test(expected = BadResumptionTokenException.class)
  public void negativeCursorIsRejected() throws Exception {
    new ResumptionToken("rows=100@@searchMark=abc@@total=250@@metadataPrefix=oai_dc@@cursor=-1");
  }

  @Test(expected = BadResumptionTokenException.class)
  public void nonNumericCursorIsRejected() throws Exception {
    new ResumptionToken("rows=100@@searchMark=abc@@total=250@@metadataPrefix=oai_dc@@cursor=x");
  }
}
