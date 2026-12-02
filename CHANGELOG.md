# Change log

## 1.2.0 (2026-12-01)

Requires rulii 2.3.0 and rulii-spring 2.3.0; the Beans section needs rulii-bean-validation 1.1.0.

- **Built against rulii 2.3.0 and rulii-spring 2.3.0.** In rulii-spring 2.3.0 Bean Validation on
  rulii is opt-in: rulii-bean-validation no longer comes with it. The starter declares the
  library as an optional dependency, so the Beans section (`rulii.explorer.beans.enabled=true`)
  needs `org.rulii:rulii-bean-validation` in the application, which is also what makes rulii the
  application's `Validator`. Without it the section stays off, as it does with
  `rulii.validation.enabled=false`. The descriptor now carries the rulii version
  (`ruliiVersion`), which read "unknown" on rulii 2.2.0.

- **Fixed: an application on WebFlux without Spring MVC did not start** when the explorer's page
  was on (`rulii.explorer.ui.enabled`, the default). The WebFlux configuration read a constant
  kept in the Spring MVC one, which cannot be loaded without Spring MVC, and start-up ended in
  `NoClassDefFoundError: org/springframework/web/servlet/config/annotation/WebMvcConfigurer`.
  In 1.0.0 and 1.1.0, `rulii.explorer.ui.enabled=false` avoids it (the descriptor endpoint
  works; the page is not served). The starter's tests now also run once with each web stack
  taken off the classpath.
- **Fixed: a warning at start-up in an application with one web stack**, "Failed to introspect
  meta-annotation @Import on class ...RuliiExplorerAutoConfiguration: TypeNotPresentException".
  It was harmless. The auto-configuration imported the Spring MVC and the WebFlux page
  configurations by class, and one of the two cannot be loaded when its web stack is absent.
  `UiMvcConfiguration` and `UiWebFluxConfiguration` are now auto-configurations of their own,
  applied after `RuliiExplorerAutoConfiguration`; when the page is served has not changed.
- **Demo: validating an `Order` no longer fails.** `ConsistentDatesRule` asked for a `clock`
  binding that exists only in the order flow, so under `@Validate` its `Clock` was null. It now
  takes the clock from the `RuleContext`, which rulii-spring fills with the application's
  `Clock` bean, and a test validates an order through the application's `Validator`.

## 1.1.0 (2026-11-01)

Requires rulii 2.2.0 and rulii-spring 2.2.0; the Beans section needs rulii-bean-validation 1.0.0.

- **Beans** (opt-in, `rulii.explorer.beans.enabled=true`): the classes validated with
  rulii-bean-validation, in a section of their own. The descriptor (version 1.1, same schema)
  gains a `beans` array: each bean's properties, methods and constructors with their constraints,
  `@Expr` expressions, `@Validate` targets, `@Bind` names, container elements and cascades, the
  rule the library built for each constraint, the flow it runs, and sources. Beans are found by a
  byte-code scan of the auto-configuration packages (or `rulii.explorer.beans.packages`), from
  `rulii.explorer.beans.classes`, and from what the validator has validated
  (`rulii.explorer.beans.include-validated`). New checks: `BEAN_NOT_MATERIALIZED`, a `@Validate`
  name that is not registered (`UNRESOLVED_TARGET`), and a configured class that declares nothing
  (`UNDESCRIBABLE`, warning). The UI adds the Rules / Beans switch, a Beans overview with a
  validation map, a bean page where each constraint opens its rule, the Beans graph, search over
  beans, and the bean problems; the Rules section is unchanged by them. A rule page names the
  beans that `@Validate` it.
- **Result types**: rulii 2.2's formal result type on rule sets and flows. `ruleSet` gains
  `resultType` and `resultTypeOrigin`, `ruleFlow` gains `resultTypeOrigin` (`declared`,
  `derived`, `default`, `unknown` or `none`); a flow's `resultType` is now absent when the type
  is not known, where 1.0 wrote `java.lang.Object`. The UI shows what a rule set or flow returns
  and where the type came from on its page, in the hover card and the graph panel, and a flow
  step that keeps a result under a name shows the result's type. The flow page header now lists
  the flow's inputs with their types, as the rule set page does, so the flowchart view no longer
  shows parameter names only.
- **Resizable sidebar**: drag the sidebar's right edge to make it wider when a deep category tree
  needs the room; the width is remembered in the browser.

## 1.0.0 (2026-10-04)

The first release. Requires rulii 2.1.0, rulii-spring 2.1.0 and Spring Boot 4.1 on Java 17.

- **Descriptor**: one JSON document describing every rule, rule set and rule flow of a running
  application, served read-only by the `rulii` Actuator endpoint (`GET /actuator/rulii`, opt-in
  through `management.endpoints.web.exposure.include`). Versioned (`descriptorVersion` 1.0) with a
  JSON Schema, stable ordering, and no secrets by default: configuration placeholders are shown
  as written; compiled code is described by its signature only.
- **Placeholder values** (opt-in): `rulii.explorer.placeholders.show-values=always` adds to each
  `${key:default}` placeholder the value the script compiled with, taken from the compiled text
  rulii keeps rather than looked up again. Keys matching `*password*`, `*secret*`, `*token*`,
  `*credential*` or `*private*` stay hidden (`exclude` replaces the list, `additional-exclude`
  adds to it), and so does anything the application's Actuator `SanitizingFunction` beans would
  mask. The UI shows `key = value` chips, a `→ value` annotation in the raw view, and a lock on
  hidden keys.
- **Plain English**: SpEL, JavaScript and Java conditions and actions are translated into
  sentences, with bindings and placeholders as chips; the raw expression is one click away.
- **Problems**: unresolved targets, lookups that use a rule's name instead of its registry name,
  duplicate names, unused rules, missing descriptions, and artifacts that could not be described.
- **Explorer UI** at `/rulii`: overview with an application map, pages for rules,
  validators, compiled rules, rule sets, rule flows (flowchart and outline), bindings, packages
  and problems; search with a command palette (Ctrl/⌘ K); light and dark themes; every screen has
  an address.
  `?` opens a help sheet with the keyboard, the addresses and the flowchart legend; GUIDE.md is
  the full guide, with a reference for every problem code.
- **JavaScript and Java rules** read in plain English too: the explorer parses the JavaScript
  (GraalJS) and Java (Janino) that rule scripts use (expressions, assignments, `let` or typed
  locals, `if`, `return`, casts) with its own parser and phrases it through the same phrase book
  as SpEL, so `ctx.order.total >= ${order.minTotal:100}` and `ctx.order.getTotal()` read exactly
  like their SpEL twin; statements read one after another, getters are the property, setters
  such as `ctx.customer.setTier('GOLD')` are writes, `Math` and number conversions have phrases,
  and functions, lambdas, `new`, static calls, regular expressions and object literals are shown
  as written with their arguments translated. The language is named everywhere a rule is shown:
  the kind caption (`XML · JavaScript`), a tag beside the Plain / Raw toggle, and a small `js` or
  `java` mark in the sidebar and the search for rules that are not SpEL. The demo has a loyalty rule set, a flow and a Java-built
  rule in JavaScript (GraalJS), in `rules/pricing/loyalty.xml` and `LoyaltyConfig`, and a
  fulfilment rule set plus a Java-built rule in Java (Janino), in `rules/order/fulfilment.xml`
  and `FulfilmentConfig`.
- **Graphs**: the dependency graph focused on one artifact or for the whole application grouped by
  package, and a flowchart per rule flow with decisions, loops, scopes, an async lane and exception
  handlers; selection is shared with the outline.
- **Categories and tags**: rulii 2.1's `@Category` / `@Tags`, the builders' `category()` /
  `tags()` and the XML `category` / `tags` attributes (with a file-level `<r:defaults>`) reach
  the descriptor as `category` and `tags` on every artifact.
  When an application uses them the sidebar is the category tree, the overview and the
  whole-application graph group by category, every category has a page (`#/category/{path}`),
  breadcrumbs show the category instead of the package, tags are chips that search, and the
  search takes `tag:` and `in:` filters. A rule in exactly one categorised rule set inherits
  its category, marked *via* the set. Artifacts left without one are reported as
  `UNCATEGORISED` (info), only once categories are in use. Without categories the sidebar
  groups rules by the rule set that runs them; packages leave the sidebar either way and stay
  on the Source card, the package page and the overview.
- **Other descriptors**: the UI is not tied to the application serving it. The chip next to the
  application name opens another application's `/actuator/rulii` or a descriptor saved as JSON by
  address (`/rulii?descriptor=…#/`, so the link can be shared), or a file from the user's machine,
  chosen or dropped onto the page. The browser does the reading, with no credentials across
  origins, so the other application allows it with `management.endpoints.web.cors.allowed-origins`;
  the failure screens explain CORS, mixed content and protected endpoints.
  `rulii.explorer.ui.external-sources=false` turns the feature off.
- **Spring Boot**: auto-configuration for Spring MVC and WebFlux, context and base paths, a separate
  management port (the UI follows the endpoint), `rulii.explorer.*` properties, and
  `RuliiDescriptors.write` for a build-time descriptor in CI. Off by default:
  `rulii.explorer.enabled=true` turns it on, so a production deployment never shows its rules
  unless someone chose to.
- **Quality**: golden descriptors and expression corpus, a Boot integration matrix, in-browser unit
  tests, screenshots of every screen and state, axe-core accessibility checks, and a scale test with
  a thousand generated artifacts.

