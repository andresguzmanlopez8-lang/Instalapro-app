// Design tokens for SignBridge — "Neon Violet" theme (Stitch-inspired redesign).

import { useMemo } from "react";
import { Appearance, StyleSheet, useColorScheme } from "react-native";

export type ColorScheme = "light" | "dark";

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

export type ThemeColors = typeof dark;

export const defaultScheme = "dark" satisfies ColorScheme;

export const themes: { light?: ThemeColors; dark: ThemeColors } = { dark };

// Tipografías del rediseño (cargadas en app/_layout.tsx).
export const fonts = {
  display: "PlusJakartaSans_800ExtraBold",
  displayMd: "PlusJakartaSans_700Bold",
  body: "Inter_400Regular",
  bodyMd: "Inter_500Medium",
};

export function setColorScheme(scheme: ColorScheme | null) {
  Appearance.setColorScheme?.(scheme);
}

setColorScheme?.(themes.light ? null : defaultScheme);

export function useTheme(): { scheme: ColorScheme; colors: ThemeColors } {
  const system = useColorScheme();
  const scheme: ColorScheme = system === "light" && themes.light ? "light" : "dark";
  return { scheme, colors: themes[scheme] ?? themes.dark };
}

export const colors = themes.dark;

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
