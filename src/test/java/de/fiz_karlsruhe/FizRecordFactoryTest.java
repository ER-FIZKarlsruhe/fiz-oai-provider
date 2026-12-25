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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mockStatic;

import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.Properties;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;

import de.fiz_karlsruhe.model.Format;
import de.fiz_karlsruhe.model.Item;
import de.fiz_karlsruhe.model.Transformation;

public class FizRecordFactoryTest {

  private FizRecordFactory factory;

  @Before
  public void init() throws Exception {
    Properties properties = new Properties();
    properties.setProperty("FizOaiBackend.baseURL", "http://localhost:1080/");
    properties.setProperty("FizRecordFactory.repositoryIdentifier", "fiz-karlsruhe.de");
    properties.setProperty("FizRecordFactory.refreshFormatSeconds", "999999");

    // The constructor reaches out to the backend to seed the FormatRegistry; stub it out so this
    // test exercises only FizRecordFactory's own record-mapping logic, not BackendService/HTTP.
    try (MockedStatic<FizRecordFactory> mocked = mockStatic(FizRecordFactory.class)) {
      mocked.when(() -> FizRecordFactory.initFormats(properties))
          .thenReturn(Collections.singletonList(new Format()));
      mocked.when(() -> FizRecordFactory.initTransformations(properties))
          .thenReturn(Collections.singletonList(new Transformation()));

      factory = new FizRecordFactory(properties);
    }
  }

  @After
  public void tearDown() {
    factory.shutdown();
  }

  @Test
  public void fromOAIIdentifierExtractsLocalIdentifierAfterRepositoryPrefix() {
    assertEquals("10.0133/10000386", factory.fromOAIIdentifier("oai:fiz-karlsruhe.de:10.0133/10000386"));
  }

  @Test
  public void fromOAIIdentifierRejectsDotSegments() {
    assertNull(factory.fromOAIIdentifier("oai:fiz-karlsruhe.de:."));
    assertNull(factory.fromOAIIdentifier("oai:fiz-karlsruhe.de:.."));
    // dots inside an identifier are ordinary characters
    assertEquals("../a", factory.fromOAIIdentifier("oai:fiz-karlsruhe.de:../a"));
    assertEquals("...", factory.fromOAIIdentifier("oai:fiz-karlsruhe.de:..."));
  }

  @Test
  public void fromOAIIdentifierReturnsNullForMalformedIdentifier() {
    assertNull(factory.fromOAIIdentifier("not-a-valid-oai-identifier"));
    assertNull(factory.fromOAIIdentifier("oai:fiz-karlsruhe.de:"));
    assertNull(factory.fromOAIIdentifier(null));
  }

  @Test
  public void fromOAIIdentifierReturnsNullForAnotherSchemeOrNamespace() {
    assertNull(factory.fromOAIIdentifier("foo:bar:10.0133/10000386"));
    assertNull(factory.fromOAIIdentifier("oai:example.org:10.0133/10000386"));
    assertNull(factory.fromOAIIdentifier("OAI:fiz-karlsruhe.de:10.0133/10000386"));
  }

  @Test
  public void fromOAIIdentifierKeepsColonsOfTheLocalIdentifier() {
    assertEquals("urn:nbn:de:0001-1", factory.fromOAIIdentifier("oai:fiz-karlsruhe.de:urn:nbn:de:0001-1"));
  }

  @Test
  public void getOAIIdentifierPrependsRepositoryIdentifier() {
    Item item = new Item();
    item.setIdentifier("10.0133/10000386");

    assertEquals("oai:fiz-karlsruhe.de:10.0133/10000386", factory.getOAIIdentifier(item));
  }

  /** C-15, oai-identifier guideline 2.1: characters outside the URI character set are escaped. */
  @Test
  public void getOAIIdentifierEscapesCharactersOutsideTheUriCharacterSet() {
    Item item = new Item();
    item.setIdentifier("a b#c<d>ä€\uD83D\uDE00%2F\"");

    assertEquals("oai:fiz-karlsruhe.de:a%20b%23c%3Cd%3E%C3%A4%E2%82%AC%F0%9F%98%80%252F%22",
        factory.getOAIIdentifier(item));
  }

  @Test
  public void identifiersInTheUriCharacterSetStayAsTheyAre() {
    String localIdentifier = "10.0133/abc-DEF_1.2!~*'();/?:@&=+$,";
    Item item = new Item();
    item.setIdentifier(localIdentifier);

    assertEquals("oai:fiz-karlsruhe.de:" + localIdentifier, factory.getOAIIdentifier(item));
    assertEquals(localIdentifier, factory.fromOAIIdentifier("oai:fiz-karlsruhe.de:" + localIdentifier));
  }

  @Test
  public void fromOAIIdentifierTurnsTheEscapedFormBack() {
    for (String localIdentifier : new String[] { "a b#c<d>ä€\uD83D\uDE00%2F\"", "100%", "a+b c", "x%zz" }) {
      Item item = new Item();
      item.setIdentifier(localIdentifier);

      assertEquals(localIdentifier, factory.fromOAIIdentifier(factory.getOAIIdentifier(item)));
    }
  }

  /** Guideline 2.3: identifiers are equal only as identical strings. */
  @Test
  public void fromOAIIdentifierAcceptsOnlyTheFormThisRepositoryWrites() {
    assertEquals("a b", factory.fromOAIIdentifier("oai:fiz-karlsruhe.de:a%20b"));

    assertNull("unescaped space", factory.fromOAIIdentifier("oai:fiz-karlsruhe.de:a b"));
    assertNull("unescaped non-ASCII", factory.fromOAIIdentifier("oai:fiz-karlsruhe.de:ä"));
    assertNull("lowercase hex digits", factory.fromOAIIdentifier("oai:fiz-karlsruhe.de:%c3%a4"));
    assertNull("needless escape", factory.fromOAIIdentifier("oai:fiz-karlsruhe.de:%41"));
    assertNull("incomplete escape", factory.fromOAIIdentifier("oai:fiz-karlsruhe.de:a%2"));
    assertNull("no hex digits", factory.fromOAIIdentifier("oai:fiz-karlsruhe.de:a%zz"));
    assertNull("plus is not a space", factory.fromOAIIdentifier("oai:fiz-karlsruhe.de:a+b").equals("a b") ? "x" : null);
  }

  @Test
  public void getLocalIdentifierReturnsRawItemIdentifier() {
    Item item = new Item();
    item.setIdentifier("10.0133/10000386");

    assertEquals("10.0133/10000386", factory.getLocalIdentifier(item));
  }

  @Test
  public void getDatestampReturnsItemDatestamp() {
    Item item = new Item();
    item.setDatestamp("2021-06-01T00:00:00Z");

    assertEquals("2021-06-01T00:00:00Z", factory.getDatestamp(item));
  }

  @Test
  public void getSetSpecsReturnsItemSets() {
    Item item = new Item();
    item.setSets(Arrays.asList("institution:hannover", "fiz"));

    Iterator setSpecs = factory.getSetSpecs(item);

    assertEquals("institution:hannover", setSpecs.next());
    assertEquals("fiz", setSpecs.next());
    assertFalse(setSpecs.hasNext());
  }

  @Test
  public void getAboutsIsAlwaysNull() {
    assertNull(factory.getAbouts(new Item()));
  }

  @Test
  public void isDeletedReflectsItemDeleteFlag() {
    Item deletedItem = new Item();
    deletedItem.setDeleteFlag(true);
    Item activeItem = new Item();
    activeItem.setDeleteFlag(false);

    assertTrue(factory.isDeleted(deletedItem));
    assertFalse(factory.isDeleted(activeItem));
  }

  @Test
  public void isDeletedReturnsFalseForNullNativeItem() {
    assertFalse(factory.isDeleted(null));
  }

  @Test
  public void quickCreateAlwaysDefersToDefaultCreateLogic() {
    assertNull(factory.quickCreate(new Item(), "schema", "oai_dc"));
  }

  @Test
  public void headerListsOnlyTheMostSpecificSetSpecs() {
    assertEquals(Arrays.asList("KIT:IMK:ABC", "FIZ"),
        FizRecordFactory.mostSpecificSetSpecs(Arrays.asList("KIT", "KIT:IMK", "KIT:IMK:ABC", "FIZ")));
  }

  @Test
  public void setSpecsOfDifferentBranchesAreAllKept() {
    assertEquals(Arrays.asList("KIT:IMK", "KIT:SCC"),
        FizRecordFactory.mostSpecificSetSpecs(Arrays.asList("KIT", "KIT:IMK", "KIT:SCC")));
  }

  @Test
  public void aSetSpecThatOnlySharesItsFirstCharactersIsNoAncestor() {
    assertEquals(Arrays.asList("KIT", "KITX:IMK"),
        FizRecordFactory.mostSpecificSetSpecs(Arrays.asList("KIT", "KITX:IMK")));
  }

  @Test
  public void mostSpecificSetSpecsCopesWithNullAndDuplicates() {
    assertTrue(FizRecordFactory.mostSpecificSetSpecs(null).isEmpty());
    assertEquals(Arrays.asList("A:B"),
        FizRecordFactory.mostSpecificSetSpecs(Arrays.asList("A", null, "A:B", "A:B")));
  }

  @Test
  public void getSetSpecsReturnsOnlyTheMostSpecificSetSpecs() {
    Item item = new Item();
    item.setSets(Arrays.asList("KIT", "KIT:IMK"));

    Iterator setSpecs = factory.getSetSpecs(item);

    assertEquals("KIT:IMK", setSpecs.next());
    assertFalse(setSpecs.hasNext());
  }
}
