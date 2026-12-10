/**
 * Backend sends monetary values as Java BigDecimal. Depending on Jackson
 * configuration they arrive either as JSON numbers or strings, so all money
 * fields are typed as `number | string` and normalized through this helper.
 */
export const toNum = (value: number | string): number =>
  typeof value === 'number' ? value : parseFloat(value);
