import {
  createApi,
  fetchBaseQuery,
  type BaseQueryFn,
  type FetchArgs,
  type FetchBaseQueryError,
} from '@reduxjs/toolkit/query/react';
import { logout, setTokens } from '../store/slices/authSlice';
import { isTokenExpired } from '../utils/jwt';

// ---- DTOs (aligned with actual backend responses, camelCase) ----

export interface UserDto {
  id: string;
  email: string;
  phone?: string;
}

/** POST /auth/login, /auth/otp/verify, /auth/refresh success payload. */
export interface AuthResponse {
  user: UserDto;
  accessToken: string;
  refreshToken: string;
  expiresIn: number;
}

/** Login result when 2FA is enabled. */
export interface OtpRequiredResponse {
  otpRequired: true;
  userId: string;
  message?: string;
  /** Demo delivery channel: the OTP itself, present only in the dev profile. */
  devOtp?: string;
}

/** /auth/login can return either the OTP challenge or the full token pair. */
export interface LoginResponse {
  otpRequired?: boolean;
  userId?: string;
  message?: string;
  /** Demo delivery channel: the OTP itself, present only in the dev profile. */
  devOtp?: string;
  accessToken?: string;
  refreshToken?: string;
  user?: UserDto;
  expiresIn?: number;
}

export interface RegisterRequest {
  email: string;
  phone: string;
  password: string;
  firstName: string;
  lastName: string;
  middleName?: string;
}

export interface LoginRequest {
  email: string;
  password: string;
}

export interface OtpVerifyRequest {
  userId: string;
  code: string;
  purpose?: string;
}

export interface AccountDto {
  id: string;
  name: string;
  type: string;
  currency: string;
  balance: number | string;
  status: string;
}

export interface BalanceDto {
  accountId: string;
  balance: number | string;
  currency: string;
  cached?: boolean;
}

export interface CreateAccountRequest {
  name: string;
  /** debit, savings or credit — mirrors the backend DTO whitelist. */
  type: string;
  currency?: string;
}

export interface TransactionDto {
  id: string;
  type: string;
  amount: number | string;
  currency: string;
  description: string | null;
  counterpartyPhone: string | null;
  status: string;
  createdAt: string;
}

export interface HistoryPage {
  items: TransactionDto[];
  total: number;
}

export interface HistoryParams {
  from?: string;
  to?: string;
  minAmount?: number;
  maxAmount?: number;
  category?: string;
  limit?: number;
  offset?: number;
}

export interface TransferRequest {
  fromAccountId: string;
  amount: number;
  /** Must match the debit account currency — backend rejects mismatches. */
  currency: string;
  description?: string;
  toAccountId?: string;
  counterpartyPhone?: string;
}

export interface Recipient {
  phone: string;
  firstName: string;
  lastName: string;
}

export interface TransferResult {
  id: string;
  status: string;
  amount: number | string;
  currency: string;
  createdAt: string;
}

export interface SpendingByCategory {
  categoryName: string;
  totalSpent: number | string;
  count: number;
  percentage: number;
}

export interface SpendingReport {
  total: number | string;
  categories: SpendingByCategory[];
}

/** Error body produced by the backend GlobalExceptionHandler. */
export interface ErrorResponse {
  error: string;
  message: string;
  timestamp?: string;
  details?: Record<string, unknown> | null;
}

// ---- Store binding ----
// The API layer needs to dispatch setTokens/logout from the reauth flow, but
// importing the store here would create a cycle (store -> api -> store), so the
// store registers its dispatch with us at creation time.

type StoreDispatch = (action: unknown) => unknown;
let boundDispatch: StoreDispatch | null = null;

export function attachStore(store: { dispatch: StoreDispatch }): void {
  boundDispatch = store.dispatch;
}

// ---- Base query with access-token refresh on 401 ----

const BASE_URL = (import.meta.env.VITE_API_URL || '/api') as string;

const rawBaseQuery = fetchBaseQuery({
  baseUrl: BASE_URL,
  prepareHeaders: (headers) => {
    const token = localStorage.getItem('accessToken');
    // Skip already-expired tokens: the backend answers 401 and the reauth
    // flow below rotates the pair instead of sending a knowingly dead token.
    if (token && !isTokenExpired(token)) {
      headers.set('Authorization', `Bearer ${token}`);
    }
    return headers;
  },
});

const AUTH_PATHS = ['/auth/login', '/auth/register', '/auth/otp/verify', '/auth/refresh'];

const isAuthPath = (url: string): boolean =>
  AUTH_PATHS.some((p) => url === p || url.startsWith(`${p}/`) || url.startsWith(`${p}?`));

/**
 * Single-flight refresh: concurrent 401s (e.g. several RTK Query hooks firing
 * on page load) share one POST /auth/refresh call. The backend rotates the
 * refresh token, so parallel refreshes would invalidate each other.
 */
let refreshInFlight: Promise<AuthResponse | null> | null = null;

const baseQueryWithReauth: BaseQueryFn<string | FetchArgs, unknown, FetchBaseQueryError> = async (
  args,
  api,
  extra,
) => {
  const result = await rawBaseQuery(args, api, extra);

  if (result.error?.status !== 401) return result;

  const url = typeof args === 'string' ? args : args.url;
  if (isAuthPath(url)) return result;

  if (!refreshInFlight) {
    refreshInFlight = (async () => {
      const refreshToken = localStorage.getItem('refreshToken');
      if (!refreshToken) return null;
      const res = await rawBaseQuery(
        { url: '/auth/refresh', method: 'POST', body: { refreshToken } },
        api,
        extra,
      );
      const data = res.data as AuthResponse | undefined;
      if (!data?.accessToken || !data.refreshToken) return null;
      localStorage.setItem('accessToken', data.accessToken);
      localStorage.setItem('refreshToken', data.refreshToken);
      boundDispatch?.(
        setTokens({ accessToken: data.accessToken, refreshToken: data.refreshToken, user: data.user }),
      );
      return data;
    })().finally(() => {
      refreshInFlight = null;
    });
  }

  const refreshed = await refreshInFlight;

  if (!refreshed) {
    // Refresh failed (expired/revoked refresh token) — hard logout.
    boundDispatch?.(logout());
    return result;
  }

  // Retry the original request once with the new access token.
  return rawBaseQuery(args, api, extra);
};

export const api = createApi({
  reducerPath: 'api',
  baseQuery: baseQueryWithReauth,
  tagTypes: ['Account', 'Transaction', 'Analytics'],
  endpoints: (builder) => ({
    // ---- Auth ----
    login: builder.mutation<LoginResponse, LoginRequest>({
      query: (body) => ({ url: '/auth/login', method: 'POST', body }),
    }),
    register: builder.mutation<OtpRequiredResponse, RegisterRequest>({
      query: (body) => ({ url: '/auth/register', method: 'POST', body }),
    }),
    verifyOtp: builder.mutation<AuthResponse, OtpVerifyRequest>({
      query: (body) => ({ url: '/auth/otp/verify', method: 'POST', body }),
    }),

    // ---- Accounts ----
    listAccounts: builder.query<{ accounts: AccountDto[] }, void>({
      query: () => '/accounts',
      providesTags: ['Account'],
    }),
    createAccount: builder.mutation<{ account: AccountDto }, CreateAccountRequest>({
      query: (body) => ({ url: '/accounts', method: 'POST', body }),
      invalidatesTags: ['Account'],
    }),
    getBalance: builder.query<BalanceDto, string>({
      query: (id) => `/accounts/${id}/balance`,
    }),

    // ---- Transfers ----
    // Idempotency-Key is generated per transfer intent by the caller
    // (see pages/Transfers.tsx) and reused on retries, so a repeated click can
    // never double-charge.
    createTransfer: builder.mutation<{ transfer: TransferResult }, { body: TransferRequest; idempotencyKey: string }>({
      query: ({ body, idempotencyKey }) => ({
        url: '/transfers',
        method: 'POST',
        body,
        headers: { 'Idempotency-Key': idempotencyKey },
      }),
      invalidatesTags: ['Account', 'Transaction'],
    }),
    getHistory: builder.query<HistoryPage, HistoryParams>({
      query: (params) => ({ url: '/transfers/history', params }),
      providesTags: ['Transaction'],
    }),
    searchRecipients: builder.query<{ recipients: Recipient[] }, string | void>({
      query: (prefix) => ({ url: '/transfers/recipients', params: prefix ? { prefix } : {} }),
    }),

    // ---- Analytics ----
    getSpending: builder.query<SpendingReport, { from: string; to: string }>({
      query: (params) => ({ url: '/analytics/spending', params }),
      providesTags: ['Analytics'],
    }),
    // Blob download routed through the reauth base query (raw fetch would
    // bypass the refresh flow with an expired access token).
    exportStatement: builder.query<Blob, { from: string; to: string }>({
      query: (params) => ({
        url: '/analytics/export',
        params: { ...params, format: 'csv' },
        responseHandler: (response: Response) => response.blob(),
      }),
    }),
  }),
});

export const {
  useLoginMutation,
  useRegisterMutation,
  useVerifyOtpMutation,
  useListAccountsQuery,
  useCreateAccountMutation,
  useGetBalanceQuery,
  useCreateTransferMutation,
  useGetHistoryQuery,
  useSearchRecipientsQuery,
  useGetSpendingQuery,
  useLazyExportStatementQuery,
} = api;
