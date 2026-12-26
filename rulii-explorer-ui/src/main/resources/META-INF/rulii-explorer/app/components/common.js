import {html, nothing} from 'lit';
import {glyph, icon} from './icons.js';
import {kindLabel, scriptLanguage, sourceText, typeLabel} from '../descriptor/format.js';
import {routes} from '../routing/router.js';
import {store} from '../state/store.js';

/**
 * Small shared templates: badges, links, cards, copy buttons. Every page composes these so the
 * same thing always looks the same (VQ-1).
 */

export function typeBadge(type, options = {}) {
    return html`<span class=${'rx-type-badge rx-type-' + type}>${glyph(type, {size: 10, undescribed: options.undescribed})}${options.label || typeLabel(type)}</span>`;
}

/** A link to an artifact with its glyph; hover shows the hover card. */
export function artifactLink(artifact, options = {}) {
    if (!artifact) return nothing;
    const cls = options.class || ('rx-art-link rx-art-link-' + artifact.type);
    return html`<a class=${cls} href=${routes.artifact(artifact)} data-hover=${artifact.id}>${options.glyph === false ? nothing : glyph(artifact.type, {size: options.glyphSize || 11})}${options.text || artifact.name}</a>`;
}

/** A binding chip linking to the binding page; `direction` is '←' for reads, '→' for writes. */
export function bindingChip(path, direction, index) {
    const root = path.split(/[.[(]/)[0];
    const known = index && index.bindings.has(root);
    const text = direction ? path + ' ' + direction : path;
    return known
        ? html`<a class="rx-chip" href=${routes.binding(root)} title=${'Binding ' + root}>${text}</a>`
        : html`<span class="rx-chip" title=${'Binding ' + root}>${text}</span>`;
}

export function kindCaption(artifact) {
    return html`<span class="rx-kind">${kindLabel(artifact)}</span>`;
}

/** An artifact's tags as chips; each opens the search filtered to that tag. */
export function tagChips(artifact) {
    const tags = artifact && artifact.tags || [];
    if (!tags.length) return nothing;
    return html`<span class="rx-tags" aria-label="Tags">${tags.map(t => html`<button type="button" class="rx-tag" title=${'Everything tagged ' + t} @click=${() => store.set({paletteOpen: true, paletteQuery: 'tag:' + t})}>${t}</button>`)}</span>`;
}

/**
 * The script language as a tag: "Expressions in JavaScript" with `full`, else the code ("js"). It is the language of the
 * expressions, which says nothing about the file the rule is declared in: an XML rule may have expressions in Java.
 * `nonDefaultOnly` leaves SpEL, rulii's default, untagged, for dense rows; `small` is the row size.
 */
export function languageTag(artifact, options = {}) {
    const lang = scriptLanguage(artifact);
    if (!lang) return nothing;
    if (options.nonDefaultOnly && lang.code === 'el') return nothing;
    return html`<span class=${'rx-lang-tag' + (options.small ? ' rx-lang-tag-sm' : '')} title=${'Its expressions are written in ' + lang.long}>${options.full ? 'Expressions in ' + (lang.codes.length > 1 ? lang.long : lang.name) : lang.code}</span>`;
}

export function sourceInline(artifact) {
    const text = sourceText(artifact.source);
    return text ? html`<span class="rx-sep-dot"></span><span class="rx-source-inline">${text}</span>` : nothing;
}

export function breadcrumb(items) {
    return html`<nav class="rx-breadcrumb" aria-label="Breadcrumb">${items.map((item, i) => html`${i ? icon('chevronRight', {size: 12}) : nothing}${item.href
        ? html`<a href=${item.href} class=${item.mono ? 'rx-mono' : ''}>${item.text}</a>`
        : html`<span aria-current="page">${item.text}</span>`}`)}</nav>`;
}

/** A card with an optional heading and right-hand action. */
export function card(title, body, options = {}) {
    const cls = 'rx-card' + (options.class ? ' ' + options.class : '');
    return html`<section class=${cls} aria-label=${options.ariaLabel || title || nothing}>
        ${title ? html`<div class="rx-card-head${options.headStart ? ' rx-card-head-start' : ''}"><h2 class=${'rx-h2' + (options.titleClass ? ' ' + options.titleClass : '')}>${title}</h2>${options.action || nothing}</div>` : nothing}
        ${body}
    </section>`;
}

let toastTimer = null;

/** Shows a short confirmation at the bottom of the screen. */
export function toast(message) {
    let el = document.querySelector('.rx-toast');
    if (!el) {
        el = document.createElement('div');
        el.className = 'rx-toast';
        el.setAttribute('role', 'status');
        document.body.appendChild(el);
    }
    el.textContent = message;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.remove(), 1800);
}

export async function copyText(text, done = 'Copied') {
    try {
        await navigator.clipboard.writeText(text);
        toast(done);
    } catch (e) {
        toast('Copy failed');
    }
}

export function copyButton(text, label, options = {}) {
    return html`<button type="button" class=${options.class || 'rx-icon-btn-bare rx-icon-btn'} aria-label=${label} title=${label} @click=${() => copyText(text)}>${icon('copy', {size: options.size || 13, width: 1.9})}</button>`;
}

export function copyLinkButton(label = 'Copy link to this page') {
    return html`<button type="button" class="rx-icon-btn" aria-label=${label} title=${label} @click=${() => copyText(location.href, 'Link copied')}>${icon('link', {size: 15, width: 1.9})}</button>`;
}

/** The "Show in graph" link: the dependency graph focused on the artifact (FR-51). */
export function graphButton(artifact, label = 'Show in graph') {
    return html`<a class="rx-btn rx-btn-secondary" href=${routes.graph({focus: artifact.id})}>${icon('graph', {size: 14, width: 1.9})}${label}</a>`;
}

export function severityDots(counts) {
    const parts = [];
    if (counts.error) parts.push(html`<span><span class="rx-dot rx-dot-lg rx-dot-error"></span>${counts.error} ${counts.error === 1 ? 'error' : 'errors'}</span>`);
    if (counts.warning) parts.push(html`<span><span class="rx-dot rx-dot-lg rx-dot-warning"></span>${counts.warning} ${counts.warning === 1 ? 'warning' : 'warnings'}</span>`);
    if (counts.info) parts.push(html`<span><span class="rx-dot rx-dot-lg rx-dot-info"></span>${counts.info} info</span>`);
    return parts;
}

export function requiredPill(parameter) {
    return parameter.required === false ? html`<span class="rx-pill">Optional</span>` : html`<span class="rx-pill">Required</span>`;
}

/** A link to a bean with the diamond glyph (descriptor 1.1); hover shows its card. */
export function beanLink(bean, options = {}) {
    if (!bean) return nothing;
    return html`<a class=${options.class || 'rx-art-link rx-art-link-bean'} href=${routes.bean(bean)} data-hover=${bean.id}>${options.glyph === false ? nothing : glyph('bean', {size: options.glyphSize || 11})}${options.text || bean.name}</a>`;
}
