const { defineConfig } = require('@playwright/test');

module.exports = defineConfig({
  testDir: './e2e',
  testMatch: '**/*.spec.js',
  workers: 1,
  timeout: 90000,
  use: {
    baseURL: 'https://127.0.0.1:18443',
    actionTimeout: 6000,
    locale: 'id-ID',
    ignoreHTTPSErrors: true, // Sertifikat lokal sementara khusus E2E.
    launchOptions: { executablePath: process.env.CHROME_BIN },
  },
});
