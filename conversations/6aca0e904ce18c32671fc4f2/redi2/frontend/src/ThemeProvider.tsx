// Proveedor del tema dual (oscuro/claro) con persistencia y ajuste de la barra de estado.

import { useEffect, useMemo, useState, type ReactNode } from "react";
import { StatusBar } from "react-native";
import AsyncStorage from "@react-native-async-storage/async-storage";
import {
  applyTheme,
  ThemeContext,
  themes,
  type ThemeContextValue,
  type ThemeMode,
} from "@/src/theme";

const THEME_KEY = "signbridge_theme";

function isMode(v: string | null): v is ThemeMode {
  return v === "dark" || v === "light";
}

export function ThemeProvider({ children }: { children: ReactNode }) {
  const [mode, setModeState] = useState<ThemeMode>("dark");

  // Tema persistido (arranca oscuro mientras se lee, un flash breve es aceptable).
  useEffect(() => {
    AsyncStorage.getItem(THEME_KEY)
      .then((v) => {
        if (isMode(v)) setModeState(v);
      })
      .catch(() => {});
  }, []);

  const setMode = (m: ThemeMode) => {
    setModeState(m);
    AsyncStorage.setItem(THEME_KEY, m).catch(() => {});
  };

  // Aplica el tema a los tokens vivos y a la barra de estado en cada cambio.
  useEffect(() => {
    applyTheme(mode);
    StatusBar.setBarStyle(mode === "dark" ? "light-content" : "dark-content", true);
    StatusBar.setBackgroundColor?.(mode === "dark" ? "#111222" : "#F6F4FD");
  }, [mode]);

  const value = useMemo<ThemeContextValue>(
    () => ({ mode, colors: themes[mode], setMode }),
    [mode],
  );

  return <ThemeContext.Provider value={value}>{children}</ThemeContext.Provider>;
}
