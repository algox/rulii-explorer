import {html, nothing} from 'lit';
import {compositeParts, isCompiled, plainText, shortType} from '../descriptor/format.js';
import {icon} from './icons.js';

/**
 * Expression rendering (SOLUTION §9.4, FR-14, FR-17): plain English from the descriptor's tokens,
 * or the raw text with syntax colouring. Nothing here interprets an expression; it only shows
 * what the descriptor carries.
 *
 */

/** The tokens of an analysed expression as inline chips and words. */
export function plainTokens(expression, options = {}) {
    if (!expression) return nothing;
    if (isCompiled(expression)) return html`<span class="rx-plain rx-muted">${signatureText(expression)}</span>`;
    if (expression.kind === 'composite') {
        return html`<span class="rx-plain">${combined(compositeParts(expression), p => html`<span class="rx-op">${p}</span>`, o => plainTokens(o, options))}</span>`;
    }
    const plain = expression.plain;
    if (!plain || !plain.tokens || !plain.tokens.length) {
        return html`<span class="rx-plain"><span class="rx-raw">${expression.text}</span></span>`;
    }
    const parts = [];
    plain.tokens.forEach((t, i) => {
        if (i) parts.push(' ');
        parts.push(token(t, options, expression));
    });
    return html`<span class="rx-plain">${parts}</span>${plain.complete === false ? html`<span class="rx-plain-partial">Partly translated; the raw view has the whole expression.</span>` : nothing}`;
}

/** The parts of a combination, each drawn, with a space between them but none inside a bracket or after "!". */
export function combined(parts, text, expression) {
    return parts.map((p, i) => html`${i && !['(', '!'].includes(parts[i - 1]) && p !== ')' ? ' ' : ''}${typeof p === 'string' ? text(p) : expression(p)}`);
}

/**
 * Every `${key:default}` placeholder of an expression, operands included, as the descriptor
 * carries them: key and default always; `value` when the application shares the value the
 * script compiled with; `hidden` when it keeps that value back.
 */
export function placeholdersOf(expression) {
    if (!expression) return [];
    if (expression.kind === 'composite') return (expression.operands || []).flatMap(placeholdersOf);
    return expression.placeholders || [];
}

/** The descriptor's placeholder entry for a key and default, or null. */
function placeholderEntry(placeholders, key, defaultValue) {
    if (!placeholders || !placeholders.length || !key) return null;
    const def = defaultValue == null ? null : defaultValue;
    return placeholders.find(p => p.key === key && (p.defaultValue == null ? null : p.defaultValue) === def)
        || placeholders.find(p => p.key === key) || null;
}

/** The chip for a placeholder: the key, its compiled value when shared, the default when it adds something. */
function placeholderChip(key, defaultValue, entry) {
    const value = entry && entry.value != null ? entry.value : null;
    const hidden = !!(entry && entry.hidden);
    const title = value != null ? 'Configuration placeholder; the value the rule compiled with'
        : hidden ? 'Configuration placeholder; the application keeps this value hidden'
        : 'Configuration placeholder; the resolved value is never shown';
    const showDefault = defaultValue != null && (value == null || value !== defaultValue);
    return html`<span class=${'rx-ph-chip' + (value != null ? ' rx-ph-resolved' : '') + (hidden ? ' rx-ph-hidden' : '')} title=${title}><span class="rx-ph-key">${key}</span>${value != null ? html`<span class="rx-ph-value">= ${value}</span>` : nothing}${showDefault ? html`<span class="rx-ph-default">default ${defaultValue}</span>` : nothing}${hidden ? html`<span class="rx-ph-lock">${icon('lock', {size: 11, width: 2})}<span class="rx-sr-only">value hidden</span></span>` : nothing}</span>`;
}

function token(t, options, expression) {
    const highlight = options.highlight;
    const text = highlight ? mark(t.text, highlight) : t.text;
    switch (t.t) {
        case 'binding':
            return html`<span class="rx-chip" title=${t.path ? t.path.join('.') : t.text}>${text}</span>`;
        case 'placeholder':
            return placeholderChip(t.key || t.text, t.defaultValue, placeholderEntry(expression && expression.placeholders, t.key, t.defaultValue));
        case 'literal':
            return html`<span class="rx-lit">${text}</span>`;
        case 'raw':
            return html`<span class="rx-raw">${text}</span>`;
        case 'call':
        case 'keyword':
        case 'op':
        default:
            return html`<span class="rx-op">${text}</span>`;
    }
}

/** Wraps the parts of `text` matching any of `words` in <mark>. */
export function mark(text, words) {
    const list = (Array.isArray(words) ? words : [words]).filter(Boolean).map(w => w.toLowerCase());
    if (!list.length || !text) return text;
    const lower = text.toLowerCase();
    const ranges = [];
    for (const w of list) {
        let at = lower.indexOf(w);
        while (at >= 0) { ranges.push([at, at + w.length]); at = lower.indexOf(w, at + 1); }
    }
    if (!ranges.length) return text;
    ranges.sort((a, b) => a[0] - b[0]);
    const merged = [];
    for (const r of ranges) {
        const last = merged[merged.length - 1];
        if (last && r[0] <= last[1]) last[1] = Math.max(last[1], r[1]);
        else merged.push(r);
    }
    const out = [];
    let pos = 0;
    for (const [s, e] of merged) {
        if (s > pos) out.push(text.slice(pos, s));
        out.push(html`<mark>${text.slice(s, e)}</mark>`);
        pos = e;
    }
    if (pos < text.length) out.push(text.slice(pos));
    return out;
}

/** Wraps the character ranges in <mark>. */
export function markRanges(text, ranges) {
    if (!ranges || !ranges.length) return text;
    const out = [];
    let pos = 0;
    for (const [s, e] of ranges) {
        if (s > pos) out.push(text.slice(pos, s));
        out.push(html`<mark>${text.slice(s, e)}</mark>`);
        pos = e;
    }
    if (pos < text.length) out.push(text.slice(pos));
    return out;
}

const KEYWORDS = new Set(['and', 'or', 'not', 'null', 'true', 'false', 'matches', 'instanceof', 'between', 'new', 'eq', 'ne', 'lt', 'le', 'gt', 'ge', 'if', 'else', 'return', 'var', 'let', 'const', 'function', 'typeof', 'in', 'of']);

/**
 * Splits raw expression text into coloured spans: #variables, @beans, ${placeholders}, strings,
 * numbers, method calls, operators and keywords. Good enough for SpEL, JavaScript and Java.
 */
export function highlightCode(text, placeholders = null) {
    if (!text) return nothing;
    const out = [];
    const re = /(\$\{[^}]*\})|('(?:[^'\\]|\\.)*'|"(?:[^"\\]|\\.)*")|(#[A-Za-z_][\w]*|@[A-Za-z_][\w]*)|(\b\d+(?:\.\d+)?[LlDdFf]?\b)|(\b[A-Za-z_][\w]*)(?=\s*\()|(\b[A-Za-z_][\w]*\b)|(==|!=|<=|>=|&&|\|\||\?:|\?\.|[+\-*/%<>=!?:])|(\/\/[^\n]*|\/\*[\s\S]*?\*\/)/g;
    let pos = 0;
    let m;
    while ((m = re.exec(text)) !== null) {
        if (m.index > pos) out.push(text.slice(pos, m.index));
        const s = m[0];
        if (m[1]) out.push(placeholderCode(s, placeholders));
        else if (m[2]) out.push(html`<span class="rx-c-str">${s}</span>`);
        else if (m[3]) out.push(html`<span class="rx-c-var">${s}</span>`);
        else if (m[4]) out.push(html`<span class="rx-c-num">${s}</span>`);
        else if (m[5]) out.push(s === 'T' ? html`<span class="rx-c-kw">${s}</span>` : html`<span class="rx-c-fn">${s}</span>`);
        else if (m[6]) out.push(KEYWORDS.has(s) ? html`<span class="rx-c-kw">${s}</span>` : s);
        else if (m[7]) out.push(html`<span class="rx-c-kw">${s}</span>`);
        else if (m[8]) out.push(html`<span class="rx-c-cm">${s}</span>`);
        pos = m.index + s.length;
    }
    if (pos < text.length) out.push(text.slice(pos));
    return out;
}

const PLACEHOLDER_TEXT = /^\$\{\s*([^}:]+?)\s*(?::([^}]*))?\}$/;

/**
 * A `${key:default}` in raw code: the text as written, and after it, when the application shares
 * the value the script compiled with, a small "→ value" that is not part of the copied text.
 */
function placeholderCode(s, placeholders) {
    const m = PLACEHOLDER_TEXT.exec(s);
    const entry = m ? placeholderEntry(placeholders, m[1], m[2] == null ? null : m[2]) : null;
    if (entry && entry.value != null) {
        return html`<span class="rx-c-ph" title=${m[1] + ' = ' + entry.value}>${s}</span><span class="rx-ph-inline" title="The value the rule compiled with">→ ${entry.value}</span>`;
    }
    if (entry && entry.hidden) {
        return html`<span class="rx-c-ph" title="The application keeps this value hidden">${s}</span><span class="rx-ph-inline rx-ph-inline-hidden">→ hidden</span>`;
    }
    return html`<span class="rx-c-ph">${s}</span>`;
}

function combinedCode(expression) {
    return combined(compositeParts(expression, true), p => html`<span class="rx-c-kw">${p}</span>`,
        o => o.kind === 'composite' ? combinedCode(o) : isCompiled(o) ? signatureText(o) : highlightCode(o.text || '', o.placeholders));
}

/** A raw code block for an expression. */
export function rawCode(expression, options = {}) {
    if (!expression) return nothing;
    if (isCompiled(expression)) return signatureBox(expression);
    if (expression.kind === 'composite') {
        return html`<code class=${'rx-code' + (options.inline ? ' rx-code-inline' : '')}>${combinedCode(expression)}</code>`;
    }
    return html`<code class=${'rx-code' + (options.inline ? ' rx-code-inline' : '')}>${highlightCode(expression.text || '', expression.placeholders)}</code>`;
}

/** "boolean test(Order order, Customer customer)" with the return type coloured. */
export function signatureBox(expression) {
    const sig = expression.signature || 'compiled code';
    const space = sig.indexOf(' ');
    const ret = space > 0 ? sig.slice(0, space) : '';
    const rest = space > 0 ? sig.slice(space) : sig;
    return html`<div class="rx-signature"><code>${ret ? html`<span class="rx-ret">${ret}</span>` : nothing}${rest}</code><span class="rx-small">body not readable</span></div>`;
}

export function signatureText(expression) {
    return expression.signature || 'compiled code';
}

/** The Plain / Raw segmented control (DESIGN-SYSTEM §3). */
export function segmented(view, onChange, label = 'Expression view') {
    return html`<div class="rx-seg" role="group" aria-label=${label}>
        <button type="button" aria-pressed=${view === 'plain'} @click=${() => onChange('plain')}>Plain</button>
        <button type="button" aria-pressed=${view === 'raw'} @click=${() => onChange('raw')}>Raw</button>
    </div>`;
}

/** An expression in the current view, inline (for list rows and outline steps). */
export function inlineExpression(expression, view) {
    if (!expression) return nothing;
    if (view === 'raw' && !isCompiled(expression)) return rawCode(expression, {inline: true});
    return plainTokens(expression);
}

/** The language caption for a raw slot label, e.g. "given · el". */
export function slotCaption(slot, expression) {
    if (!expression) return slot;
    if (isCompiled(expression)) return slot + ' · compiled';
    return expression.language ? slot + ' · ' + expression.language : slot;
}

export {plainText, shortType};
