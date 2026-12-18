# pcs-api

## Building and deploying the application

### Building the application

The project uses [Gradle](https://gradle.org) as a build tool. It already contains
`./gradlew` wrapper script, so there's no need to install gradle.

To build the project execute the following command:

```bash
  ./gradlew build
```


### Running pcs-api with local CCD

```bash
./gradlew bootWithCCD
```

Above command starts PCS API + CCD & all dependencies

This will start several containers:

| Container                         | Port |
| --------------------------------- | ---- |
| PCS-API                           | 3206 |
| XUI Manage case (UI Access point) | 3000 |
| Elastic search                    | 9200 |
| Postgres Database                 | 6432 |
| IDAM Simulator                    | 5062 |
| XUI Manage org                    | 3001 |

Once successfully loaded open XUI at http://localhost:3000
See CftlibConfig.java for users and login details.

#### Local environment variables

pcs-api reads configuration from the **process environment** (and Spring system properties). Values are wired in
`src/main/resources/application.yaml` using the usual `${VAR_NAME:default}` pattern.

A root `.env` file is **not** loaded automatically by Spring or by `./gradlew bootWithCCD`. To override local
defaults, set variables in the same terminal session (or IDE run configuration) before starting the app, for
example:

```bash
export SOME_VAR=value
./gradlew bootWithCCD
```

**Only export the variables you intend to override.** A local `.env` can be a handy place to
keep candidate values, but pcs-api will not read that file. If you export every variable
from it into the shell (or IDE run config) before `bootWithCCD`, values such as
`SERVER_PORT` can conflict with the managed local stack.

By default, this runs with local instance of IDAM and
S2S services. However sometimes it may be required to run
with the AAT instances of those services, (for example when running both pcs-frontend and pcs-api locally).

To do this, edit the `build.gradle` file before running the `bootWithCCD` task and replace

```
authMode = AuthMode.Local
```

with

```
authMode = AuthMode.AAT
```

Then set the following environment variables (as above) based on the value below or named secret
from the PCS AAT key vault:

| Environment Variable         | Value or Secret Name                                                         |
| ---------------------------- | ---------------------------------------------------------------------------- |
| LOCATION_REF_URL             | AAT rd-location-ref-api URL (ask the team)                                   |
| DATA_STORE_URL_BASE          | https://ccd-data-store-api-pcs-api-pr-{CHANGE_ID}.preview.platform.hmcts.net |
| PCS_API_S2S_SECRET           | secret: pcs-api-s2s-secret                                                   |
| IDAM_CLIENT_SECRET           | secret: pcs-api-idam-secret                                                  |
| PCS_IDAM_SYSTEM_USERNAME     | secret: idam-system-user-name                                                |
| PCS_IDAM_SYSTEM_PASSWORD     | secret: idam-system-user-password                                            |
| PCS_PRD_ADMIN_USERNAME       | secret: pcs-prd-admin-username                                               |
| PCS_PRD_ADMIN_PASSWORD       | secret: pcs-prd-admin-password                                               |
| IDAM_PCS_USER_PASSWORD       | secret: idam-pcs-user-password                                               |
| PCS_SOLICITOR_AUTOMATION_UID | secret: pcs-solicitor-automation-uid                                         |

Finally, run the service with the `bootWithCCD` task as above.

In order to test if the API is healthy, you can call its health endpoint:

```bash
  curl http://localhost:3206/health
```

You should get a response similar to this:

```
  {"status":"UP","components":{"coreCaseData":{"status":"UP"},"db":{"status":"UP","details":{"database":"PostgreSQL","validationQuery":"isValid()"}},"dbScheduler":{"status":"UP","details":{"state":"started"}},"discoveryComposite":{"description":"Discovery Client not initialized","status":"UNKNOWN","components":{"discoveryClient":{"description":"Discovery Client not initialized","status":"UNKNOWN"}}},"diskSpace":{"status":"UP","details":{"total":494384795648,"free":167924658176,"threshold":10485760,"path":"/Users/jakegowler/Documents/HMCTS/pcs/pcs-api/.","exists":true}},"ping":{"status":"UP"},"refreshScope":{"status":"UP"},"serviceAuth":{"status":"UP"},"ssl":{"status":"UP","details":{"validChains":[],"invalidChains":[]}}}}
```

To access the swagger documentation for the API, go to http://localhost:3206/swagger-ui/index.html.

#### Document Management

To get document upload working locally, set the environment variable `LOCAL_DOC_SERVICES=true` in your Run config or before
running `bootWithCCD` in a shell. This will start a docker container with dm-store and its dependencies and
also override the necessary environment variables in `build.gradle` so that CDAM and ExUI will talk
to the local dm-store.

The first time this is run locally there will be a small additional delay at startup while the dm-store container
spins up. However, it will remain up even when `bootWithCCD` is stopped so restarting pcs-api will not incur that
additional delay each time.

In order for document generation and viewing of documents in Case File View to work, it is currently necessary
to be on the VPN as the AAT version of Docmosis is still used. (This does not need `AuthMode.AAT`).

NOTE: This is a new configuration for running the dm-store locally. If it proves to be practical for developers
then it may be updated to alwys run when `AuthMode.Local` is set.

If the above fails, then it may be easier to connect
to AAT dependencies using a VPN, by setting the authentication mode to `AuthMode.AAT` as described above and ensuring
that `LOCAL_DOC_SERVICES` is not set to `true`. In this case also set `XUI_DOCUMENTS_API_V2` to the AAT case document
AM API URL (ask the team) so that ExUI uses the AAT document services.


#### Generating the CCD definition XLS

We can generate the xlsx spreadsheet by running the script:

```
./bin/create-xlsx.sh
```

This spreadsheet can be found in: /build/definitions/CCD_Definition_PCS_ENVIRONMENT.xlsx

You can specify which environment to generate the spreadsheet for by passing it in when calling the script. E.g ./bin/create-xlsx.sh preview.

If you encounter the error:

```
 [{"code":"UNAUTHORIZED","message":"authentication required,}]
```

Run:

```
az login
```

```
- az acr login -n hmctsprod
```

### Enabling work allocation for local Dev

To enable work allocation for local dev, run:

```
docker compose -f docker-compose-wa.yml up -d
```

You may need to authenticate to the `hmctssandbox` and `hmctsprod` ACR repos first:

```
az acr login -n hmctssandbox
az acr login -n hmctsprod
```

This will start a local Camunda instance and wa-workflow-api. The camunda-local instance
will call the wa-workflow-api to initiate tasks shortly after the task is created in Camunda.

The Camunda container only uses an in-memory H2 DB for simplicity so any changes are lost on restart.
However it will automatically load any DMNs in /src/main/resources/dmn at startup so will reset to
whatever is in the local workspace. If you make changes to the DMNs and wish to update them in
Camunda without restarting the container then run this script to re-import them:

```
cd /bin/wa
./local-import-dmn-diagrams.sh
```


### Running the tests

The Functional tests use [Rest Assured](https://rest-assured.io) and [Serenity](https://serenity-bdd.github.io) for reporting, and are located in the `/src/functionalTest` directory.

The following environment variables are needed to run the tests:

- PCS_API_S2S_SECRET
- TEST_URL
- IDAM_S2S_AUTH_URL
- IDAM_API_URL
- IDAM_SYSTEM_USERNAME
- IDAM_SYSTEM_USER_PASSWORD
- PCS_API_IDAM_SECRET
- IDAM_EXPIRED_USER_TOKEN
- S2S_EXPIRED_TOKEN
- IDAM_TESTING_SUPPORT_URL

To run the tests, use:

```bash
./gradlew functional
```

To run tests based on tags, use the following command (replace `tagName` with the desired tag):

```bash
./gradlew functional -Dtags="tagName"
```

Additionally, you can configure the tags to run in the pipeline by editing the functional task in the `build.gradle`, line:

`includeTags System.getProperty("tags", "Functional")`

After the tests run, the report will be available under the /[report-for-functional-tests](report-for-functional-tests) folder, in a file named `index.html`.

---

The E2E UI tests use [Playwright](https://playwright.dev/), and in order to access these you need to cd to the `/src/e2eTest` directory.

This is done with:

```bash
cd src/e2eTest
```

Before running any tests, please install all required packages:

```bash
yarn install
```

Running the tests:

The e2e tests use playwright, and are located in the /src/e2eTest directory.

The following environment variables are needed to run the tests:

- PCS_API_IDAM_SECRET
- IDAM_PCS_USER_PASSWORD
- DATA_STORE_URL_BASE
- MANAGE_CASE_BASE_URL
- CHANGE_ID (same as PR number - Required only pointing to Preview env)

The e2e suite can be run with the following command:

To run the critical tests/PR tagged tests, use:

```bash
yarn test:pr
```

There are also several custom test scripts available:

- `yarn test:regression` - runs regression tagged tests
- `yarn test:chrome` - runs the full E2E suite in Chrome
- `yarn test:firefox` - runs the full E2E suite in Firefox
- `yarn test:webkit` - runs the full E2E suite in WebKit (Safari engine)
- `yarn test:edge` - runs the full E2E suite in Microsoft Edge
- `yarn test:mobile-android` / `yarn test:mobile-ios` / `yarn test:mobile-ipad` - run the full suite on the matching Playwright device profile

Locally, `playwright.config.ts` registers Firefox, WebKit, Edge, and mobile projects only when `CI` is set (as on Jenkins). For a local multi-browser run, set `CI=true` or pass `--project <name>` for a project that is defined in config.

The nightly Jenkins job (`Jenkinsfile_nightly`) runs against **AAT** and offers `PLAYWRIGHT_GREP_TAG` (choice) and `PLAYWRIGHT_SPEC` (text). `handleEnvironmentSetting()` sets `E2E_TEST_SCOPE` and `E2E_SPEC` on the run; each matrix stage sets only `E2E_SUITE` in `withEnv` before `./gradlew runE2eTests` → `yarn test:<suite>`. `src/e2eTest/playwright.config.ts` reads those env vars for grep and `testMatch`.

To open generated Allure report

```bash
yarn test:openAllureReport
```

Permanent IDAM Users:
All permanent users needs to be added to ./data/permanent-users.data
Temporary IDAM Users:
During test execution, temporary users are automatically created and tracked in a file ./data/.temp-users.data.json
Update ./config/global-setup.config with list of roles for which temporary users needs to be created along with the key/name to
identify them.

### Running with Wiremock in local environment

The docker-compose-wiremock.yml in the project root will start wiremock with mappings
from the wiremock/mappings folder. Currently this has mappings to simulate the payment API
callback and also to provide a fixed professional ref data response for an organisation.

It also stubs HMC's `GET /hearing/{id}` (`wiremock/mappings/hmc`): any numeric hearing ID returns a listed
hearing, and hearing `2000000404` returns HMC's 404. The same stubs are loaded into the Preview Wiremock pod,
which pcs-api then uses for HMC.

It can be run as follows:

```
docker compose -f docker-compose-wiremock.yml up -d
```

### Creating a case from a scanned paper claim

A caseworker makes a case from a scanned N5 and N119 in pcs-frontend, with no draft case: nothing is a case until the
claim is submitted. In Manage Case, "Create case from paper" is the creation event `ext:createCaseFromPaper`, whose id
starts with `ext:` so that Manage Case sends the caseworker to pcs-frontend (`/paper-claim/upload`).

1. The frontend uploads the PDF to CDAM and calls `POST /paper-scans`, which stores the scan for the caseworker who
   uploaded it (their IDAM user id) and schedules a task that reads it with Azure Document Intelligence. What was read,
   with its confidence, page and where on the page, is stored on the scan.
2. The frontend polls `GET /paper-scans/{id}` until the scan is `EXTRACTED` or `FAILED`, then shows the review from
   `GET /paper-scans/{id}/review` beside the PDF from `GET /paper-scans/{id}/document`.
3. `PUT /paper-scans/{id}/answers` validates the answers as the online claim does and saves them on the scan: 200 with
   `{}`, or 400 with `{ "errors": [...] }`.
4. Submitting creates the case through the data store with the event `ext:createCaseFromPaper` and the case data
   `{ "paperScanId": "<id>" }`. The submit handler checks the scan is the caseworker's and has saved answers, validates
   them again, creates the claim in "Pending Case Issued", attaches the scan to the case as a document and marks the
   scan `CASE_CREATED`, under a lock that stops a second submit making a second case. A refusal comes back as the
   submit's errors.

The endpoints take the IDAM user token and an S2S token, and are for the hearing-centre caseworker roles. A scan can only
be read or changed by the caseworker who uploaded it; anyone else gets 404. Scans that never became a case are deleted
after 20 hours by `paper-scan-cleanup` (`PAPER_SCAN_CLEANUP_DISCARD_AFTER_HOURS`), a little under the day CDAM keeps an
unattached upload, and their documents expire with it. A scan whose document CDAM has already deleted is refused when the case
is created, and marked `EXPIRED`. A case made from a scan keeps what was
read from it on its "Extracted from scan" tab, and is never disposed of as an abandoned draft.

pcs-api calls the PCS-owned Document Intelligence resource directly, with an Entra token for
`https://cognitiveservices.azure.com/.default` acquired through `DefaultAzureCredential`. There are no keys. The
resource is only configured in AAT and in previews, where pcs-api reaches it as `pcs-aat-mi`; the endpoint is
`https://pcs-document-intelligence-aat.cognitiveservices.azure.com`. Other environments have no endpoint and fail the
extraction with "Document Intelligence is not configured in this environment".

Local runs use the WireMock stub in `wiremock/mappings/document-intelligence` (start it as above), which is the
default and needs no credentials. Developers have no role on the AAT account and its public access is off, so it
cannot be called from a local machine.

The other settings (`api-version`, model, polling and retries) are under `document-intelligence` in `application.yaml`.

Uploading the scan needs the local document services described under [Document Management](#document-management). Set
`LOCAL_DOC_SERVICES=true` before running `bootWithCCD`: `docker-compose-documents.yml` maps `host.docker.internal` to the
host in the dm-store container, which dm-store needs to validate CDAM's service-to-service calls, and `build.gradle` sets
`CCD_DOCUMENT_URL_PATTERN=http://localhost:4506/documents/[A-Za-z0-9-]+.*` and `DM_STORE_APP_URL=http://localhost:4506`.
If a dm-store container created before that mapping existed is still running, remove it with
`docker rm -f dm-store` so it is recreated.

### Running with Wiremock in Preview environment

To enable a Wiremock pod in the Preview environment for a PR, add the label `pr-values:wiremock` to the PR. This
will deploy a Wiremock instance pre-configured to respond to health/liveness checks, and proxy any requests
for certain APIs to their AAT origin.

Those API requests can then have mappings added for them to change the response. For example to update the Fee Register
response for the possession claim fee:

**POST** https://wiremock-pcs-api-pr-NNNN.preview.platform.hmcts.net/__admin/mappings

**Headers**: Content-Type:application/json

**Body**:

```json
{
  "request": {
    "method": "GET",
    "urlPath": "/fees-register/fees/lookup",
    "queryParameters": {
      "service": {
        "equalTo": "possession claim"
      },
      "jurisdiction1": {
        "equalTo": "civil"
      },
      "jurisdiction2": {
        "equalTo": "county court"
      },
      "channel": {
        "equalTo": "default"
      },
      "event": {
        "equalTo": "issue"
      },
      "amount_or_volume": {
        "equalTo": "1"
      },
      "keyword": {
        "equalTo": "PossessionCC"
      }
    }
  },
  "response": {
    "status": 200,
    "jsonBody": {
      "code": "FEE0412",
      "description": "Recovery of Land - County Court (Test)",
      "version": 1,
      "fee_amount": 1234.56
    },
    "headers": {
      "Content-Type": "application/json"
    }
  }
}
```

### Running with Access Management (RAS/ORM) in Preview environment

To enable RAS (am-role-assignment-service) and ORM (am-org-role-mapping-service) pods in the Preview
environment for a PR, add the label `pr-values:ccd-am` to the PR. This is a **standalone alternative
to** `pr-values:ccd` — it deploys its own full CCD stack (ccd, xui-webapp, xui-mo-webapp,
ccd-case-document-am-api, aac-manage-case-assignment) plus the RAS and ORM pods, with
AAC/XUI/XUI-MO/CCD pointed at those preview RAS/ORM pods instead of AAT, allowing role/case
assignment to be tested end-to-end against preview data. Apply only one of `pr-values:ccd` or
`pr-values:ccd-am` to a PR — never both — since they would otherwise deploy conflicting, overlapping
CCD stacks.

A standalone `values.ccd-am.preview.template.yaml` file is used instead of a `pr-values:ccd` overlay
because of the risk of variable conflicts. The CNP Jenkins pipeline merges label templates in
whatever order GitHub happens to return that PR's label list — not a guaranteed or alphabetical
order. An overlay file depends on loading *after* the file(s) it overrides; with no deterministic
ordering guarantee, `values.ccd-am.preview.template.yaml` could merge before
`values.ccd.preview.template.yaml` and have its RAS/ORM URL overrides silently overwritten by CCD's
AAT defaults. Making `values.ccd-am.preview.template.yaml` fully self-contained (its own copy of the
CCD stack, not a diff against it) avoids the issue.

## Feature flags

We use [LaunchDarkly](https://launchdarkly.com) for feature flags, so behaviour can be turned on or
off per environment without a redeploy. Flags live in the `FeatureFlag` enum and are read through
`FeatureToggleService`:

```java
if (featureToggle.isEnabled(FeatureFlag.SDP_EXPORT)) {
    // ...
}
```

Each flag has a key matching the LaunchDarkly dashboard and a default served when LaunchDarkly can't
be reached. To add one, add a constant
(`MY_FEATURE("my-feature-enabled", false)`) and create the matching flag in LaunchDarkly; to retire
one, delete the constant and the compiler points you at every use.

The SDK key comes from the key vault (`LAUNCHDARKLY_SDK_KEY`) and `LAUNCHDARKLY_ENV` sets the
environment used for targeting.

`case-bundle-view-enabled` controls who is given the case bundle (the hidden `caseBundles` field
behind the case title's download link, and the Make Order link) separately from
background generation.
It defaults to false, including when the flag is missing or LaunchDarkly is unavailable without a
cached value. Keep it off in prod while enabling `CASE_BUNDLE_ENABLED` on API and worker pods.
To preview it, target individual IDAM IDs as LaunchDarkly `user` context keys. Judges, Hearing Centre Admins and
Hearing Centre Team Leaders can download the bundle from the case title; Case File View does not list it. Only judges see it in Make Order.
`isEnabledFor(flag, userId)` includes the environment attribute and sends no name or email. The separately flagged make-order journey is unaffected.

### Local Dev

When running the pcs-api locally, set `LAUNCHDARKLY_OFFLINE` to `true` which will mean that the feature flag
settings from `gradle.properties` will be used as the fallback. This is set up by default for cftLibTest and bootWithCcd.

To override a flag when running locally, set the corresponding **Gradle** property on the command line,
for example:

```
./gradlew bootWithCcd -Pfeature.sdp-export-enabled=true
```

To override a flag in CftLib tests only, set the **system** property for that task type, for example:
```
  cftlibTest {
    ...

    // Override feature flags for tests
    systemProperty 'feature.sdp-export-enabled', 'true'

  }
```

## License

This project is licensed under the MIT License - see the [LICENSE](LICENSE) file for details
