// Must stay the first import: starts the startup clock (spike S3).
import { mark } from '@/perf/startup';

import { BottomSheetModalProvider } from '@gorhom/bottom-sheet';
import { migrate } from 'drizzle-orm/expo-sqlite/migrator';
import * as Font from 'expo-font';
import { Stack } from 'expo-router';
import * as SplashScreen from 'expo-splash-screen';
import { StatusBar } from 'expo-status-bar';
import { Component, type ReactNode, Suspense, use } from 'react';
import { View } from 'react-native';
import { GestureHandlerRootView } from 'react-native-gesture-handler';

import { AppText } from '@/components/AppText';
import { Icon } from '@/components/Icon';
import { SnackbarHost } from '@/components/Snackbar';
import { db } from '@/db/client';
import { seedIfEmpty } from '@/db/seed';
import { ThemeProvider, useTheme } from '@/theme/ThemeProvider';
import migrations from '../../drizzle/migrations';

SplashScreen.preventAutoHideAsync().catch(() => {});
mark('root module loaded');

/**
 * Starts as soon as this module loads: database migrations and first-run
 * seeding, plus the icon font (icons and currency signs appear on the
 * first frame instead of popping in).
 */
const databaseReady: Promise<void> = Promise.all([
  migrate(db, migrations).then(() => {
    seedIfEmpty(db);
    mark('database ready');
  }),
  Font.loadAsync(Icon.font).then(() => mark('icon font ready')),
]).then(() => undefined);

/** Suspends (splash stays visible) until the database is ready. */
function DatabaseGate({ children }: { children: ReactNode }) {
  use(databaseReady);
  return children;
}

class DatabaseErrorBoundary extends Component<{ children: ReactNode }, { error: Error | null }> {
  state = { error: null as Error | null };
  static getDerivedStateFromError(error: Error) {
    return { error };
  }
  componentDidCatch() {
    SplashScreen.hide();
  }
  render() {
    if (!this.state.error) return this.props.children;
    return <DatabaseError message={this.state.error.message} />;
  }
}

function DatabaseError({ message }: { message: string }) {
  const t = useTheme();
  return (
    <View style={{ flex: 1, padding: 24, justifyContent: 'center', backgroundColor: t.c.bg }}>
      <AppText variant="heading">{"Couldn't open your data"}</AppText>
      <AppText color={t.c.textMuted}>{message}</AppText>
    </View>
  );
}

function AppStack() {
  const t = useTheme();
  return (
    <>
      <StatusBar style={t.dark ? 'light' : 'dark'} />
      <Stack screenOptions={{ headerShown: false, contentStyle: { backgroundColor: t.c.bg }, animation: 'slide_from_right' }} />
    </>
  );
}

export default function RootLayout() {
  return (
    <GestureHandlerRootView style={{ flex: 1 }}>
      <ThemeProvider>
        <DatabaseErrorBoundary>
          <Suspense fallback={null}>
            <DatabaseGate>
              <BottomSheetModalProvider>
                <AppStack />
              </BottomSheetModalProvider>
              <SnackbarHost />
            </DatabaseGate>
          </Suspense>
        </DatabaseErrorBoundary>
      </ThemeProvider>
    </GestureHandlerRootView>
  );
}
