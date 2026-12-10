import { configureStore } from '@reduxjs/toolkit';
import authReducer from './slices/authSlice';
import { api, attachStore } from '../api/api';

export const store = configureStore({
  reducer: {
    auth: authReducer,
    [api.reducerPath]: api.reducer,
  },
  middleware: (getDefaultMiddleware) => getDefaultMiddleware().concat(api.middleware),
});

// Gives the API base query a dispatch handle for the token-refresh flow
// without a circular import (api.ts never imports this module).
attachStore(store);

export type RootState = ReturnType<typeof store.getState>;
export type AppDispatch = typeof store.dispatch;
