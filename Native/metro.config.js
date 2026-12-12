const { getDefaultConfig } = require('expo/metro-config');

const config = getDefaultConfig(__dirname);

// Drizzle migrations are .sql files bundled into the app.
config.resolver.sourceExts.push('sql');
// Web preview only: SQLite in the browser runs from a .wasm file.
config.resolver.assetExts.push('wasm');

module.exports = config;
