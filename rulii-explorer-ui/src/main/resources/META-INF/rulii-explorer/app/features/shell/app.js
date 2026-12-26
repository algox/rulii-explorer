import {html, nothing} from 'lit';
import {RxElement, keyIsFree} from '../../components/base.js';
import {icon} from '../../components/icons.js';
import {externalSourcesAllowed, pageNotice} from '../../descriptor/source.js';
import {categoryParents} from '../../descriptor/indexes.js';
import {openFile} from '../../boot.js';

/**
 * The shell: top bar, sidebar and the content area, which shows the screen for the current
 * route, or one of the designed states while the descriptor is loading or unavailable.
 * A descriptor file dropped anywhere on the page opens it.
 */
class RxApp extends RxElement {

    connectedCallback() {
        super.connectedCallback();
        this.onDrag = (e) => {
            if (!externalSourcesAllowed() || !e.dataTransfer || !Array.from(e.dataTransfer.types || []).includes('Files')) return;
            e.preventDefault();
            if (e.type === 'drop') {
                const file = e.dataTransfer.files && e.dataTransfer.files[0];
                if (file && /\.json$/i.test(file.name)) openFile(file);
            }
        };
        addEventListener('dragover', this.onDrag);
        addEventListener('drop', this.onDrag);
        this.onKey = (e) => {
            const typing = !keyIsFree(e);
            if ((e.key === 'k' || e.key === 'K') && (e.metaKey || e.ctrlKey)) {
                e.preventDefault();
                this.store.set({paletteOpen: !this.state.paletteOpen});
            } else if (e.key === '/' && !typing && !this.state.paletteOpen) {
                e.preventDefault();
                this.store.set({paletteOpen: true});
            } else if (e.key === '?' && !typing) {
                e.preventDefault();
                this.store.set({helpOpen: !this.state.helpOpen, paletteOpen: false});
            }
        };
        addEventListener('keydown', this.onKey);
    }

    disconnectedCallback() {
        super.disconnectedCallback();
        removeEventListener('keydown', this.onKey);
        removeEventListener('dragover', this.onDrag);
        removeEventListener('drop', this.onDrag);
    }

    updated() {
        this.syncTitle();
        this.syncSidebar();
    }

    syncTitle() {
        const {descriptor, route, index} = this.state;
        const app = descriptor && descriptor.application && descriptor.application.name;
        let page = 'Overview';
        if (route.name === 'problems') page = route.section === 'beans' ? 'Bean problems' : 'Problems';
        else if (route.name === 'graph') page = route.section === 'beans' ? 'Beans graph' : 'Dependency graph';
        else if (route.name === 'artifact' && index) { const a = index.byId.get(route.id); page = a ? a.name : route.id; }
        else if (route.name === 'binding') page = route.id;
        else if (route.name === 'package') page = route.id;
        else if (route.name === 'category') page = route.id;
        else if (route.name === 'beans') page = 'Beans';
        else if (route.name === 'bean') { const b = index && index.beans ? index.beans.byId.get(route.id) : null; page = b ? b.name : route.id; }
        document.title = [page, app, 'rulii explorer'].filter(Boolean).join(' · ');
    }

    /**
     * Opens the sidebar folder of the artifact just navigated to: its category and the ones above
     * it, or the rule set it is in. Once per arrival only, so the reader can collapse that branch
     * afterwards; reacting on every render would reopen it the moment it was closed. A click in the
     * sidebar itself opens nothing: that would move the row out from under the pointer.
     */
    syncSidebar() {
        const {route, index} = this.state;
        if (route.name === 'bean' && index && index.beans) {
            // The Beans sidebar: open the package folder of the bean just navigated to, once per arrival.
            const key = 'bean:' + route.id;
            if (this.syncedFor === key && index.descriptor === this.syncedIndex) return;
            this.syncedFor = key;
            this.syncedIndex = index.descriptor;
            const b = index.beans.byId.get(route.id);
            if (b) this.store.expand('bpkg:' + (b.packageId || ''));
            return;
        }
        if (route.name !== 'artifact' || !index) { this.syncedFor = null; return; }
        const sameDescriptor = index.descriptor === this.syncedIndex;
        if (sameDescriptor && route.id === this.syncedFor) return; // already revealed for this page
        this.syncedFor = route.id;
        this.syncedIndex = index.descriptor;
        const picked = this.store.sidebarPick === route.id;
        this.store.sidebarPick = null;
        if (picked) return;
        const a = index.byId.get(route.id);
        if (!a) return;
        const cat = index.categories.of.get(a.id);
        if (index.categories.has) {
            if (cat) { for (const parent of categoryParents(cat.path)) this.store.expand('cat:' + parent); this.store.expand('cat:' + cat.path); }
            else if (a.registered !== false) this.store.expand('cat:');
        } else if (a.type === 'rule') {
            const sets = (index.usedBy.get(a.id) || []).filter(r => r.type === 'contains').map(r => r.from);
            if (sets.length) this.store.expand('set:' + sets[0]);
            else this.store.expand('loose-rules');
        }
        this.showInSidebar();
    }

    /** Scrolls the sidebar to the current artifact's first row, the one under its category, unless it is in view. */
    async showInSidebar() {
        const sidebar = this.querySelector('rx-sidebar');
        if (!sidebar) return;
        await sidebar.updateComplete;
        const nav = sidebar.querySelector('.rx-sidebar');
        const row = sidebar.querySelector('.rx-nav-row[aria-current="page"]');
        if (!nav || !row) return;
        const box = nav.getBoundingClientRect();
        const r = row.getBoundingClientRect();
        if (r.top < box.top || r.bottom > box.bottom) row.scrollIntoView({block: 'center'});
    }

    render() {
        const notice = pageNotice();
        return html`
            ${notice ? html`<div class="rx-notice" role="note">${icon('warning', {size: 15})}<span><strong>Experimental.</strong> ${notice}</span></div>` : nothing}
            <div class="rx-shell">
                <rx-topbar></rx-topbar>
                <rx-sidebar></rx-sidebar>
                <rx-sidebar-resize></rx-sidebar-resize>
                <main class="rx-main" id="rx-main" tabindex="-1">${this.content()}</main>
            </div>
            <rx-palette></rx-palette>
            <rx-help></rx-help>
            <rx-source></rx-source>
            <rx-hovercard></rx-hovercard>`;
    }

    content() {
        const {status, route} = this.state;
        if (status === 'loading') return html`<rx-states kind="loading"></rx-states>`;
        if (status !== 'ready' && status !== 'empty') return html`<rx-states kind=${status}></rx-states>`;
        if (status === 'empty' && route.name === 'overview') return html`<rx-states kind="empty"></rx-states>`;
        if (route.section === 'beans') {
            const beans = this.state.index && this.state.index.beans;
            if (!beans) return html`<rx-states kind="beans-absent"></rx-states>`;
            if (!beans.list.length && route.name !== 'problems') return html`<rx-states kind="beans-empty"></rx-states>`;
            switch (route.name) {
                case 'beans': return html`<rx-beans-overview></rx-beans-overview>`;
                case 'problems': return html`<rx-problems section="beans"></rx-problems>`;
                case 'graph': return html`<rx-beans-graph></rx-beans-graph>`;
                case 'bean': return html`<rx-bean></rx-bean>`;
                default: return html`<rx-states kind="missing"></rx-states>`;
            }
        }
        switch (route.name) {
            case 'overview': return html`<rx-overview></rx-overview>`;
            case 'problems': return html`<rx-problems section="rules"></rx-problems>`;
            case 'graph': return html`<rx-graph></rx-graph>`;
            case 'artifact': return html`<rx-artifact></rx-artifact>`;
            case 'binding': return html`<rx-binding></rx-binding>`;
            case 'package': return html`<rx-package></rx-package>`;
            case 'category': return html`<rx-category></rx-category>`;
            default: return html`<rx-states kind="missing"></rx-states>`;
        }
    }
}

customElements.define('rx-app', RxApp);
