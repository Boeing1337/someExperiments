import { useState } from 'react';
import {
  Box, Paper, TextField, Button, Typography, MenuItem, Alert, Grid, Divider,
} from '@mui/material';
import { useListAccountsQuery, useCreateTransferMutation } from '../api/api';

export default function Transfers() {
  const { data } = useListAccountsQuery();
  const accounts = data?.accounts ?? [];
  const [createTransfer, { isLoading }] = useCreateTransferMutation();

  const [fromAccountId, setFromAccountId] = useState('');
  const [mode, setMode] = useState<'account' | 'phone'>('account');
  const [toAccountId, setToAccountId] = useState('');
  const [phone, setPhone] = useState('');
  const [amount, setAmount] = useState('');
  const [description, setDescription] = useState('');
  const [result, setResult] = useState<{ ok: boolean; message: string } | null>(null);

  const onSubmit = async () => {
    setResult(null);
    try {
      const body: any = {
        fromAccountId,
        amount: parseFloat(amount),
        description: description || undefined,
      };
      if (mode === 'account') body.toAccountId = toAccountId;
      else body.counterpartyPhone = phone;
      await createTransfer(body).unwrap();
      setResult({ ok: true, message: 'Перевод выполнен успешно' });
      setAmount('');
      setDescription('');
      setToAccountId('');
      setPhone('');
    } catch (err: any) {
      setResult({ ok: false, message: err.data?.message || 'Ошибка перевода' });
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
              {accounts.map((a: any) => (
                <MenuItem key={a.id} value={a.id}>{a.name} — {a.balance} {a.currency}</MenuItem>
              ))}
            </TextField>
          </Grid>
          <Grid item xs={12}>
            <TextField
              select fullWidth label="Куда"
              value={mode} onChange={(e) => setMode(e.target.value as any)}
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
                {accounts.filter((a: any) => a.id !== fromAccountId).map((a: any) => (
                  <MenuItem key={a.id} value={a.id}>{a.name}</MenuItem>
                ))}
              </TextField>
            </Grid>
          ) : (
            <Grid item xs={12}>
              <TextField
                fullWidth label="Телефон получателя" placeholder="+79991234567"
                value={phone} onChange={(e) => setPhone(e.target.value)}
              />
            </Grid>
          )}
          <Grid item xs={6}>
            <TextField
              fullWidth label="Сумма" type="number"
              value={amount} onChange={(e) => setAmount(e.target.value)}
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
            <Button variant="contained" size="large" onClick={onSubmit} disabled={isLoading || !fromAccountId || !amount}>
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
