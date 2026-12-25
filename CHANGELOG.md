# Changelog

## [Unreleased]

Security hardening: the findings S-01 to S-16 of the security report of 2026-12-25.

### Upgrade notes

* Docker image: let the reverse proxy send `X-Forwarded-Proto` (Apache: `RequestHeader set X-Forwarded-Proto "https"`). The image now has Tomcat's `RemoteIpValve`, which takes the scheme and the client address from the proxy; with `https` the provider sends the `Strict-Transport-Security` header. Without the header from the proxy nothing changes.
* Error responses (404, 500, 503) are plain text, e.g. `Error 503: The repository is temporarily unavailable`, in every servlet container. Monitoring that reads the HTML error page of Tomcat has to be adapted; the status codes and the `Retry-After` header are unchanged.
* The properties `ExtensionVerbs.*`, `OAIHandler.extensionPath` and `OAIHandler.missingVerbClassName` are ignored with a warning; remove them. The provider no longer reads a second configuration from a `<path>.properties` file for requests to `/OAIHandler/<path>` (the bundled `web.xml` never mapped such requests).
* Branding: `branding.header.color` and `branding.font.color` must be a CSS colour (`#97c6f4`, `navy`, `rgb(1, 52, 118)`), `branding.font.family` a list of font names, and `branding.service.url`, `branding.imprint.url` and `branding.privacy.url` absolute `http(s)` URLs. Any other value is replaced by the default with a warning in the log. A trailing `;` is still accepted.
* Remove `OAIHandler.styleSheet`. The property is ignored with a warning: the HTML view (`renderHtml=true`) always uses the stylesheet of the provider (`stylesheet.jsp`), which is styled with the `branding.*` properties. A stylesheet of your own, from a file or a URL, is no longer loaded.
* The backend must answer directly: the provider no longer follows HTTP redirects of the backend. Set `FizOaiBackend.baseURL` to the final URL.

### Fixed

* The HTML view (`renderHtml=true`) works. With `OAIHandler.styleSheet=/oai/stylesheet`, the value of the documentation, the provider looked for a file of that name, found none and answered HTTP 404, because `/stylesheet` is a JSP of the application.

### Security

* The value of an argument may have at most 2048 characters, a `resumptionToken` at most 8192. A longer value is answered with `badArgument` ("The value of the argument '...' is too long."). Before, a POST request could carry values of up to 2 MB, which were written to the log several times and sent on to the backend.
* Request values are cut off after 200 characters in the log. The resumption token of a `ListRecords` request is logged once instead of twice, and the sets of a `ListSets` response are only logged at DEBUG level.
* A request waits at most 5 seconds for a free connection to the backend and is then answered with HTTP 503 and `Retry-After`. Before, it waited up to 3 minutes, so that a burst of requests or a slow backend could occupy every server thread, including the ones that answer the health probes. The time is set with the new property `http.connection.request.timeout` (milliseconds).
* The provider does not follow redirects of the backend, so the API key cannot be sent to another host. It warns once in the log if an API key is sent to a backend URL that is not `https`.
* An answer of the backend of more than 64 million characters is not read; the request fails with HTTP 503.
* Error responses carry a fixed text instead of the message of the exception, and the application brings its own plain-text error page (`error.jsp`).
* The OAI-PMH XML responses carry the `sandbox` directive in their Content Security Policy, so a browser that displays a response does not run a script element of a record. All responses carry `Permissions-Policy` and `Cross-Origin-Opener-Policy`.
* The stylesheet of the HTML view is fixed and rendered inside the application. The provider no longer loads a stylesheet from a configured file or URL and sends no HTTP request for it.
* The service name and the URLs of the branding are HTML-escaped in the pages; colours and fonts are validated (see Upgrade notes). `branding.welcome.text` is still written as it is and may hold HTML.
* Removed the OAICat extension points that loaded classes and property files by a configured or requested name (see Upgrade notes).
* The request no longer builds a text of all servlet attributes for a debug log line; with DEBUG enabled this line contained `FizOaiBackend.apiKey`.
* `header.jsp`, `footer.jsp` and `stylesheet.jsp` lie below `WEB-INF/jsp` and can no longer be requested by a client; the URL `/oai/stylesheet` is gone.
* The identifiers `oai:<repositoryIdentifier>:.` and `oai:<repositoryIdentifier>:..` are answered with `idDoesNotExist` without a request to the backend, where the dot segment would have named the path above `/item`.
* The configuration of the integration tests no longer holds a personal e-mail address.
* Docker image: no shutdown port, the runtime user has no login shell, the build stage is pinned by digest, and the `RemoteIpValve` is configured.

## [1.8.0] – 2026-12-21

OAI-PMH 2.0 conformance fixes (phases 1 to 3 of the conformance report, findings C-01 to C-15, and the recommendations S-01 to S-04 and S-07 of phase 4). Use this version together with oai-backend 1.8.

### Upgrade notes

* Check the `oai_dc` format of the backend. OAI-PMH requires a format `oai_dc` with the namespace `http://www.openarchives.org/OAI/2.0/oai_dc/` and the schema `http://www.openarchives.org/OAI/2.0/oai_dc.xsd`, exactly as written here (`http`, not `https`). If the backend has no such format, the provider works as before and writes a warning to the log when `GET /oai/health/ready` is called ("The backend has no format oai_dc" or "The format oai_dc has the namespace"). The readiness check itself still only needs one format from the backend.
* Local identifiers with characters outside the URI character set (a space, `#`, `<`, `"`, `%`, non-ASCII characters and others) are percent-escaped in the oai-identifier, for example `oai:example.org:a%20b`. These identifiers change for harvesters; a harvester that stored the old form sees the record under the new identifier. Identifiers such as DOIs and URNs are not affected.
* The Identify configuration is checked at startup. The provider does not start if `Identify.repositoryName` or `Identify.adminEmail` is missing or illegal, or if `Identify.earliestDatestamp` or `Identify.deletedRecord` holds an illegal value. The log names every problem.
* `AbstractCatalog.granularity` must be `YYYY-MM-DDThh:mm:ssZ` or be left out. The provider does not start with `YYYY-MM-DD`: the backend stores datestamps with seconds, and a repository that announces day granularity must not deliver them. A harvester that saw day granularity before sees the new value in the Identify response; day-only `from` and `until` arguments remain legal.
* `Identify.deletedRecord` and `Identify.earliestDatestamp` are no longer required. The provider reads both from the backend (`GET /info/repository`, oai-backend 1.8) and announces what the backend reports, so Identify cannot contradict the backend any more. The properties are a fallback for an older backend and for a repository without items; you can remove them.
* A failed request to the backend is answered with HTTP 503 and a `Retry-After` header. Monitoring that looked for HTTP 500, or for an unexpected `noRecordsMatch`, has to look for 503.
* `Identify.adminEmail` holds e-mail addresses. A leading `mailto:` is dropped with a warning; remove it from the configuration.
* `Identify.repositoryIdentifier` and `FizRecordFactory.repositoryIdentifier` are one setting now. One of them is enough; if both are set, they must be equal. Prefer `Identify.repositoryIdentifier`.
* Remove `Identify.description` if it was copied from the bundled `oaicat.properties`: it held the sample of a foreign repository (`lcoa1.loc.gov`). An `oai-identifier` description in this property is now ignored; the provider generates it from `Identify.repositoryIdentifier` and `Identify.sampleIdentifier`.
* `OAIHandler.serviceUnavailable` only takes effect with the value `true`. Before, any value, including `false`, switched the provider off.
* `AbstractCatalog.harvestable=false` and `OAIHandler.serviceUnavailable=true` are now answered with HTTP 503 and a `Retry-After` header (`OAIHandler.retryAfterSeconds`, default 600) instead of `badArgument` and a 503 without the header.
* Record headers list only the most specific sets of a record: `KIT:IMK:ABC` instead of `KIT`, `KIT:IMK` and `KIT:IMK:ABC`. Membership in the parent sets follows from the setSpec, and `set=KIT` still selects the record. A harvester that reads set membership from the headers by exact comparison has to treat `KIT:IMK:ABC` as a member of `KIT`.
* Remove `AbstractCatalog.secondsToLive`. The property is ignored with a warning: resumption tokens never expired, so the `expirationDate` attribute it produced is no longer sent.
* A `badArgument` response can hold several `error` elements, one per problem, and their texts name the argument. A client that compares the error text, or expects exactly one `error` element, has to be adapted; the error codes are unchanged.

### Changed

* All argument errors of a request are reported, each with an `error` element of its own that names the argument: a missing, illegal or repeated argument, a value of illegal syntax, an illegal date. An unknown `metadataPrefix` is reported as `cannotDisseminateFormat` in the same response. Errors that need the backend (`idDoesNotExist`, `noRecordsMatch`) are only reported if the arguments are legal.
* The `resumptionToken` element of `ListIdentifiers` and `ListRecords` carries the `cursor` attribute next to `completeListSize`, also on the empty token that completes the list. A harvest that was started with an earlier version continues without `cursor`.
* The `resumptionToken` element has no `expirationDate` any more (see Upgrade notes).
* Every OAI-PMH response carries `Vary: Accept-Encoding`, so that a cache or proxy in front of the provider does not hand a compressed response to a client that did not ask for one.

### Fixed

* oai-identifiers follow the oai-identifier scheme for every local identifier (see Upgrade notes). `GetRecord` and `ListMetadataFormats` accept exactly the escaped form the repository writes and answer anything else with `idDoesNotExist`.
* A backend that is down, rejects the API key or answers with an error is no longer reported as an empty result. `GetRecord`, `ListMetadataFormats`, `ListIdentifiers`, `ListRecords` and `ListSets` answered `idDoesNotExist`, `noRecordsMatch` or `badResumptionToken` in that case, which told a harvester that there was nothing to fetch. They now answer HTTP 503 with `Retry-After`, and a resumption token stays usable. Only a 404 for a single item still means that the item does not exist.
* A resumption token whose position the backend rejects (HTTP 400, oai-backend 1.8) is answered with `badResumptionToken`.
* The `request` element of a `badArgument` response holds the base URL only, without attributes.
* Arguments are checked before the backend is queried. An illegal or repeated argument is answered with `badArgument` even if the query would return nothing.
* The non-standard `renderHtml` parameter is no longer treated as an OAI-PMH argument and no longer appears in the `request` element.
* `from` and `until` must be real dates in the form `YYYY-MM-DD` or `YYYY-MM-DDThh:mm:ssZ`. Values such as `2023-13-45`, `2023-02-30T25:61:61Z` or `2020-01-01T10` are answered with `badArgument`.
* Identifiers must start with `oai:<repositoryIdentifier>:`. An identifier with another scheme or namespace is answered with `idDoesNotExist` instead of resolving to a record of this repository, and a local identifier may contain colons.
* `ListMetadataFormats` with an identifier that is not one of this repository is answered with `idDoesNotExist` instead of HTTP 500.
* A resumption token without a `metadataPrefix`, with an unknown one or with an illegal date is answered with `badResumptionToken` instead of HTTP 500.
* Responses no longer contain empty list containers: an item without formats gives `noMetadataFormats`, a resumed `ListSets` page without sets gives `badResumptionToken`, and `ListMetadataFormats` answers with HTTP 503 while the formats could not be read from the backend yet.
* A record whose metadata cannot be loaded from the backend fails the request instead of being delivered with an empty `metadata` element.
* `repositoryName` and the other configured values of the Identify response are XML-encoded, `granularity` is the value the date arguments are checked against, and `earliestDatestamp` is shown in that granularity.

## [1.7.5] – 2026-12-19

### Security

* Values from the backend that are written into OAI-PMH responses are now XML-encoded: the datestamp and the setSpecs of a record header, and metadataPrefix, schema and metadataNamespace in `ListMetadataFormats`. A value containing `&` or `<` no longer makes the response malformed.
* `ListSets` with a resumption token that the backend rejects is now answered with `badResumptionToken` instead of HTTP 500. Needs oai-backend with the new set resumption token (see its changelog); with an older backend an invalid token is still answered with HTTP 500.
* The log file now also rolls over at 100 MB, and rolled files are deleted after 40 days or once they exceed 5 GB in total, so a flood of requests cannot fill the log volume.

## [1.7.4] – 2026-12-14

Security hardening release. Requires oai-backend 1.7.4 or later and a backend API key (see Upgrade notes).

### Upgrade notes

* The provider now sends an API key with every backend request. Configure the backend's read-only key with the environment variable `OAI_PROVIDER_BACKEND_API_KEY` or the property `FizOaiBackend.apiKey`. Without it, oai-backend 1.7.4 rejects the provider's requests.
* Request parameters are now checked against an allow-list of URI characters. Requests with other characters in a parameter are answered with `badArgument`.
* The property `OAIHandler.xmlEncodeSetSpec` has been removed; echoed request parameters are now always XML-encoded.
* `OAIHandler.baseURL` in `oaicat.properties` is now required: set it to the public URL of the OAIHandler, e.g. `https://oai.example.org/oai/OAIHandler`. Without it, or with a value that is not an absolute http(s) URL, the provider does not start.
* Log messages are now written with CR and LF encoded as `\r` and `\n`, so a multi-line message (e.g. the configuration printed at startup) appears on one line.

### Security

* Values from the request that are echoed in OAI-PMH responses and error messages are now always XML-encoded.
* The HTML record view now shows the metadata as escaped text.
* The backend API key is masked in the configuration log output.
* The provider no longer takes the baseURL from the client-supplied `Host` header; `OAIHandler.baseURL` is required.
* The JSP pages no longer create HTTP sessions. Should a session ever be created, its cookie is `HttpOnly` and `Secure`, and the session id is never put into URLs.
* Links in the HTML record view now URL-encode identifiers, set specs, metadata prefixes and resumption tokens, so a value containing `&` or `#` can no longer add parameters to the link.
* Links and images in the HTML record view whose URL comes from the data (e.g. `dc:identifier`, `adminEmail`, schema locations) are only created for `http`, `https` and `mailto` URLs; other schemes such as `javascript:` are shown as text only.
* CR and LF in log messages are encoded, so request values cannot forge log lines.
* Container image: the base image is pinned by digest, the WAR is unpacked at build time, and Tomcat runs read-only with `autoDeploy` and `unpackWARs` disabled.

### Changed

* Removed `commons-beanutils`.
* Removed an obsolete Firefox workaround from the record view.
* The footer links to the Open Archives Initiative as text instead of loading its logo from openarchives.org; the Content Security Policy now only allows images from the provider itself.

## [1.7.3] – 2026-11-21

### Changed

* Trigger build with new JRE
* Add CycloneDX

## [1.7.2] – 2026-10-22

### Changed

* Bumped Jackson to 2.22.4.


## [1.7.0] – 2026-09-01

This release focuses on OAI-PMH spec compliance, hardening against resource leaks and abuse, dependency/security upgrades, and Kubernetes operability. No breaking changes for existing consumers.

### OAI-PMH specification compliance
- A repeated `verb` request parameter is now correctly rejected as `badVerb`, instead of being evaluated as a `badArgument` against whichever value happened to resolve first.
- `Identify` now emits one `<adminEmail>` element per address when `Identify.adminEmail` is configured with a comma-separated list, matching the spec's "one or more" cardinality.
- `Identify` now always emits the required `<granularity>` element, falling back to `YYYY-MM-DD` when unconfigured instead of omitting it.
- `ListSets` now correctly throws `NoSetHierarchyException` when the repository has no sets, instead of returning an empty list.
- Response compression (`gzip`/`deflate`) now honors `q` values in the `Accept-Encoding` header; encodings with unparsable `q` values fail open (treated as fully acceptable) rather than being excluded.

### Reliability and security fixes
- Fixed unbounded growth of `OAIHandler`'s internal attributes cache, which could grow without bound under sustained traffic.
- Fixed a leaked `ScheduledExecutorService` on servlet shutdown/redeploy.
- Fixed a `NullPointerException` in request handling.
- Added security response headers and disabled external DTD loading to prevent XXE attacks.
- XSLT transformation now caches thread-safe `Templates` objects instead of non-thread-safe `Transformer` instances, fixing a latent thread-safety issue and improving throughput.
- Replaced the bundled jQuery 3.4.1 (known vulnerabilities) with 3.7.1.

### Kubernetes / operations
- Added `/health` liveness and readiness endpoints for use as Kubernetes probes, documented in the README.
- `LogoServlet` now supports browser caching.

### Dependencies
- Migrated from Apache HttpClient 4.5.14 (maintenance-only, EOL-track) to HttpClient 5.6.3.
- Bumped Log4j and Netty to address known CVEs.
- Removed unmaintained, manually bundled JARs (`Dbutils`, `Pears`, `SRW`, `xalan`, `xercesImpl`, and others) in favor of managed Maven dependencies; also dropped outdated XML libraries used only by integration tests.

### Quality and test coverage
- Fixed backend exceptions that were previously being swallowed instead of surfaced.
- Reused `HttpClient`, `ObjectMapper`, and compiled `Regex` instances instead of recreating them per request for reduced overhead.
- Removed dead code and resolved outstanding Sonar findings.
- Added Jacoco coverage reporting and substantially increased unit/integration test coverage across the OAI handler, catalog, and record-factory classes.
- Minor UI polish: removed extraneous blank lines from XML rendered in the results textarea.

## [1.6.1] – 2026-12-29
Server-side XSLT rendering for OAI-PMH responses

In version 1.6.1, the browser-side XSLT rendering of OAI-PMH results has been replaced with server-side XSLT rendering.
This change was necessary because Google Chrome has announced the removal of its built-in XSLT engine in 2026, which would otherwise break client-side XML-to-HTML transformations.

### New renderHtml query parameter

The OAI provider now supports a new query parameter:
```
renderHtml=true
```

When this parameter is set, the OAI-PMH XML response is transformed on the server and returned as an HTML representation.
This ensures consistent rendering across all modern browsers and removes the dependency on browser-specific XSLT support.

Existing OAI-PMH consumers that process raw XML programmatically are not affected by this change, as the default response format remains XML unless renderHtml=true is explicitly specified.


## [1.6.0] – 2025-12-12

### Java 25 LTS
The service is running now with Java 25 LTS

### Set resumption token
As defined in the OAI-PMH specification, the ListSets verb supports resumptionToken as an parameter.
Which gives the harvester the possibility to call huge sets lists in multiple steps

https://www.openarchives.org/OAI/openarchivesprotocol.html#ListSets