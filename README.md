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
- `OAIHandler.styleSheet`
  - Include an XSL stylesheet reference to render XML responses into HTML format.
  ```properties
  OAIHandler.styleSheet=/oai/stylesheet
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
- `AbstractCatalog.secondsToLive`
  - Cache lifetime (in seconds) for responses.
  ```properties
  AbstractCatalog.secondsToLive=3600
  ```
- `AbstractCatalog.granularity`
  - Timestamp granularity for date/time information in OAI responses. Choose one format:
  ```properties
  AbstractCatalog.granularity=YYYY-MM-DD
  #AbstractCatalog.granularity=YYYY-MM-DDThh:mm:ssZ
  ```
- `FizOAICatalog.maxListSize`
  - Maximum number of records returned per request.
  ```properties
  FizOAICatalog.maxListSize=100
  ```
- `FizRecordFactory.repositoryIdentifier`
  - Identifier for your OAI-PMH repository.
  ```properties
  FizRecordFactory.repositoryIdentifier=fiz-karlsruhe.de
  ```
- `FizRecordFactory.defaultMetadataPrefix`
  - Default metadata prefix for records.
  ```properties
  FizRecordFactory.defaultMetadataPrefix=radar
  ```
- `Identify.repositoryName`
  - Human-readable repository name.
  ```properties
  Identify.repositoryName=Radar OAI Repository
  ```
- `Identify.adminEmail`
  - Administrative contact email.
  ```properties
  Identify.adminEmail=mailto:noreply@your-domain.de
  ```
- `Identify.earliestDatestamp`
  - Earliest timestamp available in the repository.
  ```properties
  Identify.earliestDatestamp=2000-01-01T00:00:00Z
  ```
- `Identify.deletedRecord`
  - Policy for deleted records handling (`no`, `transient`, or `persistent`).
  ```properties
  Identify.deletedRecord=no
  ```
- `Identify.repositoryIdentifier`
  - Unique identifier for your repository.
  ```properties
  Identify.repositoryIdentifier=fiz-karlsruhe.de
  ```
- `Identify.sampleIdentifier`
  - Sample identifier demonstrating the repository’s format.
  ```properties
  Identify.sampleIdentifier=oai:fiz-karlsruhe.de:10.0133/10000386
  ```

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
    at least one format (proof the backend has been reachable). Returns `503 Service Unavailable`
    otherwise, including while the application is shutting down.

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

## Contributing

Contributions are welcome! Please open an issue or submit a pull request.

## License

See the `LICENSE` file in the repository for license information.