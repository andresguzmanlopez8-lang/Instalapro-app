// Design tokens for SignBridge — "Neon Violet" theme (Stitch-inspired redesign).
// Tema dual: oscuro (predeterminado) y claro, conmutable desde Perfil > Apariencia.

import {
  createContext,
  useContext,
  useMemo,
} from "react";
import { Appearance, StyleSheet } from "react-native";

export type ColorScheme = "light" | "dark";
export type ThemeMode = "light" | "dark";

const dark = {
  surface: "#111222",
  onSurface: "#FFFFFF",
  surfaceSecondary: "#1D1E2F",
  onSurfaceSecondary: "#E2E0F8",
  surfaceTertiary: "#333345",
  onSurfaceTertiary: "#C9C4D8",
  surfaceInverse: "#FFFFFF",
  onSurfaceInverse: "#111222",
  muted: "#938EA1",

  brand: "#947DFF",
  onBrand: "#FFFFFF",
  brandPrimary: "#947DFF",
  onBrandPrimary: "#FFFFFF",
  brandSecondary: "#5DE6FF",
  onBrandSecondary: "#00363E",
  brandTertiary: "#2B2B52",
  onBrandTertiary: "#CABEFF",

  success: "#00CBE6",
  onSuccess: "#00363E",
  warning: "#F59E0B",
  onWarning: "#000000",
  error: "#FF6B6B",
  onError: "#FFFFFF",
  info: "#5DE6FF",
  onInfo: "#00363E",

  border: "#484555",
  borderStrong: "#938EA1",
  divider: "#1D1E2F",
};

const light = {
  surface: "#F6F4FD",
  onSurface: "#191A2E",
  surfaceSecondary: "#FFFFFF",
  onSurfaceSecondary: "#33344A",
  surfaceTertiary: "#E9E6F8",
  onSurfaceTertiary: "#5A5B70",
  surfaceInverse: "#191A2E",
  onSurfaceInverse: "#FFFFFF",
  muted: "#8A85A3",

  brand: "#7C5CFF",
  onBrand: "#FFFFFF",
  brandPrimary: "#7C5CFF",
  onBrandPrimary: "#FFFFFF",
  brandSecondary: "#0092BC",
  onBrandSecondary: "#FFFFFF",
  brandTertiary: "#ECE6FF",
  onBrandTertiary: "#4A3A9E",

  success: "#0E9394",
  onSuccess: "#FFFFFF",
  warning: "#D97706",
  onWarning: "#FFFFFF",
  error: "#DC2626",
  onError: "#FFFFFF",
  info: "#0092BC",
  onInfo: "#FFFFFF",

  border: "#DDD9EE",
  borderStrong: "#9A94B8",
  divider: "#E7E4F5",
};

export type ThemeColors = typeof dark;

export const defaultScheme = "dark" satisfies ColorScheme;
export const defaultMode: ThemeMode = "dark";

export const themes: { light: ThemeColors; dark: ThemeColors } = {
  dark: dark as ThemeColors,
  light: light as ThemeColors,
};

// Tipografías del rediseño (cargadas en app/_layout.tsx).
export const fonts = {
  display: "PlusJakartaSans_800ExtraBold",
  displayMd: "PlusJakartaSans_700Bold",
  body: "Inter_400Regular",
  bodyMd: "Inter_500Medium",
};

/**
 * Tokens vivos: los lectores directos (`colors.x` en JSX) siempre ven el tema
 * vigente porque applyTheme muta este objeto en sitio.
 */
export const colors: ThemeColors = { ...themes.dark };

/** Aplica un tema: muta los tokens vivos y ajusta el colorScheme del sistema. */
export function applyTheme(mode: ThemeMode) {
  Object.assign(colors, themes[mode]);
  Appearance.setColorScheme?.(mode);
}

applyTheme(defaultMode);

// ---------------------------------------------------------------------------
// Contexto del tema
// ---------------------------------------------------------------------------

export interface ThemeContextValue {
  mode: ThemeMode;
  colors: ThemeColors;
  setMode: (mode: ThemeMode) => void;
}

export const ThemeContext = createContext<ThemeContextValue>({
  mode: defaultMode,
  colors: themes.dark,
  setMode: () => {},
});

export function useTheme(): ThemeContextValue {
  return useContext(ThemeContext);
}

// ---------------------------------------------------------------------------
// Estilos reactivos
// ---------------------------------------------------------------------------

export function makeStyles<T extends StyleSheet.NamedStyles<T> | StyleSheet.NamedStyles<any>>(
  factory: (colors: ThemeColors) => T & StyleSheet.NamedStyles<any>,
): () => T {
  return function useStyles(): T {
    const { colors } = useTheme();
    return useMemo(() => StyleSheet.create(factory(colors)), [colors]);
  };
}

export const spacing = { xs: 4, sm: 8, md: 12, lg: 16, xl: 24, xxl: 32, xxxl: 48 };
export const radius = { sm: 6, md: 12, lg: 20, pill: 999 };
