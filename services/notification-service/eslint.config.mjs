import js from '@eslint/js';
import tseslint from 'typescript-eslint';

// Flat config (ESLint 9). Lints the TypeScript source; tests and build output are excluded.
export default tseslint.config(
  { ignores: ['dist', 'coverage', 'node_modules'] },
  js.configs.recommended,
  ...tseslint.configs.recommended,
  {
    files: ['src/**/*.ts'],
    rules: {
      // Structured logging goes through pino; bare console is flagged (the one fatal-startup
      // console.error carries an explicit eslint-disable).
      'no-console': 'warn',
      '@typescript-eslint/no-explicit-any': 'off',
      '@typescript-eslint/no-unused-vars': ['warn', { argsIgnorePattern: '^_' }],
    },
  },
);
