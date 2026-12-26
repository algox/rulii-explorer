/**
 * Labels and small formatting helpers shared by every view. Pure functions of descriptor data.
 *
 */

export const TYPE_ORDER = ['ruleflow', 'ruleset', 'decisiontable', 'rule'];

/** A count per artifact type, all zero. */
export function zeroCounts() {
    return {rule: 0, ruleset: 0, decisiontable: 0, ruleflow: 0, total: 0};
}

const TYPE_LABELS = {
    rule: {one: 'Rule', many: 'Rules', group: 'Rules'},
    ruleset: {one: 'Rule set', many: 'Rule sets', group: 'Rule sets'},
    decisiontable: {one: 'Decision table', many: 'Decision tables', group: 'Decision tables'},
    ruleflow: {one: 'Rule flow', many: 'Rule flows', group: 'Rule flows'},
    binding: {one: 'Binding', many: 'Bindings', group: 'Bindings'},
    bean: {one: 'Bean', many: 'Beans', group: 'Beans'}
};

const BEAN_KINDS = {class: 'class', record: 'record', interface: 'interface', 'abstract-class': 'abstract class'};
const DISCOVERY = {scan: 'found by scan', configured: 'configured', validated: 'validated by the application', cascade: 'reached by cascade'};

/** "class · found by scan", "record · reached by cascade" (descriptor 1.1). */
export function beanKindLabel(bean) {
    return (BEAN_KINDS[bean.kind] || bean.kind) + ' · ' + (DISCOVERY[bean.discovery] || bean.discovery);
}

/** "found by scan", "reached by cascade" ... */
export function discoveryLabel(discovery) {
    return DISCOVERY[discovery] || discovery;
}

/**
 * Every expression a bean carries (descriptor 1.1), with the member it sits on: the `@Expr`
 * conditions and the `@Bind` expressions of the bean, its properties and its executables.
 */
export function beanExpressionsOf(bean) {
    const out = [];
    const add = (label, expression) => { if (expression) out.push({label, expression}); };
    const slot = (holder, where) => {
        for (const e of holder.expressions || []) add(where + ' · @Expr', e.expression);
        for (const b of holder.binds || []) add(where + ' · @Bind ' + b.name, b.expression);
    };
    slot(bean, bean.name);
    for (const p of bean.properties || []) slot(p, p.name);
    for (const e of bean.executables || []) {
        slot(e, e.name + '()');
        if (e.crossParameter) slot(e.crossParameter, e.name + '()');
        if (e.returnValue) slot(e.returnValue, e.name + '() result');
    }
    return out;
}

export function typeLabel(type, plural = false) {
    const t = TYPE_LABELS[type] || TYPE_LABELS.rule;
    return plural ? t.many : t.one;
}

const FORMAT_LABELS = {xml: 'XML', yaml: 'YAML', json: 'JSON'};

/** The rule file format of an artifact, "xml", "yaml" or "json"; null when declared in Java. Descriptors before 1.2 know XML only. */
export function fileFormat(artifact) {
    if (!artifact) return null;
    return artifact.format || (artifact.kind === 'xml' || artifact.kind === 'xml-script' || artifact.source && artifact.source.type === 'xml' ? 'xml' : null);
}

export function formatLabel(format) {
    return FORMAT_LABELS[format] || FORMAT_LABELS.xml;
}

/** The formats of several artifacts, for a folder: "YAML", or "XML, YAML" when mixed. */
export function formatsLabel(artifacts) {
    const formats = new Set(artifacts.map(fileFormat).filter(Boolean));
    return Object.keys(FORMAT_LABELS).filter(f => formats.has(f)).map(formatLabel).join(', ') || FORMAT_LABELS.xml;
}

/**
 * The kind caption under a title: "XML · SpEL", "YAML · JavaScript", "Validator · r:email",
 * "@Rule class", "Java builder · Java", "Java builder · lambda". A script rule names its language;
 * "script" only when the descriptor does not say.
 */
export function kindLabel(artifact) {
    const kind = artifact.kind;
    if (artifact.type === 'rule') {
        const lang = scriptLanguage(artifact);
        switch (kind) {
            case 'xml-script': return formatLabel(fileFormat(artifact)) + ' · ' + (lang ? lang.name : 'script');
            case 'predefined-validator': return 'Validator · r:' + (artifact.validation && artifact.validation.validator || 'validator');
            case 'rule-class': return '@Rule class';
            case 'java-builder': return 'Java builder' + (hasScript(artifact) ? ' · ' + (lang ? lang.name : 'script') : hasCompiled(artifact) ? ' · lambda' : '');
            default: return 'Unknown';
        }
    }
    const base = kind === 'xml' ? formatLabel(fileFormat(artifact)) : kind === 'java-builder' ? 'Java builder' : kind === 'unknown' ? 'Unknown' : kind;
    if (artifact.type === 'ruleset' && artifact.ruleSet && artifact.ruleSet.validating) return base + ' · validating';
    return base;
}

/** Short kind for list rows: "XML · SpEL", "Validator · r:email", "@Rule class", "Java builder". */
export function kindShort(artifact) {
    const label = kindLabel(artifact);
    return label.replace(/ · (lambda|validating)$/, '');
}

export function isCompiled(expression) {
    return !!expression && expression.kind === 'compiled';
}

/** Whether nothing of it can be read: compiled code, or a combination of nothing else. */
export function isOpaque(expression) {
    return isCompiled(expression) || (!!expression && expression.kind === 'composite' && (expression.operands || []).every(isOpaque));
}

const COMBINED = {'&&': 'and', '||': 'or', '^': 'or', andThen: 'then', andBefore: 'then', compose: 'then'};

/**
 * A combination (`a.and(b)`, `a.not()`) as the texts and expressions it reads as, in order: in words, or with the
 * operators as written. In brackets: a combination inside another, a script with an "and" or "or" of its own, and
 * what a "not" turns round.
 */
export function compositeParts(expression, raw = false) {
    const operands = expression.operands || [];
    const operator = expression.operator || '&&';
    const not = operator === '!';
    const several = o => o.kind === 'composite' ? (o.operands || []).length > 1 : isScript(o) && (not || /&&|\|\||[?^]|\b(and|or)\b/i.test(o.text));
    const grouped = operands.map(o => several(o) ? ['(', o, ')'] : [o]);
    if (not) return [raw ? '!' : 'not', ...grouped.flat()];
    const parts = grouped.flatMap((g, i) => i ? [raw ? operator : COMBINED[operator] || operator, ...g] : g);
    return operator === '^' && !raw ? [...parts, 'but not both'] : parts;
}

export function isScript(expression) {
    return !!expression && expression.kind === 'script';
}

/** Every expression an artifact carries, with the slot it sits in. */
export function expressionsOf(artifact) {
    const out = [];
    const add = (slot, label, expression) => { if (expression) out.push({slot, label, expression}); };
    if (artifact.rule) {
        add('preCondition', 'Runs only if', artifact.rule.preCondition);
        add('given', 'Condition', artifact.rule.given);
        (artifact.rule.then || []).forEach((e, i) => add('then', artifact.rule.then.length > 1 ? 'Action ' + (i + 1) : 'Action', e));
        add('otherwise', 'Otherwise', artifact.rule.otherwise);
    }
    if (artifact.validation && artifact.validation.valueSource && artifact.validation.valueSource.expression) {
        add('value', 'Value', artifact.validation.valueSource.expression);
    }
    if (artifact.ruleSet) {
        const s = artifact.ruleSet;
        add('preCondition', 'Runs only if', s.preCondition);
        add('initializer', 'Initializer', s.initializer);
        add('stopCondition', 'Stops when', s.stopCondition);
        add('finalizer', 'Finalizer', s.finalizer);
        add('resultExtractor', 'Result', s.resultExtractor);
        add('errorHandler', 'On error', s.errorHandler);
        if (s.decisionTable) {
            const t = s.decisionTable;
            for (const c of t.inputs) add('input', columnLabel(c.name), c.expression);
            for (const r of t.rows) for (const c of [...r.inputs, ...r.outputs]) add('cell', 'Row ' + r.number, c.expression);
            for (const c of t.outputs) if (c.defaultCell) add('cell', 'Otherwise', c.defaultCell.expression);
        }
    }
    if (artifact.ruleFlow) {
        const f = artifact.ruleFlow;
        walkCommands(f.commands, (command, path, number) => {
            const label = 'Step ' + number;
            add('command', label + ' · ' + command.type, command.expression || command.condition || command.source);
            if (command.bind && command.bind.names) {
                for (const n of command.bind.names) if (n.expression) add('command', label + ' · bind', n.expression);
            }
        });
        if (f.globalHandler) walkCommands(f.globalHandler.body, (c, path, number) => add('handler', 'Error handler', c.expression || c.condition || c.source));
        add('finalizer', 'Finalizer', f.finalizer);
        add('returning', 'Returns', f.returning);
    }
    return out;
}

/** A decision table column as a reader says it: "customerTier" is "customer tier". */
export function columnLabel(name) {
    return identifierWords(name).join(' ') || name;
}

const TYPE_WORDS = {
    String: 'text', Character: 'text', char: 'text', Boolean: 'yes or no', boolean: 'yes or no',
    Integer: 'whole number', int: 'whole number', Long: 'whole number', long: 'whole number', Short: 'whole number', short: 'whole number', Byte: 'whole number', byte: 'whole number', BigInteger: 'whole number',
    BigDecimal: 'number', Double: 'number', double: 'number', Float: 'number', float: 'number', Number: 'number',
    LocalDate: 'date', Date: 'date', LocalDateTime: 'date and time', Instant: 'date and time', ZonedDateTime: 'date and time', OffsetDateTime: 'date and time', LocalTime: 'time', Duration: 'length of time'
};

/** A Java type as a reader says it: "java.math.BigDecimal" is "number"; a type of the application's own keeps its short name. */
export function typeWords(type) {
    const name = String(type || '').split('.').pop();
    return TYPE_WORDS[name] || name;
}

export function hasScript(artifact) {
    return expressionsOf(artifact).some(e => isScript(e.expression));
}

/** Whether the application has decision tables; without any, nothing on the page offers them. */
export function hasTables(descriptor) {
    return descriptor.artifacts.some(a => a.type === 'decisiontable');
}

export function hasCompiled(artifact) {
    return expressionsOf(artifact).some(e => isCompiled(e.expression));
}

/**
 * Walks a flow's commands depth first, calling `visit(command, path, number, parent)` with the
 * descriptor path ("commands[1].body[0]") and the outline number ("2.1").
 */
export function walkCommands(commands, visit, prefix = 'commands', numberPrefix = '', parent = null, offset = 0) {
    (commands || []).forEach((command, i) => {
        const path = prefix + '[' + i + ']';
        const number = numberPrefix + (offset + i + 1);
        visit(command, path, number, parent);
        let k = 0;
        for (const {slot, commands: list, branch} of commandChildren(command)) {
            walkCommands(list, visit, path + '.' + slot, number + '.', {command, path, branch}, k);
            k += list.length;
        }
    });
}

/** The child command lists of a command, in display order, with the branch label shown before each. */
export function commandChildren(command) {
    const out = [];
    if (command.then && command.then.length) out.push({slot: 'then', commands: command.then, branch: 'then'});
    if (command.otherwise && command.otherwise.length) out.push({slot: 'otherwise', commands: command.otherwise, branch: 'otherwise'});
    if (command.body && command.body.length) out.push({slot: 'body', commands: command.body, branch: null});
    if (command.handler && command.handler.body && command.handler.body.length) out.push({slot: 'handler.body', commands: command.handler.body, branch: 'on ' + shortType(command.handler.exceptionType || 'Exception')});
    if (command.thenRun && command.thenRun.body && command.thenRun.body.length) out.push({slot: 'thenRun.body', commands: command.thenRun.body, branch: 'then'});
    return out;
}

/** "com.acme.order.model.Order" → "Order"; "java.time.Clock$SystemClock" → "Clock.SystemClock". */
export function shortType(fqcn) {
    if (!fqcn) return '';
    const generic = fqcn.indexOf('<');
    const head = generic >= 0 ? fqcn.slice(0, generic) : fqcn;
    const tail = generic >= 0 ? fqcn.slice(generic).replace(/[\w.]+\./g, '') : '';
    const simple = head.slice(head.lastIndexOf('.') + 1).replace(/\$/g, '.');
    return simple + tail;
}

/** How a result type was decided, as the UI words it: "declared", "derived" or "by default". */
export function originWords(origin) {
    return {declared: 'declared', derived: 'derived', default: 'by default'}[origin] || '';
}

/**
 * The result of a rule set or rule flow: {type: 'Boolean', full: 'java.lang.Boolean', origin: 'declared'},
 * {type: null, full: null, origin: 'unknown'} for a script or generic lambda, or null when the flow returns its
 * context or the descriptor says nothing (a 1.0 descriptor; its `java.lang.Object` stood for unknown).
 */
export function resultOf(artifact) {
    const d = artifact && (artifact.ruleSet || artifact.ruleFlow);
    if (!d || d.resultTypeOrigin === 'none') return null;
    if (d.resultType && (d.resultTypeOrigin || d.resultType !== 'java.lang.Object')) return {type: shortType(d.resultType), full: d.resultType, origin: d.resultTypeOrigin || null};
    if (d.resultTypeOrigin === 'unknown' || d.resultType) return {type: null, full: null, origin: 'unknown'};
    return null;
}

/** "flow result" → "flow result · Boolean · declared", "flow result · unknown type", or the base alone when nothing is known. */
export function resultCaption(base, artifact) {
    const r = resultOf(artifact);
    if (!r) return base;
    const sep = base ? ' · ' : '';
    if (!r.type) return base + sep + 'unknown type';
    const words = originWords(r.origin);
    return base + sep + r.type + (words ? ' · ' + words : '');
}

/** "classpath:rules/order/validation.xml" line 34 → "rules/order/validation.xml:34". */
export function sourceText(source) {
    if (!source) return null;
    let text;
    if (source.resource) text = source.resource.replace(/^classpath\*?:/, '').replace(/^file:/, '');
    else if (source.className) text = source.className;
    else return null;
    if (source.line != null) text += ':' + source.line;
    return text;
}

const LANGUAGES = {
    el: ['SpEL', 'SpEL'],
    spel: ['SpEL', 'SpEL'],
    js: ['JavaScript', 'JavaScript (GraalJS)'],
    javascript: ['JavaScript', 'JavaScript (GraalJS)'],
    java: ['Java', 'Java (Janino)']
};

/** "SpEL", "JavaScript", "Java"; with `long`, the engine too: "Java (Janino)". Unknown codes are shown as written. */
export function languageName(code, long = false) {
    const names = LANGUAGES[code];
    return names ? names[long ? 1 : 0] : code;
}

/**
 * The language of an artifact's script expressions: `{code, name, long, codes}`, or null without
 * any. When the expressions disagree (rulii allows a language per expression) the code and name
 * are `mixed` and `long` lists them, so the caption never names just the first one.
 */
export function scriptLanguage(artifact) {
    const codes = [...new Set(expressionsOf(artifact).filter(e => isScript(e.expression)).map(e => e.expression.language || 'el'))];
    if (!codes.length) return null;
    if (codes.length > 1) return {code: 'mixed', name: 'mixed', long: codes.map(c => languageName(c)).join(' and '), codes};
    return {code: codes[0], name: languageName(codes[0]), long: languageName(codes[0], true), codes};
}

/** The plain-English text of an expression, for list rows and search. */
export function plainText(expression) {
    if (!expression) return '';
    if (expression.plain && expression.plain.tokens && expression.plain.tokens.length) {
        return expression.plain.tokens.map(t => tokenText(t, expression.placeholders)).join(' ').replace(/\s+([,.)])/g, '$1');
    }
    if (expression.kind === 'compiled') return expression.signature || 'compiled code';
    if (expression.kind === 'composite') return joinParts(compositeParts(expression).map(p => typeof p === 'string' ? p : plainText(p)));
    return expression.text || '';
}

/** Texts with a space between them, but none inside a bracket or after "!". */
export function joinParts(texts) {
    return texts.join(' ').replace(/([(!]) /g, '$1').replace(/ \)/g, ')');
}

/**
 * A token as sentence text. A placeholder reads as the value its script compiled with when the
 * application shares it ("120 (order.minTotal)"); otherwise as the key and default, as written.
 */
function tokenText(t, placeholders) {
    if (t.t !== 'placeholder' || !placeholders || !placeholders.length) return t.text;
    const def = t.defaultValue == null ? null : t.defaultValue;
    const entry = placeholders.find(p => p.key === t.key && (p.defaultValue == null ? null : p.defaultValue) === def)
        || placeholders.find(p => p.key === t.key);
    return entry && entry.value != null ? entry.value + ' (' + t.key + ')' : t.text;
}

const WORDS = ['zero', 'one', 'two', 'three', 'four', 'five', 'six', 'seven', 'eight', 'nine', 'ten', 'eleven', 'twelve'];

export function numberWord(n, capitalise = false) {
    const word = n >= 0 && n < WORDS.length ? WORDS[n] : String(n);
    return capitalise ? word.charAt(0).toUpperCase() + word.slice(1) : word;
}

export function plural(n, one, many = one + 's') {
    return n + ' ' + (n === 1 ? one : many);
}

/** Joins words the way a sentence does: "a", "a and b", "a, b and c". */
export function joinWords(items, conjunction = 'and') {
    const list = items.filter(Boolean);
    if (list.length <= 1) return list.join('');
    if (list.length === 2) return list[0] + ' ' + conjunction + ' ' + list[1];
    return list.slice(0, -1).join(', ') + ' ' + conjunction + ' ' + list[list.length - 1];
}

/** ISO-8601 duration → "5 s", "2 min", "1.5 s". */
export function durationText(iso) {
    if (!iso) return null;
    const m = /^PT(?:(\d+(?:\.\d+)?)H)?(?:(\d+(?:\.\d+)?)M)?(?:(\d+(?:\.\d+)?)S)?$/i.exec(iso);
    if (!m) return iso;
    const parts = [];
    if (m[1]) parts.push(Number(m[1]) + ' h');
    if (m[2]) parts.push(Number(m[2]) + ' min');
    if (m[3]) parts.push(Number(m[3]) + ' s');
    return parts.join(' ') || iso;
}

/** Splits a camelCase or snake_case identifier into lowercase words. */
export function identifierWords(name) {
    return String(name || '')
        .replace(/([a-z0-9])([A-Z])/g, '$1 $2')
        .replace(/([A-Z]+)([A-Z][a-z])/g, '$1 $2')
        .replace(/[_\-./]+/g, ' ')
        .toLowerCase()
        .split(/\s+/)
        .filter(Boolean);
}

/** Case-insensitive natural order: "commands[2]" before "commands[11]". */
export function compareNatural(a, b) {
    return String(a).localeCompare(String(b), 'en', {numeric: true, sensitivity: 'base'});
}

export const SEVERITY_ORDER = {error: 0, warning: 1, info: 2};

export function severityLabel(severity) {
    return severity === 'error' ? 'Error' : severity === 'warning' ? 'Warning' : 'Info';
}

/** The target of a run-like command, as text: the artifact name, or the looked-up name/class. */
export function targetName(target, index) {
    if (!target) return '';
    if (target.kind === 'instance' && target.id) {
        const a = index && index.byId.get(target.id);
        return a ? a.name : target.id;
    }
    if (target.kind === 'by-class') return shortType(target.className);
    return target.name || target.id || '';
}
