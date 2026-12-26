import {html, nothing} from 'lit';
import {RxElement} from '../../components/base.js';
import {icon} from '../../components/icons.js';
import {breadcrumb, copyLinkButton, graphButton, tagChips, typeBadge} from '../../components/common.js';
import {combined, plainTokens} from '../../components/expression.js';
import {routes} from '../../routing/router.js';
import {columnLabel, compositeParts, isOpaque, plural, shortType, sourceText, typeWords} from '../../descriptor/format.js';
import {cellText, hitPolicyText, insideText, rowSentence} from '../../descriptor/summaries.js';
import {undescribedBody} from './artifact.js';

/** Rows drawn before the reader asks for all of them. */
const FIRST_ROWS = 200;
/** A table this long gets a filter. */
const FILTER_FROM = 20;
/** A cell with more text than this wraps, and shows three lines; the opened row says all of it. */
const LONG_CELL = 48;

/**
 * The decision table page: conditions on the left, results on a tint on the right, one line per row.
 * Plain words or as written (the global Plain / Raw choice); a row opens to say itself in a sentence. `?row=3` opens
 * a row, which is how the search leads to one.
 */
class RxDecisionTable extends RxElement {

    static properties = {artifact: {attribute: false}, showAll: {state: true}, filter: {state: true}, open: {state: true}};

    constructor() {
        super();
        this.showAll = false;
        this.filter = '';
        this.open = new Set();
        this.shown = '';
        this.observer = null;
    }

    disconnectedCallback() {
        super.disconnectedCallback();
        if (this.observer) this.observer.disconnect();
        this.observer = null;
    }

    /** Another table, or another row asked for, starts afresh. */
    willUpdate() {
        const row = Number(this.state.route.query && this.state.route.query.row) || 0;
        const key = this.artifact.id + '#' + row;
        if (key === this.shown) return;
        this.shown = key;
        this.filter = '';
        this.open = new Set(row ? [row] : []);
        this.showAll = row > FIRST_ROWS;
        this.scrollTo = row;
    }

    render() {
        const {index, exprView: view} = this.state;
        const a = this.artifact;
        const t = a.ruleSet && a.ruleSet.decisionTable;
        const {file, rowsFile} = files(a);
        const category = index.categories.of.get(a.id);
        const undescribed = index.undescribed.has(a.id) || !t;
        return html`<div class="rx-dt-page">
            ${breadcrumb([{text: 'Decision tables', href: routes.overview()}, {text: a.name}])}
            <div class="rx-dt-title">
                <h1 class="rx-h1">${a.name}</h1>
                ${typeBadge('decisiontable', {undescribed})}
                <div class="rx-actions">${graphButton(a, 'Open in graph')}${copyLinkButton('Copy link to this decision table')}</div>
            </div>
            ${a.description ? html`<p class="rx-dt-desc">${a.description}</p>` : html`<p class="rx-dt-desc rx-muted">No description.</p>`}
            <div class="rx-dt-meta">
                ${file ? html`<span class="rx-dt-file">${icon('file', {size: 14})}<span>${file}${rowsFile ? html`<span class="rx-dt-rows">, rows in </span>${rowsFile}` : nothing}</span></span>` : nothing}
                ${category ? html`<a href=${routes.category(category.path)}>${category.path.split('/').join(' / ')}</a>` : nothing}
                ${tagChips(a)}
            </div>
            ${undescribed ? undescribedBody(a, index) : html`${this.table(t, view)}${this.about(a, t, index)}`}
        </div>`;
    }

    /** The rows to draw: those the filter keeps, and the first ones until all are asked for. */
    rows(t) {
        const words = this.filter.trim().toLowerCase().split(/\s+/).filter(Boolean);
        const kept = words.length ? t.rows.filter(r => { const text = rowText(r); return words.every(w => text.includes(w)); }) : t.rows;
        return {kept, drawn: this.showAll ? kept : kept.slice(0, FIRST_ROWS)};
    }

    table(t, view) {
        const {kept, drawn} = this.rows(t);
        const raw = view === 'raw';
        const {rowsFile} = files(this.artifact);
        const lines = raw && t.rows.some(r => r.line);
        const lead = 1 + (lines ? 1 : 0);
        const count = this.filter.trim() ? plural(kept.length, 'matching row') : plural(t.rows.length, 'row') + '. ' + hitPolicyText(t.hitPolicy);
        const outClass = (c, j) => 'rx-dt-o' + (j ? '' : ' rx-dt-o1') + (isNumber(c.type) ? ' rx-dt-num' : '');
        const heading = (c) => raw ? html`${c.name}<span class="rx-dt-raw">${c.binding && c.binding !== c.name ? html`${c.binding}<br>` : nothing}${c.expression ? html`${long(c.expression.text || 'compiled code', c.expression.text, true)}<br>` : nothing}<span title=${c.type}>${shortType(c.type)}</span></span>` : columnLabel(c.name);
        return html`<div class="rx-dt-bar">
                <p role="status">${count}${!raw && !this.filter.trim() && t.rows.some(r => r.inputs.some(c => c.any)) ? ' An empty cell accepts any value.' : ''}</p>
                ${t.rows.length > FILTER_FROM ? html`<label class="rx-dt-filter">${icon('search', {size: 14})}<input type="text" placeholder="Filter rows" aria-label="Filter rows" .value=${this.filter} @input=${e => { this.filter = e.target.value; }}></label>` : nothing}
                <div class="rx-seg" role="group" aria-label="How cells are shown">
                    <button type="button" aria-pressed=${!raw} @click=${() => this.store.setExprView('plain')}>Plain</button>
                    <button type="button" aria-pressed=${raw} @click=${() => this.store.setExprView('raw')}>Raw</button>
                </div>
            </div>
            <div class="rx-dt-card"><div class="rx-dt-scroll" tabindex="0" role="region" aria-label="Decision table"><table class=${'rx-dt' + (raw ? ' rx-dt-as-written' : '')}>
                <thead><tr>
                    <th class="rx-dt-n" scope="col"><span class="rx-sr-only">Row</span></th>
                    ${lines ? html`<th class="rx-dt-line" scope="col">line</th>` : nothing}
                    ${t.inputs.map(c => html`<th scope="col">${heading(c)}</th>`)}
                    ${t.outputs.map((c, j) => html`<th scope="col" class=${outClass(c, j)} style=${`right: var(--rx-dt-r${j})`}>${heading(c)}</th>`)}
                </tr></thead>
                <tbody>${drawn.map(r => this.row(t, r, {raw, lines, lead, outClass, rowsFile}))}</tbody>
                ${this.otherwise(t, raw, lead, outClass)}
            </table></div>
            ${kept.length > drawn.length ? html`<div class="rx-dt-more">Showing the first ${drawn.length}<button type="button" class="rx-btn rx-btn-secondary rx-btn-sm" @click=${() => { this.showAll = true; }}>Show all ${kept.length}</button></div>` : nothing}
            ${kept.length ? nothing : html`<div class="rx-dt-more">No row has that.</div>`}
            </div>`;
    }

    row(t, r, o) {
        const open = this.open.has(r.number);
        const toggle = () => { const next = new Set(this.open); if (!next.delete(r.number)) next.add(r.number); this.open = next; };
        const file = r.file ? sourceText({resource: r.file}) : o.rowsFile;
        const where = r.line ? 'Line ' + r.line + (file ? ' of ' + file : '') : '';
        return html`<tr class="rx-dt-row" data-row=${r.number} ?data-open=${open} @click=${(e) => { if (!String(getSelection())) toggle(); }}>
                <th class="rx-dt-n" scope="row"><button type="button" aria-expanded=${open} aria-label=${'Row ' + r.number + ' in words'} title=${where || nothing} @click=${(e) => { e.stopPropagation(); toggle(); }}>${r.number}</button></th>
                ${o.lines ? html`<td class="rx-dt-line">${r.line || ''}</td>` : nothing}
                ${r.inputs.map(c => html`<td>${shownCell(c, o.raw)}</td>`)}
                ${r.outputs.map((c, j) => html`<td class=${o.outClass(t.outputs[j], j)} style=${`right: var(--rx-dt-r${j})`}>${shownCell(c, o.raw, true)}</td>`)}
            </tr>
            ${open ? html`<tr class="rx-dt-detail"><td colspan=${o.lead + t.inputs.length}><div>
                <p class="rx-dt-words">${rowSentence(t, r).map(p => p.strong ? html`<b>${p.text}</b>` : p.text)}</p>
                ${r.description || where || r.id ? html`<p class="rx-dt-src">${r.description ? r.description + ' ' : ''}${where ? where + '.' : ''}</p>` : nothing}
            </div></td><td class="rx-dt-o" colspan=${t.outputs.length} style="right: 0"></td></tr>` : nothing}`;
    }

    /** What no matching row gives: the defaults, nothing, or an error. */
    otherwise(t, raw, lead, outClass) {
        const defaults = t.outputs.some(c => c.defaultCell);
        return html`<tfoot><tr>
            <td class="rx-dt-n"></td>${lead > 1 ? html`<td class="rx-dt-line"></td>` : nothing}
            <td colspan=${t.inputs.length}>Otherwise</td>
            ${defaults ? t.outputs.map((c, j) => html`<td class=${outClass(c, j)} style=${`right: var(--rx-dt-r${j})`}>${shownCell(c.defaultCell || {}, raw, true)}</td>`)
                : html`<td class="rx-dt-o rx-dt-o1" colspan=${t.outputs.length} style="right: 0">${t.noMatch === 'error' ? 'an error' : 'no result'}</td>`}
        </tr></tfoot>`;
    }

    about(a, t, index) {
        const refs = index.usedBy.get(a.id) || [];
        const pre = a.ruleSet.preCondition;
        return html`<div class="rx-dt-about">
            <section><h2>Used by</h2>${refs.length ? refs.map(ref => {
                const from = index.byId.get(ref.from);
                if (!from) return nothing;
                const entry = index.commandsByPath.get(from.id) && index.commandsByPath.get(from.id).get(ref.path);
                return html`<p><a href=${routes.artifact(from)} data-hover=${from.id}>${from.name}</a>${entry ? ', step ' + entry.number : ''}</p>`;
            }) : html`<p>No flow runs this table; the application runs it directly.</p>`}
            ${pre ? html`<h2 class="rx-dt-next">Runs only if</h2><p>${plainTokens(pre)}</p>` : nothing}</section>
            <section><h2>Columns</h2><dl>${[...t.inputs, ...t.outputs].map(c => html`<dt>${columnLabel(c.name)}</dt><dd>${c.allowedValues ? 'one of ' + c.allowedValues.join(', ') : typeWords(c.type)}</dd>`)}</dl></section>
        </div>`;
    }

    updated() {
        const scroll = this.querySelector('.rx-dt-scroll');
        if (!scroll) return;
        if (!this.observer) this.observer = new ResizeObserver(() => this.fit());
        this.observer.disconnect();
        this.observer.observe(scroll);
        this.fit();
        if (this.scrollTo) {
            const row = this.querySelector(`tr[data-row="${this.scrollTo}"]`);
            this.scrollTo = 0;
            if (row) row.scrollIntoView({block: 'center'});
        }
    }

    /** A table wider than its card keeps the results in view, unless they would take more than half of it. */
    fit() {
        const scroll = this.querySelector('.rx-dt-scroll');
        const table = scroll && scroll.querySelector('table');
        if (!table) return;
        const outs = [...table.querySelectorAll('thead .rx-dt-o')];
        let right = 0;
        for (let j = outs.length - 1; j >= 0; j--) {
            table.style.setProperty('--rx-dt-r' + j, right + 'px');
            right += outs[j].getBoundingClientRect().width;
        }
        table.classList.toggle('rx-dt-wide', scroll.scrollWidth > scroll.clientWidth + 1 && right < scroll.clientWidth / 2);
    }
}

/** The file that declares the table, and the one its rows are in when that is another: its name alone in the same folder. */
function files(a) {
    const t = a.ruleSet && a.ruleSet.decisionTable;
    const rows = t && t.rowsFile ? sourceText({resource: t.rowsFile}) : null;
    const own = a.source && a.source.resource ? sourceText({resource: a.source.resource}) : sourceText(a.source);
    if (!own || !rows || own === rows) return {file: own || rows, rowsFile: null};
    const folder = own.slice(0, own.lastIndexOf('/') + 1);
    return {file: own, rowsFile: folder && rows.startsWith(folder) ? rows.slice(folder.length) : rows};
}

function isNumber(type) {
    return ['number', 'whole number'].includes(typeWords(type));
}

/** Everything a row says, in words and as written, for the filter. */
function rowText(r) {
    return [r.id, r.description, ...[...r.inputs, ...r.outputs].flatMap(c => [c.text, cellText(c)])].filter(Boolean).join(' ').toLowerCase();
}

/** What it draws, kept to three lines when its text is long. A heading has no row to open: it says all of it on hover. */
function long(drawn, text, heading = false) {
    return (text || '').length > LONG_CELL ? html`<span class="rx-dt-long" title=${heading ? text : nothing}>${drawn}</span>` : drawn;
}

function shownCell(c, raw, output = false) {
    return long(cell(c, raw, output), raw && c.text != null ? c.text : cellText(c));
}

/** One cell: in words with configured parts underlined, or as written. */
export function cell(c, raw, output = false) {
    if (c.expression && isOpaque(c.expression)) return html`<span class="rx-dt-code">${icon('lock', {size: 11, width: 2})} compiled code</span>`;
    if (c.expression && c.expression.kind === 'composite') return combined(compositeParts(c.expression, raw), p => p, o => cell({text: o.text, expression: o}, raw, output));
    if (raw) return c.text == null ? (output ? nothing : html`<span class="rx-sr-only">any value</span>`) : c.text;
    if (c.any) return html`<span class="rx-sr-only">any value</span>`;
    if (c.expression) {
        const plain = c.expression.plain;
        return plain && plain.complete && plain.tokens.length ? words(plain.tokens, c.expression.placeholders) : html`<span class="rx-dt-script">${c.text}</span>`;
    }
    if (c.text == null) return html`<span class="rx-dt-none">nothing</span>`;
    return c.plain ? words(c.plain, c.placeholders, insideText(c.plain)) : c.text;
}

function words(tokens, placeholders, inside = () => false) {
    return tokens.map((t, i) => html`${i && !inside(i) ? ' ' : ''}${t.t === 'placeholder' ? configured(t, placeholders, inside(i) || inside(i + 1)) : t.text}`);
}

/** A part the configuration supplies: the value when it is shared, else the default, else the key. */
function configured(t, placeholders, inside = false) {
    const p = (placeholders || []).find(x => x.key === t.key) || {};
    if (p.value != null) return html`<span class="rx-dt-cfg" title=${t.key + ', set in the configuration'}>${p.value}</span>`;
    if (p.hidden) return html`<span class="rx-dt-cfg" title=${t.key + '; the application keeps this value hidden'}>${t.key}</span> ${icon('lock', {size: 11, width: 2})}<span class="rx-sr-only"> value hidden</span>`;
    if (t.defaultValue == null) return html`<span class="rx-dt-cfg" title="Set in the configuration">${t.key}</span>`;
    return html`<span class="rx-dt-cfg" title=${t.key + ', set in the configuration' + (inside ? '; this is its default' : '')}>${t.defaultValue}</span>${inside ? nothing : ' by default'}`;
}

customElements.define('rx-decision-table', RxDecisionTable);
