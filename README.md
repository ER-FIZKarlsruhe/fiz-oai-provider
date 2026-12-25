# FIZ-OAI-Provider

This repository provides an OAI-Provider implementation using [OAICat](https://www.oclc.org/research/areas/data-science/oaicat.html).

## Prerequisites

- Java JDK 21 or higher
- Tomcat 11
- Apache Maven 3
- A running [FIZ-OAI-Backend](https://github.com/ER-FIZKarlsruhe/fiz-oai-backend) instance


## Building the Project
This project uses Maven for build management. Ensure Maven is installed and properly configured.
To build the project, run:

```bash
mvn clean package
```

The `package` phase also writes a CycloneDX SBOM to `target/bom.json` and `target/bom.xml`
(or run `mvn cyclonedx:makeBom` on its own). It lists only what ships in the WAR: compile and
runtime scope, no test or provided dependencies. The BOM is not attached to the build, so
`mvn deploy` doesn't upload it.



## Configuration Properties

Below are detailed descriptions of configuration settings available via `oaicat.properties`:

- `OAIHandler.baseURL`
  - Required: the public URL of the OAIHandler, as harvesters reach it. It is echoed in every
    response. The provider does not start without it, so the URL can never be taken from the
    client-supplied `Host` header.
  ```properties
  OAIHandler.baseURL=https://oai.example.org/oai/OAIHandler
  ```
- `FizOaiBackend.baseURL`
  - URL of the backend
  ```properties
  FizOaiBackend.baseURL=https://oai-backend:8080/oai-backend
  ```

- `AbstractCatalog.oaiCatalogClassName`
  - Defines the OAI catalog implementation class.
  ```properties
  AbstractCatalog.oaiCatalogClassName=de.fiz_karlsruhe.FizOAICatalog
  ```
- `AbstractCatalog.recordFactoryClassName`
  - Defines the record factory implementation class.
  ```properties
  AbstractCatalog.recordFactoryClassName=de.fiz_karlsruhe.FizRecordFactory
  ```
- `AbstractCatalog.granularity`
  - Optional. Granularity of the datestamps, announced in the Identify response. The only
    supported value is `YYYY-MM-DDThh:mm:ssZ`, because the backend stores datestamps with
    seconds; the provider does not start with any other value, including `YYYY-MM-DD`.
  ```properties
  AbstractCatalog.granularity=YYYY-MM-DDThh:mm:ssZ
  ```
- `AbstractCatalog.harvestable`
  - Set to `false` to switch off ListIdentifiers and ListRecords, e.g. while the backend is
    re-indexed. Both verbs then answer with HTTP 503 and a `Retry-After` header; the other
    verbs keep working.
  ```properties
  AbstractCatalog.harvestable=false
  ```
- `OAIHandler.serviceUnavailable`
  - Set to `true` to take the whole provider down for maintenance. Every request is answered
    with HTTP 503 and a `Retry-After` header. Any other value leaves the provider running.
  ```properties
  OAIHandler.serviceUnavailable=true
  ```
- `OAIHandler.retryAfterSeconds`
  - The period announced in the `Retry-After` header of a 503 answer. Default: 600.
  ```properties
  OAIHandler.retryAfterSeconds=600
  ```
- `FizOAICatalog.maxListSize`
  - Maximum number of records returned per request.
  ```properties
  FizOAICatalog.maxListSize=100
  ```
- `FizRecordFactory.defaultMetadataPrefix`
  - Default metadata prefix for records.
  ```properties
  FizRecordFactory.defaultMetadataPrefix=radar
  ```
The `Identify.*` properties and `AbstractCatalog.granularity` make up the Identify response.
They are checked at startup, and the provider does not start if a required value is missing
or illegal; the log names every problem.

- `Identify.repositoryName`
  - Required. Human-readable repository name.
  ```properties
  Identify.repositoryName=Radar OAI Repository
  ```
- `Identify.adminEmail`
  - Required. One or more administrative e-mail addresses, separated by commas. These are
    plain addresses; a leading `mailto:` is dropped with a warning.
  ```properties
  Identify.adminEmail=noreply@your-domain.de
  ```
- `Identify.earliestDatestamp`
  - Optional fallback, as `YYYY-MM-DD` or `YYYY-MM-DDThh:mm:ssZ`. The provider asks the
    backend (`GET /info/repository`, backend 1.8 or later) for the earliest datestamp and
    uses this value only if the backend holds no item yet or does not offer that request.
  ```properties
  Identify.earliestDatestamp=2000-01-01T00:00:00Z
  ```
- `Identify.deletedRecord`
  - Optional fallback: `no`, `transient` or `persistent`. The provider announces the
    `deletedRecord` setting of the backend (`GET /info/repository`, backend 1.8 or later)
    and uses this value only with a backend that does not offer that request. Without
    either, Identify is answered with HTTP 503.
  ```properties
  Identify.deletedRecord=persistent
  ```
- `Identify.repositoryIdentifier`
  - The namespace of the record identifiers, a domain name. Records are identified as
    `oai:<repositoryIdentifier>:<local identifier>`, and only identifiers with exactly this
    prefix are accepted. `FizRecordFactory.repositoryIdentifier` is the former name of the
    same setting and is still read; if both are set, they must be equal.
  ```properties
  Identify.repositoryIdentifier=fiz-karlsruhe.de
  ```
- `Identify.sampleIdentifier`
  - A sample identifier of this repository. Together with `Identify.repositoryIdentifier` it
    produces the `oai-identifier` description of the Identify response.
  ```properties
  Identify.sampleIdentifier=oai:fiz-karlsruhe.de:10.0133/10000386
  ```
- `Identify.description`
  - Optional content of one more `description` container: a single XML element in its own
    namespace, e.g. `friends`. Do not put an `oai-identifier` element here; the provider
    generates it from the two properties above.

For further information or customization, refer to [OAICat documentation](https://www.oclc.org/research/areas/data-science/oaicat.html) or contact the repository admin.
  
## Running the Application
Once built, copy the war file into the webapps folder of a Tomcat 11 server.
The oaicat.properties must be placed inside the Tomcat conf folder.
Make sure a FIZ-OAI-Backend instance is running and accessible based on your FizOaiBackend.baseURL configuration.


## Health Check Endpoints

The application exposes two endpoints intended for Kubernetes liveness/readiness probes:

- `GET /oai/health/live`
  - Always returns `200 OK` once the servlet container is serving requests. It does not check the
    backend, so a transient backend outage will not trigger a pod restart.
- `GET /oai/health/ready`
  - Returns `200 OK` once the OAI catalog has finished initializing and its format registry holds
    at least one format (proof the backend has been reachable). Returns
    `503 Service Unavailable` otherwise, with the reason in the answer, including while the
    application is shutting down.
  - OAI-PMH requires every repository to offer the format `oai_dc` with the namespace
    `http://www.openarchives.org/OAI/2.0/oai_dc/` and the schema
    `http://www.openarchives.org/OAI/2.0/oai_dc.xsd`, exactly as written here. If the backend
    has no such format, the provider is still ready, and the log holds a warning that starts
    with "The backend has no format oai_dc" or "The format oai_dc has the namespace".

Example Kubernetes probe configuration:

```yaml
livenessProbe:
  httpGet:
    path: /oai/health/live
    port: 8080
readinessProbe:
  httpGet:
    path: /oai/health/ready
    port: 8080
```

The endpoints are meant for the container platform. They reveal nothing but "OK" or a short
reason, but there is no need to publish them: if the reverse proxy forwards all of `/oai`, deny
`/oai/health` there, for example in Apache:

```apache
<Location "/oai/health">
    Require all denied
</Location>
```

## Contributing

Contributions are welcome! Please open an issue or submit a pull request.

## License

See the `LICENSE` file in the repository for license information.