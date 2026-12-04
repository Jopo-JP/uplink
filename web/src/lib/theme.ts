export type ThemePreference = "system" | "light" | "dark";

const STORAGE_KEY = "uplink.theme";
const systemDark = window.matchMedia("(prefers-color-scheme: dark)");
let current: ThemePreference = readStored();

/**
 * Applies a theme preference (shadcn's `.dark` class). `system` follows the device and reacts to
 * changes. The last preference is kept in this browser only for the first paint before the
 * settings load; the setting itself lives on the server.
 */
export function applyTheme(preference: ThemePreference) {
  current = preference;
  try {
    localStorage.setItem(STORAGE_KEY, preference);
  } catch {
    // Storage blocked (private mode): the page still works, only the first paint may flash.
  }
  render();
}

export function initTheme() {
  render();
  systemDark.addEventListener("change", render);
}

function render() {
  const dark = current === "dark" || (current === "system" && systemDark.matches);
  document.documentElement.classList.toggle("dark", dark);
}

function readStored(): ThemePreference {
  try {
    const stored = localStorage.getItem(STORAGE_KEY);
    return stored === "light" || stored === "dark" || stored === "system" ? stored : "system";
  } catch {
    return "system";
  }
}
