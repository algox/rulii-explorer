# rulii explorer

[![License](https://img.shields.io/badge/license-Apache%202.0-orange.svg)](https://opensource.org/licenses/Apache-2.0)
[![Maven Central Version](https://img.shields.io/maven-central/v/org.rulii/rulii-explorer-spring-boot-starter)](https://central.sonatype.com/artifact/org.rulii/rulii-explorer-spring-boot-starter)
[![Javadoc](https://javadoc.io/badge2/org.rulii/rulii-explorer-spring-boot-starter/javadoc.svg)](https://javadoc.io/doc/org.rulii/rulii-explorer-spring-boot-starter/latest)
![Build](https://github.com/algox/rulii-explorer/actions/workflows/maven.yml/badge.svg)
[![codecov](https://codecov.io/gh/algox/rulii-explorer/branch/develop/graph/badge.svg)](https://codecov.io/gh/algox/rulii-explorer)

Browse, search and visualise the rules, rule sets, decision tables and rule flows of a running
[rulii](https://www.rulii.org) application. The explorer reads the live rule registry, describes
every artifact in plain English, draws the dependencies and the flowcharts, and points out what
is likely to fail. It is read-only, built for developers and for the people who own the rules.

## What's new in 1.3.0

- **Decision tables have a page of their own**: the table with its cells in plain words or as written, and
  a row that opens to say itself in a sentence.
- **No Spring Boot needed**: route to an `ExplorerHandler` from any web server, start it on a port of its
  own while you develop, or export it to a folder. See [Without Spring Boot](#without-spring-boot).
- **Fixed: a negated Java condition read as its opposite.** `isLarge.not()` now says "not (...)", and
  conditions combined in Java read "and", "or" and "but not both".
- **Rules in YAML and JSON files** are labelled as such.
- **The default of a secret is hidden too**: `${app.password:changeme}` reads `${app.password:•••}`.
- Requires rulii 2.4.0 and rulii-spring 2.4.0; the Beans section needs rulii-bean-validation 1.2.0.

## What was new in 1.2.0

- **Fixed: an application on WebFlux without Spring MVC did not start** with the explorer's page on. In
  1.0.0 and 1.1.0, `rulii.explorer.ui.enabled=false` avoids it.
- **Fixed: a warning at start-up** ("Failed to introspect meta-annotation @Import ...") in an application
  with one web stack.
- **Built against rulii 2.3.0 and rulii-spring 2.3.0.** Bean Validation on rulii is opt-in there, so the
  Beans section needs `org.rulii:rulii-bean-validation` (1.1.0) in the application; the starter no longer
  brings it through rulii-spring.

## What was new in 1.1.0

- **Beans** (opt-in): the classes validated with
  [rulii-bean-validation](https://github.com/algox/rulii-bean-validation) get a section of their own, with
  their constraints, `@Expr` expressions and `@Validate` rules, the rule the library built for each
  constraint, a validation map, a graph of the cascades, search and problem checks. Set
  `rulii.explorer.beans.enabled=true`; the descriptor becomes version 1.1 and gains a `beans` array.
- **Result types**: what a rule set or flow returns and where the type came from (declared, derived, by
  default, or unknown), on its page, in the hover card and in the graph panel; a flow step that keeps a
  result under a name shows its type, and the flow page header lists the flow's inputs and result.
- **Resizable sidebar**: drag its right edge; the width is remembered in the browser.
- Requires rulii 2.2.0 and rulii-spring 2.2.0; the Beans section needs rulii-bean-validation 1.0.0.

Full details in the [change log](CHANGELOG.md).

## Getting started

Add one dependency to a Spring Boot application that already uses rulii-spring:

```xml
<dependency>
    <groupId>org.rulii</groupId>
    <artifactId>rulii-explorer-spring-boot-starter</artifactId>
    <version>1.2.0</version>
</dependency>
```

Or import the [rulii-bom](https://github.com/algox/rulii-bom) once and leave the versions off: it pins a
matching set of rulii, rulii-spring, rulii-bean-validation and the explorer, and sits alongside the Spring
Boot BOM without overlap:

```xml
<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>org.rulii</groupId>
            <artifactId>rulii-bom</artifactId>
            <version>2.3.0</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>
```

Turn the explorer on and expose the endpoint, like any Actuator endpoint. The explorer is off by
default, so a production deployment never shows its rules unless someone chose to:

```properties
rulii.explorer.enabled=true
management.endpoints.web.exposure.include=health,rulii
```

Start the application and open `/rulii`. The same data is available as JSON at
`/actuator/rulii`. Nothing is built at startup: the descriptor is created on the first request and
cached until the context refreshes.

To see it first, run the demo in this repository and open http://localhost:8080/rulii:

```bash
mvn install
mvn -pl rulii-explorer-demo spring-boot:run
```

## What you get

- **Overview**: counts, an application map of which flows run which rule sets and rules, the
  problems, and the packages.
- **One page per artifact**: what a rule checks in plain English (and the raw expression one click
  away), its parameters and the bindings it reads and writes, who uses it, where it is defined. Rule
  sets list their rules in order with their conditions; validators show their error code, message and
  settings; compiled rules say honestly that their logic cannot be read and show the signature.
  SpEL, JavaScript and Java (Janino) expressions all read as sentences; anything the explorer
  cannot phrase is shown as written.
- **Decision tables**: conditions on the left, results on the right, in plain words or as written, with a
  filter for long ones.
- **Rule flows** as a flowchart (decisions, loops, scopes, an async lane, exception handlers) and as
  an outline, the text equivalent. Clicking a step shows what it runs. Rule sets and flows say what
  they take and what they return, and whether the result type was declared, derived or is unknown
  (rulii 2.2); a step that keeps a result under a name shows its type.
- **Dependency graph** focused on one artifact and its neighbourhood, or the whole application
  grouped by package.
- **Bindings**: who writes a value, who reads it, which properties, and where compiled code might
  change it.
- **Problems**: a step that runs something that is not registered, a lookup that uses a rule's name
  instead of its registry name, duplicate names, unused rules, missing descriptions, and artifacts
  that could not be described. Each one says why it matters and how to fix it.
- **Search** across names, conditions, error codes and bindings: the search field or Ctrl/⌘ K.
- **Beans** (opt-in): the classes the application validates with
  [rulii-bean-validation](https://github.com/algox/rulii-bean-validation), in a section of their
  own. Each bean lists its properties, methods and constructors with their constraints, `@Expr`
  expressions and the `@Validate` rules they run; every constraint opens the rule the library
  built for it; cascades (`@Valid`) link bean to bean, and a graph shows which beans cascade into
  which and which registry rules they run. The Rules section is exactly what it was without them.
- Every screen has an address you can share. Light and dark themes follow the operating system
  unless you choose. Press `?` for the keyboard, the addresses and the flowchart legend;
  [GUIDE.md](GUIDE.md) is the full guide, with a reference for every problem the checks report.

Configuration placeholders such as `${order.minTotal:100}` are shown as written, with their default,
unless the key looks like that of a secret; then the default is hidden as well.
By default the value the application resolved is never shown. An application can opt in with
`rulii.explorer.placeholders.show-values=always`: the explorer then shows, next to each placeholder,
the value the script compiled with, read from the running application rather than looked up again.
Keys matching `*password*`, `*secret*`, `*token*`, `*credential*` or `*private*` stay hidden, as
does anything the application's own Actuator `SanitizingFunction` beans would mask; add your own
patterns with `rulii.explorer.placeholders.additional-exclude`. The explorer shows what rulii knows
for certain and does not guess.

## Categories and tags

Business readers find rules by what they are for, not by the package they were coded in. rulii
2.1 lets every rule, rule set and flow declare a **category** (one, hierarchical with `/`) and
**tags** (any number), and the explorer organises itself around them: the sidebar becomes the
category tree, the overview and the graph group by category, each category has a page, and tags
are chips that search (`tag:vip`, `in:Pricing`). Nothing is inferred; without categories the
sidebar groups rules by the rule set that runs them.

```xml
<r:defaults category="Pricing" tags="pricing"/>                       <!-- the whole file -->
<r:rule name="VipDiscountRule" tags="vip" description="…">…</r:rule>  <!-- adds a tag -->
<r:ruleflow name="nightlyRepriceFlow" category="Pricing/Catalogue">…  <!-- replaces the category -->
```

```java
@Rule("ConsistentDatesRule") @Category("Orders/Validation") @Tags({"orders", "dates"})
public class ConsistentDatesRule { … }

Rule.builder().name("FraudScoreRule", "…").category("Risk").tags("risk", "fraud")…
```

Once an application uses categories, artifacts without one are listed as `UNCATEGORISED`
(info) on the Problems page. The descriptor carries them as `category` and `tags` on each
artifact.

## Configuration

| Property | Default | Purpose |
|---|---|---|
| `rulii.explorer.enabled` | `false` | Master switch, off by default. The endpoint still needs Actuator exposure. |
| `rulii.explorer.ui.enabled` | `true` | Serve the UI. Turn it off to keep the JSON endpoint only. |
| `rulii.explorer.ui.path` | `/rulii` | Where the UI is served. |
| `rulii.explorer.ui.external-sources` | `true` | Let the UI also open another application's descriptor or a saved JSON by address (`?descriptor=`), or a file from the user's machine. The browser does the reading; nothing goes through this application. |
| `rulii.explorer.include-sources` | `true` | Include file names, line numbers and class names in the descriptor. |
| `rulii.explorer.application-name` | `spring.application.name` | The name shown in the top bar. |
| `rulii.explorer.placeholders.show-values` | `never` | `always` shows the value each `${key:default}` placeholder compiled with, next to the key and default. |
| `rulii.explorer.placeholders.exclude` | `*password*,*secret*,*token*,*credential*,*private*` | Key globs whose values stay hidden (case-insensitive, whole key). Setting it replaces the list. |
| `rulii.explorer.placeholders.additional-exclude` | | Key globs hidden on top of `exclude`, such as `pricing.vipDiscount`. |
| `rulii.explorer.beans.enabled` | `false` | Describe the beans validated with rulii-bean-validation and show the Beans section. Needs the application to validate with rulii-spring's validator: `org.rulii:rulii-bean-validation` and Boot's validation module on the classpath (`rulii.validation.enabled=false` leaves the section off). |
| `rulii.explorer.beans.packages` | the auto-configuration packages | Packages to scan for beans, sub-packages included. The scan reads class files, not classes, so nothing is loaded that is not a bean. |
| `rulii.explorer.beans.classes` | | Classes to describe whether or not the scan finds them. |
| `rulii.explorer.beans.include-validated` | `true` | Also describe the classes the validator had validated by the time the descriptor was built. |

Context paths, a custom `management.endpoints.web.base-path` and a separate `management.server.port`
are all respected; with a separate management port the UI is served there too, next to the endpoint.
Spring MVC and WebFlux are both supported.

## Without Spring Boot

`rulii-explorer-core` needs only a `RuleRegistry`, and brings the page with it:

```java
ExplorerHandler explorer = ExplorerHandler.of(registry)
        .path("/rules")
        .describe(d -> d.applicationName("shipping"))
        .build();

ExplorerResponse answer = explorer.handle(request.getPath(), request.getHeader("If-None-Match"));
```

Your server writes the answer's status, headers and body, inside your own security: the handler has no login.
`ExperimentalExplorerServer.start(explorer, 8090)` serves it on a port of its own, for development only, and
`ExplorerExport.write(explorer, folder)` writes it as files. Examples:
[explorer-servlet](https://github.com/algox/rulii-samples/tree/develop/explorer-servlet) and
[explorer-quarkus](https://github.com/algox/rulii-samples/tree/develop/explorer-quarkus).

## Security

The descriptor is protected by whatever protects your Actuator endpoints; the UI files contain no
data. With Spring Security, a typical setup lets operators in and keeps everyone else out:

```java
import org.springframework.boot.security.autoconfigure.actuate.web.servlet.EndpointRequest;

@Bean
SecurityFilterChain explorer(HttpSecurity http) throws Exception {
    http.securityMatcher(EndpointRequest.to("rulii"), PathPatternRequestMatcher.withDefaults().matcher("/rulii/**"))
        .authorizeHttpRequests(a -> a.anyRequest().hasRole("RULES"))
        .httpBasic(Customizer.withDefaults());
    return http.build();
}
```

If the descriptor answers 401 or 403, the UI explains what to do instead of showing an empty page.
The endpoint has no write operations.

## The descriptor in CI

The descriptor can be written at build time from any `@SpringBootTest` and compared between
releases, so a review sees exactly which rules changed:

```java
@SpringBootTest(properties = "rulii.explorer.enabled=true")
class DescriptorSnapshotTest {

    @Autowired ApplicationContext context;

    @Test
    void writeDescriptor() throws IOException {
        RuliiDescriptors.write(context, Path.of("target/rules.json"));
    }
}
```

The document follows `rulii-descriptor-1.schema.json`, shipped in `rulii-explorer-core`. With
`rulii.explorer.beans.enabled=true` it also carries the `beans` section (descriptor version 1.1,
same schema), so a review sees changed constraints as well as changed rules.

## Opening another application's descriptor

The UI is not tied to the application serving it. The chip next to the application name opens a
dialog that takes another descriptor:

- **Another application's endpoint**, such as `https://staging:8080/actuator/rulii`. The browser
  fetches it directly, so that application has to allow the explorer's origin:

  ```properties
  management.endpoints.web.cors.allowed-origins=https://where-this-explorer-runs
  ```

  The request carries no credentials, so a protected endpoint cannot be read this way; save its
  descriptor as a file instead (`curl -u … > rules.json`) and open the file.
- **A descriptor saved as JSON** at any address that allows cross-origin reads, for example the
  file the CI snippet above writes, published with the build.
- **A file from the user's machine**, chosen or dropped onto the page. It stays in the browser tab.

The choice is in the page address (`/rulii?descriptor=…#/`), so a link to a rule in another
application's descriptor can be shared. `rulii.explorer.ui.external-sources=false` turns the
feature off: the chip disappears and the parameter is ignored. The UI files themselves can also be
unpacked from `rulii-explorer-ui` onto any static server and opened with `?descriptor=`, with no
Spring Boot involved.

## Modules

| Module | What it is |
|---|---|
| `rulii-explorer-core` | The descriptor: model, builder, expression analysis, references and problem checks. No Spring container. |
| `rulii-explorer-ui` | The single-page app, static files with no build step. |
| `rulii-explorer-spring-boot-starter` | Auto-configuration, the Actuator endpoint and UI serving. The one dependency users add. |
| `rulii-explorer-demo` | A showcase application, with a `scale` profile that adds a thousand generated artifacts. Not published. |

## Requirements

- Java 17
- rulii and rulii-spring 2.3+ (2.2+ for explorer 1.1, 2.1+ for explorer 1.0)
- Spring Boot 4.1+
- rulii-bean-validation 1.1+ for the Beans section, added by the application; without it the section stays off

## Building and testing

```bash
mvn install                                   # everything, with tests
mvn -pl rulii-explorer-ui test                # browser tests; the first run downloads Chromium (about 150 MB)
mvn -pl rulii-explorer-demo spring-boot:run -Dspring-boot.run.profiles=scale   # the demo with 1,000 artifacts
```

The browser tests capture every screen into `rulii-explorer-ui/target/screens` and check each with
axe-core; the scale test writes its numbers to `rulii-explorer-demo/target/scale/results.md`.

## Third-party software

The UI ships Lit (BSD-3-Clause), d3 (ISC), elkjs (EPL-2.0, unmodified) and the Newsreader, Hanken
Grotesk and JetBrains Mono fonts (OFL-1.1). The full texts are in
`rulii-explorer-ui/src/main/resources/THIRD-PARTY-NOTICES.md`.

## License


Apache License 2.0. See [LICENSE](LICENSE).
