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

package de.fiz_karlsruhe.integration.conformance;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.rules.TestRule;
import org.junit.runner.Description;
import org.junit.runners.model.Statement;

/**
 * Inverts the result of tests annotated with {@link KnownDeviation}: an assertion failure is
 * the expected outcome and passes, a test that passes is reported as a failure. Only
 * {@link AssertionError} counts as the deviation; any other exception (no connection to the
 * provider, a broken test) still fails the test.
 */
public class KnownDeviationRule implements TestRule {

  private static final Logger LOGGER = LogManager.getLogger(KnownDeviationRule.class);

  /** System property that disables the inversion, so the open deviations show up as failures. */
  public static final String STRICT_PROPERTY = "conformance.strict";

  @Override
  public Statement apply(Statement base, Description description) {
    KnownDeviation knownDeviation = description.getAnnotation(KnownDeviation.class);
    if (knownDeviation == null || Boolean.getBoolean(STRICT_PROPERTY)) {
      return base;
    }
    return new Statement() {
      @Override
      public void evaluate() throws Throwable {
        try {
          base.evaluate();
        } catch (AssertionError deviation) {
          LOGGER.warn("KNOWN DEVIATION {} confirmed by {}: {}", knownDeviation.value(),
              description.getMethodName(), deviation.getMessage());
          return;
        }
        throw new AssertionError("Finding " + knownDeviation.value() + " no longer reproduces in "
            + description.getMethodName() + ": remove @KnownDeviation from this test.");
      }
    };
  }
}
