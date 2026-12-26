import {html, nothing} from 'lit';
import {RxElement} from '../../components/base.js';
import {glyph, icon, logo} from '../../components/icons.js';
import {exportedAt, externalSourcesAllowed, sourceLabel} from '../../descriptor/source.js';
import {routes} from '../../routing/router.js';

const IS_MAC = /Mac|iPhone|iPad/.test(navigator.platform || '');

/** Top bar: brand, application name, where the descriptor comes from, the search field that opens the palette, the theme switch. */
class RxTopbar extends RxElement {

    render() {
        const {descriptor, status} = this.state;
        const name = descriptor && descriptor.application ? descriptor.application.name : null;
        const dark = this.store.effectiveTheme() === 'dark';
        const searchable = status === 'ready';
        const beans = this.state.route.section === 'beans' && this.state.index && this.state.index.beans;
        return html`<header class="rx-topbar">
            <div class="rx-brand">
                ${logo(34)}
                <div class="rx-brand-divider"></div>
                <span class="rx-overline">Explorer</span>
            </div>
            <div class="rx-app-name">
                ${name ? html`<span>${name}</span>` : status === 'loading' ? html`<span class="rx-sk" style="width: 120px; height: 14px"></span>` : nothing}
                ${exportedAt() && !externalSourcesAllowed() && this.state.source && this.state.source.kind === 'application' ? html`<span class="rx-exported" title="A copy, written then. It does not follow later changes.">Exported ${exportedAt()}</span>` : nothing}
                ${this.sourceChip()}
                ${this.sectionSwitch()}
            </div>
            <button type="button" class="rx-search" @click=${() => this.store.set({paletteOpen: true})} ?disabled=${!searchable} aria-label=${beans ? 'Search beans, properties and constraints' : 'Search rules, flows, bindings and error codes'} aria-keyshortcuts=${IS_MAC ? 'Meta+K' : 'Control+K'}>
                ${icon('search', {size: 16})}
                <span class="rx-search-hint">${beans ? 'Search beans, properties, constraints…' : 'Search rules, flows, error codes…'}</span>
                <kbd class="rx-kbd">${IS_MAC ? '⌘K' : 'Ctrl K'}</kbd>
            </button>
            <div class="rx-spacer"></div>
            <button type="button" class="rx-icon-btn rx-icon-btn-lg" @click=${() => this.store.set({helpOpen: true})} aria-label="Help: keyboard, addresses and the flowchart legend" title="Help (?)" aria-keyshortcuts="?">
                ${icon('help', {size: 17, width: 1.8})}
            </button>
            <button type="button" class="rx-icon-btn rx-icon-btn-lg" @click=${() => this.store.toggleTheme()} aria-label=${dark ? 'Switch to light theme' : 'Switch to dark theme'} title=${dark ? 'Switch to light theme' : 'Switch to dark theme'}>
                ${icon(dark ? 'sun' : 'moon', {size: 17, width: 1.8})}
            </button>
        </header>`;
    }

    /**
     * The Rules / Beans switch (FR-70): present only when the descriptor carries beans, so an
     * application without them sees the explorer exactly as before. Each section keeps its own
     * addresses; the switch opens the other section's overview.
     */
    sectionSwitch() {
        const {index, route} = this.state;
        if (!index || !index.beans) return nothing;
        const beans = route.section === 'beans';
        return html`<div class="rx-seg rx-section-switch" role="group" aria-label="Section">
            <a class="rx-seg-link" href=${routes.overview()} aria-current=${beans ? nothing : 'page'}>${glyph('rule', {size: 11})}Rules</a>
            <a class="rx-seg-link" href=${routes.beans()} aria-current=${beans ? 'page' : nothing}>${glyph('bean', {size: 11})}Beans</a>
        </div>`;
    }

    /** Where the descriptor comes from; opens the "Open a descriptor" dialog. Absent when the page allows only its own application. */
    sourceChip() {
        if (!externalSourcesAllowed()) return nothing;
        const source = this.state.source || {kind: 'application'};
        const label = sourceLabel(source);
        const copy = source.kind === 'application' && exportedAt();
        const title = copy ? 'A copy of this application’s rules, written then. Open another descriptor…'
            : source.kind === 'application' ? 'This application’s rules, live. Open another descriptor…'
            : source.kind === 'file' ? 'From the file ' + source.name + '. Open another descriptor…'
            : 'From ' + source.url + '. Open another descriptor…';
        return html`<button type="button" class=${'rx-source-chip rx-source-chip-' + source.kind} title=${title} aria-label=${'Descriptor source: ' + label + '. Open another descriptor'} @click=${() => this.store.set({sourceOpen: true})}>
            ${source.kind === 'application' && !copy ? html`<span class="rx-source-dot"></span>` : icon(source.kind === 'url' ? 'globe' : 'file', {size: 12, width: 2})}
            <span class="rx-source-chip-text">${label}</span>
            ${icon('chevronDown', {size: 11, width: 2.2})}
        </button>`;
    }
}

customElements.define('rx-topbar', RxTopbar);
