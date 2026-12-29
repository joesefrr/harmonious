/** Choices are kept in this browser, until W5 keeps them for each person. */

/** Null if it was never chosen. */
export function recall(name: string): string | null {
  try {
    return localStorage.getItem(`harmonious.${name}`);
  } catch {
    return null;
  }
}

export function remember(name: string, value: string) {
  try {
    localStorage.setItem(`harmonious.${name}`, value);
  } catch {
    // Private windows may refuse; then it lasts as long as the page.
  }
}
