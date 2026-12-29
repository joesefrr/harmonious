/** What floats over every page: a short message, and a menu. There is one of each. */

class Message {
  text = $state("");
  #timer = 0;

  /** With `stays`, it is there until another replaces it. */
  say(text: string, stays = false) {
    this.text = text;
    clearTimeout(this.#timer);
    if (stays) return;
    this.#timer = window.setTimeout(() => (this.text = ""), 3200);
  }
}

export const message = new Message();
export const say = (text: string, stays = false) => message.say(text, stays);

export interface Choice {
  label: string;
  act: () => void;
}

class Menu {
  choices = $state.raw<readonly Choice[]>([]);
  /** Its corner; `end` says that this is the right one. */
  place = $state.raw({ x: 0, y: 0, end: false });
  #opener: HTMLElement | null = null;

  /** Opens under a button, or where the mouse is. */
  open(choices: readonly Choice[], at: HTMLElement | MouseEvent, end = true) {
    this.#opener = at instanceof HTMLElement ? at : document.activeElement as HTMLElement | null;
    if (at instanceof HTMLElement) {
      const { left, right, bottom } = at.getBoundingClientRect();
      this.place = { x: end ? right : left, y: bottom + 8, end };
    } else this.place = { x: at.clientX, y: at.clientY, end: false };
    this.choices = choices;
  }

  /** `back` returns focus to what opened it. */
  close(back = false) {
    if (!this.choices.length) return;
    this.choices = [];
    if (back) this.#opener?.focus({ preventScroll: true });
  }
}

export const menu = new Menu();
