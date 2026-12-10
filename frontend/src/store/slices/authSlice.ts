import { createSlice, PayloadAction } from '@reduxjs/toolkit';
import { isTokenExpired } from '../../utils/jwt';

export interface User {
  id: string;
  email: string;
  phone?: string;
}

interface AuthState {
  user: User | null;
  accessToken: string | null;
  refreshToken: string | null;
  isAuthenticated: boolean;
  otpRequired: boolean;
  otpUserId: string | null;
}

const readStoredUser = (): User | null => {
  try {
    const raw = localStorage.getItem('user');
    return raw ? (JSON.parse(raw) as User) : null;
  } catch {
    return null;
  }
};

const storedAccessToken = localStorage.getItem('accessToken');
const storedRefreshToken = localStorage.getItem('refreshToken');

// Session is alive when both tokens are present and the refresh token has not
// expired. An expired access token is fine — baseQueryWithReauth silently
// rotates it on the first API call via POST /auth/refresh; a dead refresh
// token means we must drop the session entirely.
const sessionAlive =
  !!storedAccessToken && !!storedRefreshToken && !isTokenExpired(storedRefreshToken);

if (!sessionAlive) {
  localStorage.removeItem('accessToken');
  localStorage.removeItem('refreshToken');
  localStorage.removeItem('user');
}

const initialState: AuthState = {
  user: sessionAlive ? readStoredUser() : null,
  accessToken: sessionAlive ? storedAccessToken : null,
  refreshToken: sessionAlive ? storedRefreshToken : null,
  isAuthenticated: sessionAlive,
  otpRequired: false,
  otpUserId: null,
};

const slice = createSlice({
  name: 'auth',
  initialState,
  reducers: {
    setTokens(state, action: PayloadAction<{ accessToken: string; refreshToken: string; user: User }>) {
      state.accessToken = action.payload.accessToken;
      state.refreshToken = action.payload.refreshToken;
      state.user = action.payload.user;
      state.isAuthenticated = true;
      localStorage.setItem('accessToken', action.payload.accessToken);
      localStorage.setItem('refreshToken', action.payload.refreshToken);
      localStorage.setItem('user', JSON.stringify(action.payload.user));
    },
    setOtpRequired(state, action: PayloadAction<{ userId: string }>) {
      state.otpRequired = true;
      state.otpUserId = action.payload.userId;
    },
    logout(state) {
      state.accessToken = null;
      state.refreshToken = null;
      state.user = null;
      state.isAuthenticated = false;
      state.otpRequired = false;
      localStorage.removeItem('accessToken');
      localStorage.removeItem('refreshToken');
      localStorage.removeItem('user');
    },
  },
});

export const { setTokens, setOtpRequired, logout } = slice.actions;
export default slice.reducer;
