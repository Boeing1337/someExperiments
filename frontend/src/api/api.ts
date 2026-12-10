import { createApi, fetchBaseQuery } from '@reduxjs/toolkit/query/react';

const baseQuery = fetchBaseQuery({
  baseUrl: (import.meta.env.VITE_API_URL || '/api') as string,
  prepareHeaders: (headers) => {
    const token = localStorage.getItem('accessToken');
    if (token) headers.set('Authorization', `Bearer ${token}`);
    return headers;
  },
});

export const api = createApi({
  reducerPath: 'api',
  baseQuery,
  tagTypes: ['Account', 'Transaction', 'Analytics'],
  endpoints: (builder) => ({
    // ---- Auth ----
    login: builder.mutation<{ otpRequired?: boolean; userId?: string; accessToken?: string; refreshToken?: string; user?: any }, { email: string; password: string }>({
      query: (body) => ({ url: '/auth/login', method: 'POST', body }),
    }),
    register: builder.mutation<{ user: any; otpRequired: boolean }, any>({
      query: (body) => ({ url: '/auth/register', method: 'POST', body }),
    }),
    verifyOtp: builder.mutation<{ accessToken: string; refreshToken: string; user: any }, { userId: string; code: string }>({
      query: (body) => ({ url: '/auth/otp/verify', method: 'POST', body }),
    }),

    // ---- Accounts ----
    listAccounts: builder.query<{ accounts: any[] }, void>({
      query: () => '/accounts',
      providesTags: ['Account'],
    }),
    getBalance: builder.query<{ accountId: string; balance: string; currency: string }, string>({
      query: (id) => `/accounts/${id}/balance`,
    }),

    // ---- Transfers ----
    createTransfer: builder.mutation<any, any>({
      query: (body) => ({
        url: '/transfers',
        method: 'POST',
        body,
        headers: { 'Idempotency-Key': crypto.randomUUID() },
      }),
      invalidatesTags: ['Account', 'Transaction'],
    }),
    getHistory: builder.query<{ items: any[]; total: number }, any>({
      query: (params) => ({ url: '/transfers/history', params }),
      providesTags: ['Transaction'],
    }),

    // ---- Analytics ----
    getSpending: builder.query<any, { from: string; to: string }>({
      query: (params) => ({ url: '/analytics/spending', params }),
      providesTags: ['Analytics'],
    }),
  }),
});

export const {
  useLoginMutation,
  useRegisterMutation,
  useVerifyOtpMutation,
  useListAccountsQuery,
  useGetBalanceQuery,
  useCreateTransferMutation,
  useGetHistoryQuery,
  useGetSpendingQuery,
} = api;
