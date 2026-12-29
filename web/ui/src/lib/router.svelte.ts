/**
 * Where we are. Every page has an address of its own, and links are plain links: a click on one is
 * caught here, so that the music plays on.
 *
 * Each visit to a page is remembered: how far it was scrolled, what had focus, and what it had
 * loaded. That is how Back returns to the same place.
 */
import { tick, untrack } from "svelte";
import { isTestPage } from "./views";

interface Visit {
  y: number;
  /** The `data-key` of what had focus. */
  focus: string | null;
  kept: Map<string, unknown>;
}

/** Older visits start over when returned to. */
const REMEMBERED = 40;
/** How many frames to wait for a page to be as long as it was. */
const PATIENCE = 30;

const clean = (path: string) => path.replace(/(.)\/+$/, "$1");
const frame = () => new Promise(resolve => requestAnimationFrame(resolve));

class Router {
  path = $state(clean(location.pathname));
  query = $state.raw(new URLSearchParams(location.search));
  /** Which visit this is. Stays the same when only the choices on a page change. */
  key = $state(0);
  #visits = new Map<number, Visit>();
  #last = Date.now();

  constructor() {
    this.key = Number((history.state as { key?: number } | null)?.key) || ++this.#last;
    history.replaceState({ ...history.state, key: this.key }, "");
    history.scrollRestoration = "manual";
    addEventListener("popstate", event => {
      this.#leave();
      this.#show(Number((event.state as { key?: number } | null)?.key) || ++this.#last);
    });
    document.addEventListener("click", event => this.#follow(event));
  }

  /** With `replace`, Back skips the page as it was. */
  go(address: string, replace = false) {
    const url = new URL(address, location.href);
    if (!replace && url.href === location.href) {
      scrollTo({ top: 0, behavior: matchMedia("(prefers-reduced-motion: reduce)").matches ? "auto" : "smooth" });
      return;
    }
    if (replace) {
      history.replaceState({ ...history.state, key: this.key }, "", url);
      this.#show(this.key);
      scrollTo(0, 0);
    } else {
      this.#leave();
      const key = ++this.#last;
      history.pushState({ key, inside: true }, "", url);
      this.#show(key);
    }
  }

  /** Goes back to where this page was opened from. A page that was opened by its address goes to `otherwise`. */
  back(otherwise: string) {
    if ((history.state as { inside?: boolean } | null)?.inside) history.back();
    else this.go(otherwise, true);
  }

  /** What `make` made the first time this visit asked for `name`. */
  keep<T>(name: string, make: () => T): T {
    return untrack(() => {
      const { kept } = this.#visit(this.key);
      if (!kept.has(name)) kept.set(name, make());
      return kept.get(name) as T;
    });
  }

  /** Forgets what every page had loaded, for when someone else signs in. */
  forget() { this.#visits.clear(); }

  /** Call once a page is there: puts it back as it was, or starts at its top. */
  async arrive(page: HTMLElement) {
    const { key } = this, { y, focus } = this.#visit(key);
    await tick();
    for (let n = 0; n < PATIENCE && key === this.key; n++) {
      scrollTo(0, y);
      const target = focus === null ? null : page.querySelector<HTMLElement>(`[data-key="${CSS.escape(focus)}"]`);
      if (Math.abs(scrollY - y) < 2 && (focus === null || target)) {
        target?.focus({ preventScroll: true });
        break;
      }
      await frame();
    }
    // Otherwise the keyboard would start over at the top of the window.
    if (key === this.key && !page.contains(document.activeElement)) page.focus({ preventScroll: true });
  }

  #visit(key: number): Visit {
    let visit = this.#visits.get(key);
    if (!visit) {
      visit = { y: 0, focus: null, kept: new Map() };
      this.#visits.set(key, visit);
      if (this.#visits.size > REMEMBERED) this.#visits.delete(this.#visits.keys().next().value!);
    }
    return visit;
  }

  #leave() {
    const visit = this.#visit(this.key);
    visit.y = scrollY;
    // The buttons on an item stand for the item.
    const at = document.activeElement;
    const item = at?.closest<HTMLElement>("[data-key]") ?? at?.closest(".item")?.querySelector<HTMLElement>("[data-key]");
    visit.focus = item?.dataset.key ?? null;
  }

  #show(key: number) {
    this.path = clean(location.pathname);
    this.query = new URLSearchParams(location.search);
    this.key = key;
  }

  #follow(event: MouseEvent) {
    if (event.defaultPrevented || event.button || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) return;
    const link = event.target instanceof Element ? event.target.closest("a") : null;
    if (!link || !link.href || link.target || link.hasAttribute("download") || link.origin !== location.origin) return;
    if (isTestPage(this.path) || isTestPage(clean(link.pathname))) return;
    event.preventDefault();
    this.go(link.href, link.dataset.replace !== undefined);
  }
}

export const router = new Router();
