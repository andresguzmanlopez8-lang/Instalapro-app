import { Tabs } from "expo-router";
import { useEffect, useState } from "react";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import { Text, View, StyleSheet } from "react-native";
import { api } from "@/src/api";
import { Ionicons } from "@expo/vector-icons";
import { colors, fonts, makeStyles, useTheme } from "@/src/theme";
import { useLang } from "@/src/lang";

const UNREAD_POLL_MS = 5000;

function TabIcon({ name, focused }: { name: keyof typeof Ionicons.glyphMap; focused: boolean }) {
  const styles = useStyles();
  return (
    <View style={styles.iconWrap}>
      <Ionicons name={name} size={24} color={focused ? colors.brandSecondary : colors.muted} />
    </View>
  );
}

export default function TabsLayout() {
  const { colors: themeColors } = useTheme();
  const insets = useSafeAreaInsets();
  const { t } = useLang();
  const [unread, setUnread] = useState(0);

  useEffect(() => {
    const load = () => api.chatUnread().then((r) => setUnread(r.unread)).catch(() => {});
    load();
    const iv = setInterval(load, UNREAD_POLL_MS);
    return () => clearInterval(iv);
  }, []);

  return (
    <Tabs
      screenOptions={{
        headerShown: false,
        tabBarStyle: {
          backgroundColor: themeColors.surfaceSecondary,
          borderTopColor: themeColors.border,
          borderTopWidth: 1,
          paddingBottom: insets.bottom > 0 ? insets.bottom : 8,
          paddingTop: 8,
          height: 60 + (insets.bottom > 0 ? insets.bottom : 8),
        },
        tabBarActiveTintColor: themeColors.brandSecondary,
        tabBarInactiveTintColor: themeColors.muted,
        tabBarLabelStyle: { fontWeight: "700", fontSize: 11, fontFamily: fonts.bodyMd },
        tabBarItemStyle: { alignSelf: "center" },
        tabBarBadgeStyle: { backgroundColor: themeColors.brandPrimary, color: themeColors.onBrandPrimary, fontWeight: "800", fontSize: 10 },
      }}
    >
      <Tabs.Screen
        name="translator"
        options={{
          title: t.translator,
          tabBarIcon: ({ focused }) => <TabIcon name="swap-horizontal-outline" focused={focused} />,
        }}
      />
      <Tabs.Screen
        name="chats"
        options={{
          title: t.chats,
          tabBarBadge: unread > 0 ? (unread > 99 ? "99+" : unread) : undefined,
          tabBarIcon: ({ focused }) => <TabIcon name="chatbubbles-outline" focused={focused} />,
        }}
      />
      <Tabs.Screen
        name="dictionary"
        options={{
          title: t.dictionary,
          tabBarIcon: ({ focused }) => <TabIcon name="book-outline" focused={focused} />,
        }}
      />
      <Tabs.Screen
        name="learn"
        options={{
          title: t.learn,
          tabBarIcon: ({ focused }) => <TabIcon name="school-outline" focused={focused} />,
        }}
      />
      <Tabs.Screen
        name="profile"
        options={{
          title: t.profile,
          tabBarIcon: ({ focused }) => <TabIcon name="person-outline" focused={focused} />,
        }}
      />
    </Tabs>
  );
}

const useStyles = makeStyles((colors) => ({
  iconWrap: { alignItems: "center", justifyContent: "center" },
}));
