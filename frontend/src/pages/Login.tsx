import { useState } from 'react';
import {
  Box, Paper, TextField, Button, Typography, Container, Alert, Divider, InputAdornment, IconButton,
} from '@mui/material';
import { Visibility, VisibilityOff } from '@mui/icons-material';
import { useDispatch } from 'react-redux';
import { useNavigate } from 'react-router-dom';
import { useLoginMutation, useVerifyOtpMutation } from '../api/api';
import type { ErrorResponse } from '../api/api';
import { setTokens, setOtpRequired } from '../store/slices/authSlice';

export default function Login() {
  const dispatch = useDispatch();
  const nav = useNavigate();
  const [login, { isLoading: loginLoading }] = useLoginMutation();
  const [verifyOtp, { isLoading: otpLoading }] = useVerifyOtpMutation();

  const [email, setEmail] = useState('demo@fintech.local');
  const [password, setPassword] = useState('Test12345!');
  const [showPwd, setShowPwd] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const [otpUserId, setOtpUserId] = useState<string | null>(null);
  const [devOtp, setDevOtp] = useState<string | null>(null);
  const [code, setCode] = useState('');

  const onLogin = async () => {
    setError(null);
    try {
      const res = await login({ email, password }).unwrap();
      if (res.otpRequired && res.userId) {
        setOtpUserId(res.userId);
        setDevOtp(res.devOtp ?? null);
        dispatch(setOtpRequired({ userId: res.userId }));
      } else if (res.accessToken && res.refreshToken && res.user) {
        dispatch(setTokens({ accessToken: res.accessToken, refreshToken: res.refreshToken, user: res.user }));
        nav('/');
      }
    } catch (err) {
      const errData = (err as { data?: ErrorResponse })?.data;
      setError(errData?.message || 'Ошибка входа');
    }
  };

  const onVerify = async () => {
    setError(null);
    if (!otpUserId) return;
    try {
      const res = await verifyOtp({ userId: otpUserId, code }).unwrap();
      dispatch(setTokens({ accessToken: res.accessToken, refreshToken: res.refreshToken, user: res.user }));
      nav('/');
    } catch (err) {
      const errData = (err as { data?: ErrorResponse })?.data;
      setError(errData?.message || 'Неверный код');
    }
  };

  return (
    <Container maxWidth="sm" sx={{ minHeight: '100vh', display: 'flex', alignItems: 'center' }}>
      <Paper elevation={3} sx={{ p: 4, width: '100%' }}>
        <Typography variant="h4" align="center" gutterBottom fontWeight={700}>
          FinTech Cabinet
        </Typography>
        <Typography variant="body2" color="textSecondary" align="center" gutterBottom>
          Личный кабинет управления счетами
        </Typography>
        <Divider sx={{ my: 2 }} />

        {!otpUserId ? (
          <>
            <TextField
              fullWidth label="Email" margin="normal"
              value={email} onChange={(e) => setEmail(e.target.value)}
            />
            <TextField
              fullWidth label="Пароль" margin="normal" type={showPwd ? 'text' : 'password'}
              value={password} onChange={(e) => setPassword(e.target.value)}
              InputProps={{
                endAdornment: (
                  <InputAdornment position="end">
                    <IconButton onClick={() => setShowPwd(!showPwd)} size="small">
                      {showPwd ? <VisibilityOff /> : <Visibility />}
                    </IconButton>
                  </InputAdornment>
                ),
              }}
            />
            {error && <Alert severity="error" sx={{ mt: 2 }}>{error}</Alert>}
            <Button
              fullWidth variant="contained" size="large" sx={{ mt: 3 }}
              onClick={onLogin} disabled={loginLoading}
            >
              Войти
            </Button>
          </>
        ) : (
          <>
            <Typography variant="body1" gutterBottom>
              На ваш телефон отправлен SMS-код подтверждения.
            </Typography>
            {devOtp && (
              <Alert severity="info">
                Демо-канал (SMS-шлюза нет): ваш код — <b>{devOtp}</b>
              </Alert>
            )}
            <TextField
              fullWidth label="Код (6 цифр)" margin="normal"
              value={code} onChange={(e) => setCode(e.target.value)}
              inputProps={{ inputMode: 'numeric', pattern: '\\d{6}', maxLength: 6 }}
            />
            {error && <Alert severity="error" sx={{ mt: 2 }}>{error}</Alert>}
            <Button
              fullWidth variant="contained" size="large" sx={{ mt: 3 }}
              onClick={onVerify} disabled={otpLoading}
            >
              Подтвердить
            </Button>
          </>
        )}
        <Box sx={{ mt: 3, textAlign: 'center' }}>
          <Typography variant="caption" color="textSecondary">
            Demo: demo@fintech.local / Test12345!
          </Typography>
        </Box>
      </Paper>
    </Container>
  );
}
