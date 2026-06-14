/** @type {import('ts-jest').JestConfigWithTsJest} */
module.exports = {
  preset: 'ts-jest',
  testEnvironment: 'node',
  roots: ['<rootDir>/tests'],
  testMatch: ['**/*.test.ts'],
  // Testcontainers needs time to pull images and start Kafka.
  testTimeout: 120000,
  clearMocks: true,
};
