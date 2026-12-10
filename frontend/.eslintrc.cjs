/**
 * Minimal working ESLint setup for the React + TypeScript sources.
 * Classic config (.eslintrc.cjs) — the `npm run lint` script uses
 * `eslint src --ext ts,tsx`, which the flat config format does not support.
 */
module.exports = {
  root: true,
  env: {
    browser: true,
    es2022: true,
    node: true,
  },
  parser: '@typescript-eslint/parser',
  parserOptions: {
    ecmaVersion: 2022,
    sourceType: 'module',
    ecmaFeatures: { jsx: true },
  },
  plugins: ['@typescript-eslint', 'react-hooks'],
  settings: {
    react: { version: 'detect' },
  },
  extends: [
    'eslint:recommended',
    'plugin:@typescript-eslint/recommended',
    'plugin:react-hooks/recommended',
  ],
  reportUnusedDisableDirectives: true,
  ignorePatterns: ['dist', 'node_modules', 'coverage', '*.cjs'],
  rules: {
    // Union-typed API responses currently make `any` the pragmatic choice in
    // a few spots; narrowing everywhere is tracked separately.
    '@typescript-eslint/no-explicit-any': 'off',
    '@typescript-eslint/no-unused-vars': [
      'error',
      { argsIgnorePattern: '^_', varsIgnorePattern: '^_' },
    ],
  },
};
