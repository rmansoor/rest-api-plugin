# rest-api-plugin: REST API Input step for PDI

A **REST API Input** step (Input category) that reads records from JSON REST APIs with the features SaaS
ingestion needs and PDI's REST Client lacks: automatic **pagination**, **OAuth2 client credentials**, API keys,
**retries with rate-limit handling**, and JSON-path field mapping. Uses Java's built-in HTTP client and the
Jackson library every PDI already ships; the plugin is a single jar.

## Install

```bash
mvn package
unzip target/rest-api-plugin-*.zip -d <pdi>/data-integration/plugins/
```

Tested with PDI CE 10.1; compiles against PDI 9.4-based builds (Java 11, Jackson 2.9+).

## Settings

**General** — URL, GET or POST (with body), path to the record array in each response (`data`, `data.items`,
`$.results`; empty = the response itself), timeouts, retries, optional raw-JSON and page-number output fields.

**Authentication** — none, basic, bearer token, API key header, or **OAuth2 client credentials**: the token is
fetched from the token URL, cached until shortly before it expires, and refreshed once automatically if the API
answers 401. Passwords, tokens, API keys and client secrets are stored with PDI's password encoding (obfuscation,
not encryption) or — better — taken from variables. Query strings are never written to logs, and the client secret
never appears in error messages.

**Pagination**

| Mode | Requests | Stops when |
|---|---|---|
| `PAGE_NUMBER` | `?page=1,2,3…` (+ optional page size parameter) | a page is empty or shorter than the page size |
| `OFFSET` | `?offset=0,100,200…` advancing by records received | same |
| `CURSOR` | `?cursor=<value read from the response at a path>` | no next cursor |
| `NEXT_URL` | follows a URL found in the response (relative URLs resolved) | no next URL |
| `LINK_HEADER` | follows `Link: <…>; rel="next"` (GitHub style) | no next link |

All modes also stop at an optional maximum page count, and can wait between requests.

**Resilience** — HTTP 429 and 5xx responses and network errors are retried (default 3 times) with exponential
backoff, honouring `Retry-After`. Other errors stop the step with the HTTP status and the server's message.

**Headers and parameters** — extra request headers and query parameters (variables allowed).

**Fields** — name, JSON path within each record (`id`, `customer.address.city`, `tags[0]`), PDI type and format.
Numbers and booleans convert directly (decimals keep their exact value and scale); other values go through PDI's
conversion with the field's format (for example dates); objects and arrays become JSON text.

Metadata injection is supported for every setting and for the headers, parameters and fields tables.

## Sample

`samples/load-products-from-rest-api.ktr` reads all products from the public test API `https://dummyjson.com`
with offset pagination and writes `samples/output/products.csv` (194 products across 4 pages).

## Tests

`mvn package` runs the engine against a local mock API (`src/test/.../MockApi.java`) covering every pagination
mode, OAuth2 token caching and refresh on 401, bad credentials, 429/503 retries and error reporting. The mock can
also be started on its own for manual testing: `java -cp target/test-classes com.crosswalkdata.di.trans.steps.restapi.MockApi 18765`.

## Not yet supported

Driving requests from incoming rows (one call per input row), XML responses, OAuth2 authorization-code flows.

## Plugin package (.hpk)

CI also builds `rest-api-plugin-<version>.hpk`, the package the Helix Plugin Manager installs (`pdi-plugins install`, Tray,
the Helix server). Its manifest is [helix-plugin.json](helix-plugin.json); the build writes the version into it. The
`kettle-lines` job checks that the plugin compiles to the same classes against every Kettle line the manifest names
(9.4, 10.1, 11.1), so one package serves them all. The package is kept with the build artifacts only; it is not
published or signed yet.

<!-- CWDI-608 probe: docs-only change, do not merge -->
