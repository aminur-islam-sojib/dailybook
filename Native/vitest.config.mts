import path from 'node:path';

import { defineConfig } from 'vitest/config';

export default defineConfig({
  resolve: {
    alias: {
      '@': path.resolve(import.meta.dirname, 'src'),
      // expo-sqlite needs a phone or browser; tests use Node's SQLite instead.
      'expo-sqlite': path.resolve(import.meta.dirname, 'src/db/testing/expoSqliteStub.ts'),
    },
  },
  test: {
    include: ['src/**/*.test.ts'],
    // Process Drizzle through Vite so the expo-sqlite alias above applies inside it.
    server: { deps: { inline: ['drizzle-orm'] } },
  },
});
