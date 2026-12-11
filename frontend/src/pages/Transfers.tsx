import { useEffect, useState } from 'react';
import {
  Box, Paper, TextField, Button, Typography, MenuItem, Alert, Grid, Divider,
  Autocomplete,
} from '@mui/material';
import { useListAccountsQuery, useCreateTransferMutation, useSearchRecipientsQuery } from '../api/api';
import type { AccountDto, ErrorResponse, Recipient, TransferRequest } from '../api/api';
import { toNum } from '../utils/format';

export default function Transfers() {
  const { data } = useListAccountsQuery();
  const accounts = data?.accounts ?? [];
  const [createTransfer, { isLoading }] = useCreateTransferMutation();

  const [fromAccountId, setFromAccountId] = useState('');
  const [mode, setMode] = useState<'account' | 'phone'>('account');
  const [toAccountId, setToAccountId] = useState('');
  const [phone, setPhone] = useState('');
  // Live-search получателей: пустой ввод — первые 10, дальше — по префиксу телефона.
  const [phoneQuery, setPhoneQuery] = useState('');
  const { data: recipientsData } = useSearchRecipientsQuery(phoneQuery || undefined, {
    skip: mode !== 'phone',
  });
  const recipients: Recipient[] = recipientsData?.recipients ?? [];

  const [amount, setAmount] = useState('');
  const [description, setDescription] = useState('');
  const [result, setResult] = useState<{ ok: boolean; message: string } | null>(null);

  // Idempotency-Key is bound to one transfer intent: regenerated whenever any
  // transfer parameter changes, reused verbatim on retries of the same intent.
  // A repeated click or a network retry hits the backend with the same key and
  // returns the already-created transaction instead of double-charging.
  const [idempotencyKey, setIdempotencyKey] = useState<string>(() => crypto.randomUUID());
  useEffect(() => {
    setIdempotencyKey(crypto.randomUUID());
  }, [fromAccountId, toAccountId, phone, amount]);

  const selectedAccount: AccountDto | undefined = accounts.find((a) => a.id === fromAccountId);
  const amountValue = parseFloat(amount);
  const amountInvalid = !amount || !Number.isFinite(amountValue) || amountValue <= 0;
  const targetMissing = mode === 'account' ? !toAccountId : !phone.trim();
  // Client-side pre-check only (balance in the list may be slightly stale —
  // the backend remains the source of truth and errors surface below).
  const insufficientFunds =
    !!selectedAccount && !amountInvalid && amountValue > toNum(selectedAccount.balance);

  const onSubmit = async () => {
    setResult(null);
    const body: TransferRequest = {
      fromAccountId,
      amount: amountValue,
      // Backend rejects a currency mismatch: always send the debit account's currency.
      currency: selectedAccount?.currency ?? 'RUB',
      description: description.trim() || undefined,
      toAccountId: mode === 'account' ? toAccountId : undefined,
      counterpartyPhone: mode === 'phone' ? phone.trim() : undefined,
    };
    try {
      await createTransfer({ body, idempotencyKey }).unwrap();
      setResult({ ok: true, message: 'Перевод выполнен успешно' });
      setAmount('');
      setDescription('');
      setToAccountId('');
      setPhone('');
    } catch (err) {
      const errData = (err as { data?: ErrorResponse })?.data;
      setResult({ ok: false, message: errData?.message || errData?.error || 'Ошибка перевода' });
    }
  };

  return (
    <Box>
      <Typography variant="h5" gutterBottom fontWeight={600}>Перевод</Typography>
      <Paper sx={{ p: 3, maxWidth: 600 }}>
        <Grid container spacing={2}>
          <Grid item xs={12}>
            <TextField
              select fullWidth label="Со счёта"
              value={fromAccountId} onChange={(e) => setFromAccountId(e.target.value)}
            >
              {accounts.map((a) => (
                <MenuItem key={a.id} value={a.id}>{a.name} — {toNum(a.balance).toFixed(2)} {a.currency}</MenuItem>
              ))}
            </TextField>
          </Grid>
          <Grid item xs={12}>
            <TextField
              select fullWidth label="Куда"
              value={mode} onChange={(e) => setMode(e.target.value as 'account' | 'phone')}
            >
              <MenuItem value="account">На свой счёт</MenuItem>
              <MenuItem value="phone">P2P по номеру телефона</MenuItem>
            </TextField>
          </Grid>
          {mode === 'account' ? (
            <Grid item xs={12}>
              <TextField
                select fullWidth label="На счёт"
                value={toAccountId} onChange={(e) => setToAccountId(e.target.value)}
              >
                {accounts.filter((a) => a.id !== fromAccountId).map((a) => (
                  <MenuItem key={a.id} value={a.id}>{a.name}</MenuItem>
                ))}
              </TextField>
            </Grid>
          ) : (
            <Grid item xs={12}>
            <Autocomplete
              fullWidth
              options={recipients}
              getOptionLabel={(r: Recipient) => r.phone}
              isOptionEqualToValue={(o: Recipient, v: Recipient) => o.phone === v.phone}
              value={recipients.find((r) => r.phone === phone) ?? null}
              onInputChange={(_, v) => { setPhoneQuery(v); setPhone(v); }}
              onChange={(_, v) => setPhone(v?.phone ?? '')}
              renderOption={(props, r: Recipient) => {
                const { key, ...rest } = props;
                return (
                  <li key={key} {...rest}>
                    <b>{r.phone}</b>&nbsp; — {r.firstName} {r.lastName}
                  </li>
                );
              }}
              renderInput={(params) => (
                <TextField
                  {...params}
                  label="Телефон получателя" placeholder="Начните вводить +7…"
                />
              )}
            />
            </Grid>
          )}
          <Grid item xs={6}>
            <TextField
              fullWidth label="Сумма" type="number"
              value={amount} onChange={(e) => setAmount(e.target.value)}
              error={insufficientFunds}
              helperText={insufficientFunds ? 'Недостаточно средств на выбранном счёте' : 'Списание в валюте счёта списания'}
            />
          </Grid>
          <Grid item xs={12}>
            <TextField
              fullWidth label="Описание (необязательно)"
              value={description} onChange={(e) => setDescription(e.target.value)}
            />
          </Grid>
          <Grid item xs={12}>
            <Divider sx={{ mb: 1 }} />
            <Button
              variant="contained" size="large" onClick={onSubmit}
              disabled={isLoading || !fromAccountId || targetMissing || amountInvalid}
            >
              Отправить перевод
            </Button>
          </Grid>
          {result && (
            <Grid item xs={12}>
              <Alert severity={result.ok ? 'success' : 'error'}>{result.message}</Alert>
            </Grid>
          )}
        </Grid>
      </Paper>
    </Box>
  );
}
