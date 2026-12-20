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

package ORG.oclc.oai.server.catalog;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Pattern;

import jakarta.servlet.ServletContext;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import ORG.oclc.oai.server.verb.BadArgumentException;
import ORG.oclc.oai.server.verb.BadResumptionTokenException;
import ORG.oclc.oai.server.verb.CannotDisseminateFormatException;
import ORG.oclc.oai.server.verb.IdDoesNotExistException;
import ORG.oclc.oai.server.verb.NoItemsMatchException;
import ORG.oclc.oai.server.verb.NoMetadataFormatsException;
import ORG.oclc.oai.server.verb.NoSetHierarchyException;
import ORG.oclc.oai.server.verb.OAIInternalServerError;
import de.fiz_karlsruhe.FormatRegistry;
import de.fiz_karlsruhe.model.RepositoryInfo;

/**
 * AbstractCatalog is the generic interface between OAICat and any arbitrary
 * database. Implement this interface to have OAICat work with your database.
 *
 * @author Jeffrey A. Young, OCLC Online Computer Library Center
 * @author Stefan Hofmann, FIZ Karlsruhe - Leibniz-Institut fuer Informationsinfrastruktur GmbH
 */
public abstract class AbstractCatalog {
  
  private static final Logger LOGGER = LogManager.getLogger(AbstractCatalog.class);
  
  /**
     * The RecordFactory that understands how to convert this database's
     * native "item" to the various metadataFormats to be supported.
     */
    private RecordFactory recordFactory;

    /**
     * is this repository harvestable?
     */
    private boolean harvestable = true;

    /**
     * Index into VALID_GRANULARITIES
     */
    private int supportedGranularityOffset = -1;

    /**
     * All possible valid granularities
     */
    private static final String[] VALID_GRANULARITIES = {
        "YYYY-MM-DD",
        "YYYY-MM-DDThh:mm:ssZ"
    };

    private static final Pattern DAY_PATTERN = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");

    private static final Pattern UTC_DATE_TIME_PATTERN =
        Pattern.compile("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z");

    /**
     * Default regex pattern for validating parameters (can be overridden using an AbstractCatalog.paramRegex property
     */
    private String paramRegex = "^[a-zA-Z0-9\\.\\/\\:\\_\\-!]*$";

    /**
     * Compiled form of paramRegex, kept in sync via setParamRegex()
     */
    private Pattern paramPattern = Pattern.compile(paramRegex);

    /**
     * return a handle to the RecordFactory
     * @return guess
     */
    public RecordFactory getRecordFactory() { return recordFactory; }

    public void setHarvestable(boolean harvestable) {
        this.harvestable = harvestable;
    }

    public void setParamRegex(String s) {
    	this.paramRegex = s;
    	this.paramPattern = (s != null && s.length() > 0) ? Pattern.compile(s) : null;
    }

    /**
     * Is this repository harvestable?
     * @return true if harvestable, false otherwise.
     */
    public boolean isHarvestable() { return harvestable; }

    public void setRecordFactory(RecordFactory recordFactory) {
        this.recordFactory = recordFactory;
    }

    public void setSupportedGranularityOffset(int i) {
        supportedGranularityOffset = i;
    }

    /**
     * Convert the requested 'from' parameter to the finest granularity supported
     * by this repository.
     * @exception BadArgumentException the value is no legal date of a supported granularity
     */
    public String toFinestFrom(String from)
    throws BadArgumentException {
        return toFinest(from, "T00:00:00Z");
    }

    /**
     * Convert the requested 'until' parameter to the finest granularity supported
     * by this repository
     * @exception BadArgumentException the value is no legal date of a supported granularity
     */
    public String toFinestUntil(String until)
    throws BadArgumentException {
        return toFinest(until, "T23:59:59Z");
    }

    /**
     * OAI-PMH 3.3 knows exactly two forms of a date, YYYY-MM-DD and YYYY-MM-DDThh:mm:ssZ.
     * Anything else, including a truncated value or an impossible date such as 2023-02-30,
     * has illegal syntax. A day is always accepted; a repository with seconds granularity
     * expands it to the first or last second of that day.
     */
    private String toFinest(String date, String dayExpansion) throws BadArgumentException {
        boolean secondsGranularity = supportedGranularityOffset == 1;
        if (isValidDay(date)) {
            return secondsGranularity ? date + dayExpansion : date;
        }
        if (secondsGranularity && isValidUtcDateTime(date)) {
            return date;
        }
        throw new BadArgumentException();
    }

    /**
     * Is the value an existing calendar day in the form YYYY-MM-DD?
     */
    public static boolean isValidDay(String date) {
        if (date == null || !DAY_PATTERN.matcher(date).matches()) {
            return false;
        }
        try {
            // ISO_LOCAL_DATE resolves strictly: 2023-02-30 is rejected, not moved to March
            LocalDate.parse(date, DateTimeFormatter.ISO_LOCAL_DATE);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    /**
     * Is the value an existing point in time in the form YYYY-MM-DDThh:mm:ssZ?
     */
    public static boolean isValidUtcDateTime(String date) {
        if (date == null || !UTC_DATE_TIME_PATTERN.matcher(date).matches()) {
            return false;
        }
        try {
            LocalDateTime.parse(date.substring(0, date.length() - 1), DateTimeFormatter.ISO_LOCAL_DATE_TIME);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    /**
     * The granularity of the repository, in the spelling of the protocol. Identify announces
     * this value and the date arguments are checked against it, so both always agree.
     * <p>
     * The backend stores every datestamp with seconds, so YYYY-MM-DDThh:mm:ssZ is the only
     * granularity this provider can serve; AbstractCatalog.granularity may name it or be left
     * out. Day granularity is refused: headers would still carry seconds, which the protocol
     * forbids (OAI-PMH 3.3.2).
     *
     * @return YYYY-MM-DDThh:mm:ssZ
     * @exception IllegalArgumentException the property holds another value
     */
    public static String resolveGranularity(Properties properties) {
        String granularity = properties.getProperty("AbstractCatalog.granularity");
        if (granularity == null || granularity.isBlank()
                || VALID_GRANULARITIES[1].equalsIgnoreCase(granularity.trim())) {
            return VALID_GRANULARITIES[1];
        }
        throw new IllegalArgumentException("AbstractCatalog.granularity must be " + VALID_GRANULARITIES[1]
                + " (or be left out), but is: " + granularity
                + ". The repository stores datestamps with seconds and cannot announce another granularity.");
    }

    /**
     * Retrieve the FormatRegistry property
     *
     * @return the FormatRegistry object containing a detailed list of oai formats supported by this application.
     */
    public FormatRegistry getFormatRegistry() { return recordFactory.getFormatRegistry(); }

    /**
     * Retrieve the list of supported Sets. This should probably be initialized
     * by the constructor from the properties object that is passed to it.
     *
     * @return a Map object containing <setSpec> values as the Map keys and
     * <setName> values for the corresponding the Map values.
     * @exception NoSetHierarchyException No sets are defined for this repository
     * @exception OAIInternalServerError An error occurred
     */
    public abstract Map listSets() throws NoSetHierarchyException, OAIInternalServerError, BadResumptionTokenException;

    /**
     * Retrieve the next cluster of supported sets.
     * @return a Map object containing <setSpec> values as the Map keys and
     * <setName> values for the corresponding the Map values.
     * @exception BadResumptionTokenException The resumptionToken is bad.
     * @exception OAIInternalServerError An error occurred
     */
    public abstract Map listSets(String resumptionToken)
    throws BadResumptionTokenException, OAIInternalServerError;

    /**
     * Factory method for creating an AbstractCatalog instance. The properties
     * object must contain the following entries:
     * <ul>
     *   <li><b>AbstractCatalog.className</b> property which points to a class
     *       that implements the AbstractCatalog interface. Note that this class
     *       must have a constructor that accepts a properties object as a
     *       parameter.</li>
     *   <li><b>Crosswalks.&lt;supported formats&gt;</b> properties which
     *       satisfy the constructor for the Crosswalks class</li>
     * </ul>
     *
     * @param properties Properties object containing entries necessary to
     * initialize the class
     * to be created.
     * @return on object instantiating the AbstractCatalog interface.
     * @exception Throwable some sort of problem occurred.
     */
    public static AbstractCatalog factory(Properties properties,
            ServletContext context)
    throws Throwable {
        AbstractCatalog oaiCatalog = null;
        String oaiCatalogClassName =
            properties.getProperty("AbstractCatalog.oaiCatalogClassName");
        String recordFactoryClassName =
            properties.getProperty("AbstractCatalog.recordFactoryClassName");
        if (oaiCatalogClassName == null) {
            throw new ClassNotFoundException(
            "AbstractCatalog.oaiCatalogClassName is missing from properties file");
        }
        if (recordFactoryClassName == null) {
            throw new ClassNotFoundException(
            "AbstractCatalog.recordFactoryClassName is missing from properties file");
        }
        Class oaiCatalogClass = Class.forName(oaiCatalogClassName);
        try {
            oaiCatalog = instantiateOaiCatalog(oaiCatalogClass, properties, context);

            LOGGER.debug("AbstractCatalog.factory: recordFactoryClassName={}", recordFactoryClassName);

            Class recordFactoryClass = Class.forName(recordFactoryClassName);
            Constructor recordFactoryConstructor =
                recordFactoryClass.getConstructor(new Class[] {Properties.class});
            oaiCatalog.recordFactory =
                (RecordFactory)recordFactoryConstructor.newInstance(new Object[] {properties});
            LOGGER.debug("AbstractCatalog.factory: recordFactory={}", oaiCatalog.recordFactory);

            String harvestable = properties.getProperty("AbstractCatalog.harvestable");
            if ("false".equals(harvestable)) {
                oaiCatalog.harvestable = false;
            }
            if (properties.getProperty("AbstractCatalog.secondsToLive") != null) {
                // resumption tokens are stateless and never expire, so no expirationDate is
                // announced (implementation guidelines 5.4)
                LOGGER.warn("AbstractCatalog.secondsToLive is ignored: resumption tokens do not expire."
                        + " Remove the property.");
            }
            String granularity = resolveGranularity(properties);
            oaiCatalog.supportedGranularityOffset = VALID_GRANULARITIES[1].equals(granularity) ? 1 : 0;
        } catch (InvocationTargetException e) {
            LOGGER.error(e.getMessage(), e);
            throw e.getTargetException();
        }
        return oaiCatalog;
    }

    private static AbstractCatalog instantiateOaiCatalog(Class oaiCatalogClass, Properties properties,
            ServletContext context) throws Exception {
        Constructor oaiCatalogConstructor;
        try {
            oaiCatalogConstructor =
                oaiCatalogClass.getConstructor(new Class[] {Properties.class,
                        ServletContext.class});
            return (AbstractCatalog) oaiCatalogConstructor.newInstance(new Object[]
                                                                              {properties, context});
        } catch (NoSuchMethodException e) {
            LOGGER.debug("No (Properties, ServletContext) constructor, falling back to (Properties)", e);
            oaiCatalogConstructor =
                oaiCatalogClass.getConstructor(new Class[] {Properties.class});
            return (AbstractCatalog) oaiCatalogConstructor.newInstance(new Object[]
                                                                              {properties});
        }
    }

    /**
     * What the database itself knows about the repository: its policy for deleted records and
     * the earliest datestamp. Identify prefers these values to the configuration, because
     * only the database can vouch for them.
     *
     * @return the repository info, or null if the database cannot tell
     */
    public RepositoryInfo getRepositoryInfo() {
        return null;
    }

    /**
     * Allow the database to return some Identify &lt;description&gt; elements
     *
     * @return an XML String fragment containing description elements
     */
    public String getDescriptions() {
        return null;
    }

    /**
     * Retrieve a list of schemaLocation values associated with the specified
     * identifier.
     *
     * @param identifier the OAI identifier
     * @return a List containing schemaLocation Strings
     * @exception IdDoesNotExistException The specified identifier doesn't exist.
     * @exception NoMetadataFormatsException The identifier exists, but no metadataFormats are
     * provided for it.
     * @exception OAIInternalServerError signals an http status code 500 problem
     */
    public abstract List getSchemaLocations(String identifier)
    throws IdDoesNotExistException, NoMetadataFormatsException, OAIInternalServerError;

    /**
     * Retrieve a list of Identifiers that satisfy the criteria parameters
     *
     * @param from beginning date in the form of YYYY-MM-DD or null if earliest
     * date is desired
     * @param until ending date in the form of YYYY-MM-DD or null if latest
     * date is desired
     * @param set set name or null if no set is desired
     * @return a Map object containing an optional "resumptionToken" key/value
     * pair and an "headers" Map object. The "headers" Map contains OAI
     * identifier keys with corresponding values of "true" or null depending on
     * whether the identifier is deleted or not.
     * @exception BadArgumentException one or more of the arguments are bad.
     * @exception CannotDisseminateFormatException the requested metadataPrefix isn't supported
     * @exception NoItemsMatchException no items fit the criteria
     * @exception NoSetHierarchyException sets aren't defined for this repository
     * @exception OAIInternalServerError signals an http status code 500 problem
     */
    public abstract Map listIdentifiers(String from, String until, String set, String metadataPrefix)
    throws BadArgumentException, CannotDisseminateFormatException, NoItemsMatchException,
    NoSetHierarchyException, OAIInternalServerError;

    /**
     * Retrieve the next set of Identifiers associated with the resumptionToken
     *
     * @param resumptionToken implementation-dependent format taken from the
     * previous listIdentifiers() Map result.
     * @return a Map object containing an optional "resumptionToken" key/value
     * pair and an "headers" Map object. The "headers" Map contains OAI
     * identifier keys with corresponding values of "true" or null depending on
     * whether the identifier is deleted or not.
     * @exception BadResumptionTokenException The resumptionToken is bad.
     * @exception OAIInternalServerError signals an http status code 500 problem
     */
    public abstract Map listIdentifiers(String resumptionToken)
    throws BadResumptionTokenException, OAIInternalServerError;

    /**
     * Retrieve the specified metadata for the specified identifier
     *
     * @param identifier the OAI identifier
     * @return the String containing the result record.
     * @exception IdDoesNotExistException The specified identifier doesn't exist.
     * @exception CannotDisseminateFormatException The identifier exists, but doesn't support
     * the specified metadataPrefix.
     * @exception OAIInternalServerError signals an http status code 500 problem
     */
    public abstract String getRecord(String identifier, String metadataPrefix)
    throws IdDoesNotExistException, CannotDisseminateFormatException, OAIInternalServerError;

    /**
     * Retrieve the specified metadata for the specified identifier
     *
     * @param identifier the OAI identifier
     * @return the String containing the result record.
     * @exception OAIInternalServerError signals an http status code 500 problem
     * @throws CannotDisseminateFormatException
     * @throws IdDoesNotExistException
     */
    public String getMetadata(String identifier, String metadataPrefix)
    throws OAIInternalServerError, IdDoesNotExistException, CannotDisseminateFormatException {
        throw new OAIInternalServerError("You need to override AbstractCatalog.getMetadata()");
    }

    /**
     * Retrieve a list of records that satisfy the specified criteria
     *
     * @param from beginning date in the form of YYYY-MM-DD or null if earliest
     * date is desired
     * @param until ending date in the form of YYYY-MM-DD or null if latest
     * date is desired
     * @param set set name or null if no set is desired
     * @return a Map object containing an optional "resumptionToken" key/value
     * pair and a "records" Iterator object. The "records" Iterator contains a
     * set of Records objects.
     * @exception BadArgumentException one or more of the arguments are bad.
     * @exception CannotDisseminateFormatException the requested metadataPrefix isn't supported
     * @exception NoItemsMatchException no items fit the criteria
     * @exception NoSetHierarchyException sets aren't defined for this repository
     * @exception OAIInternalServerError signals an http status code 500 problem
     */
    public Map listRecords(String from, String until, String set, String metadataPrefix)
    throws BadArgumentException, CannotDisseminateFormatException, NoItemsMatchException,
    NoSetHierarchyException, OAIInternalServerError {
        LOGGER.debug("in AbstractCatalog.listRecords");

        Map listIdentifiersMap = listIdentifiers(from, until, set, metadataPrefix);
        String resumptionToken = (String)listIdentifiersMap.get("resumptionToken");
        Iterator identifiers = (Iterator)listIdentifiersMap.get("identifiers");

        Map listRecordsMap = new HashMap();
        ArrayList records = new ArrayList();

        while (identifiers.hasNext()) {
            String identifier = (String)identifiers.next();
            try {
                records.add(getRecord(identifier, metadataPrefix));
            } catch (IdDoesNotExistException e) {
                LOGGER.error(e.getMessage(), e);
                throw new OAIInternalServerError("GetRecord failed to retrieve identifier '"
                        + identifier + "'");
            }
        }
        listRecordsMap.put("records", records.iterator());
        if (resumptionToken != null) {
            listRecordsMap.put("resumptionToken", resumptionToken);
        }
        return listRecordsMap;
    }

    /**
     * Retrieve the next set of records associated with the resumptionToken
     *
     * @param resumptionToken implementation-dependent format taken from the
     * previous listRecords() Map result.
     * @return a Map object containing an optional "resumptionToken" key/value
     * pair and a "records" Iterator object. The "records" Iterator contains a
     * set of Records objects.
     * @exception BadResumptionTokenException The resumptionToken is bad.
     * @exception OAIInternalServerError signals an http status code 500 problem
     */
    public Map listRecords(String resumptionToken)
    throws BadResumptionTokenException, OAIInternalServerError {
        Map listIdentifiersMap = listIdentifiers(resumptionToken);
        resumptionToken = (String)listIdentifiersMap.get("resumptionToken");
        Iterator identifiers = (Iterator)listIdentifiersMap.get("identifiers");
        String metadataPrefix = (String)listIdentifiersMap.get("metadataPrefix");

        Map listRecordsMap = new HashMap();
        ArrayList records = new ArrayList();

        while (identifiers.hasNext()) {
            String identifier = (String)identifiers.next();
            try {
                records.add(getRecord(identifier, metadataPrefix));
            } catch (IdDoesNotExistException e) {
                LOGGER.error(e.getMessage(), e);
                throw new OAIInternalServerError("GetRecord failed to retrieve identifier '"
                        + identifier + "'");
            } catch (CannotDisseminateFormatException e) {
                // someone cheated
                LOGGER.error(e.getMessage(), e);
                throw new BadResumptionTokenException();
            }
        }
        listRecordsMap.put("records", records.iterator());
        if (resumptionToken != null) {
            listRecordsMap.put("resumptionToken", resumptionToken);
        }
        return listRecordsMap;
    }

    public Map getResumptionMap(String resumptionToken) {
        return getResumptionMap(resumptionToken, -1, -1);
    }

    /**
     * The resumptionToken element of a list response. No expirationDate is given, because the
     * tokens do not expire (implementation guidelines 5.4).
     *
     * @param resumptionToken the token for the next request, or null
     * @param completeListSize the size of the complete list, or a negative value if unknown
     * @param cursor the number of entries delivered before this response, or a negative value
     * if unknown
     * @return the token and its attributes, or null if there is no token
     */
    public Map getResumptionMap(String resumptionToken, int completeListSize, int cursor) {
        return resumptionToken == null ? null : getFlowControlMap(resumptionToken, completeListSize, cursor);
    }

    /**
     * As getResumptionMap, but also for the response that completes a list: without a token
     * the element is empty and still carries completeListSize and cursor (OAI-PMH 3.5).
     */
    public static Map getFlowControlMap(String resumptionToken, long completeListSize, long cursor) {
        Map resumptionMap = new HashMap();
        if (resumptionToken != null) {
            resumptionMap.put("resumptionToken", resumptionToken);
        }
        if (completeListSize >= 0) {
            resumptionMap.put("completeListSize", Long.toString(completeListSize));
        }
        if (cursor >= 0) {
            resumptionMap.put("cursor", Long.toString(cursor));
        }
        return resumptionMap;
    }

    /**
     * close the repository
     */
    public abstract void close();

    /**
     * Validate the parameter value
     * The default regex pattern can be overridden by setting a AbstractCatalog.paramRegex property
     *
     * @param value
     * @return true if the parameter is valid, false if not
     */
	public boolean isValidParam(String value) {
		if (paramPattern != null) {
			return paramPattern.matcher(value).matches();
		}
		return true;
	}
}
