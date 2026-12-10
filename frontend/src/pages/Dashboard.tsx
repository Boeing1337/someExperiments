import { useState } from 'react';
import {
  Box, Grid, Card, CardContent, Typography, Chip, Button, Dialog, DialogTitle,
  DialogContent, DialogActions, TextField, MenuItem, Alert,
} from '@mui/material';
import { useListAccountsQuery, useCreateAccountMutation } from '../api/api';
import type { AccountDto, ErrorResponse } from '../api/api';
import { toNum } from '../utils/format';

const fmtMoney = (n: number | string, currency = 'RUB') =>
  new Intl.NumberFormat('ru-RU', { style: 'currency', currency, maximumFractionDigits: 2 }).format(toNum(n));

const typeColor: Record<string, 'success' | 'primary' | 'warning' | 'default'> = {
  debit: 'primary',
  savings: 'success',
  credit: 'warning',
};

const ACCOUNT_TYPES = ['debit', 'savings', 'credit'];
const CURRENCIES = ['RUB', 'USD', 'EUR'];

export default function Dashboard() {
  const { data, isLoading } = useListAccountsQuery();
  const accounts: AccountDto[] = data?.accounts ?? [];
  const [createAccount, { isLoading: creating }] = useCreateAccountMutation();

  const [open, setOpen] = useState(false);
  const [name, setName] = useState('');
  const [type, setType] = useState('debit');
  const [currency, setCurrency] = useState('RUB');
  const [error, setError] = useState<string | null>(null);

  const onCreate = async () => {
    setError(null);
    try {
      await createAccount({ name: name.trim(), type, currency }).unwrap();
      setOpen(false);
      setName('');
    } catch (err) {
      const errData = (err as { data?: ErrorResponse })?.data;
      setError(errData?.message || 'Не удалось создать счёт');
    }
  };

  return (
    <Box>
      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 2 }}>
        <Typography variant="h5" fontWeight={600}>Мои счета</Typography>
        <Button variant="contained" onClick={() => setOpen(true)}>Открыть счёт</Button>
      </Box>
      {isLoading && <Typography>Загрузка…</Typography>}
      {!isLoading && accounts.length === 0 && (
        <Typography color="textSecondary">Счета не найдены. Создайте новый счёт.</Typography>
      )}
      <Grid container spacing={3}>
        {accounts.map((a) => (
          <Grid item xs={12} md={6} key={a.id}>
            <Card elevation={2}>
              <CardContent>
                <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                  <Typography variant="subtitle1" fontWeight={600}>{a.name}</Typography>
                  <Chip size="small" color={typeColor[a.type] ?? 'default'} label={a.type} />
                </Box>
                <Typography variant="h4" sx={{ my: 2, fontWeight: 700 }}>
                  {fmtMoney(a.balance, a.currency)}
                </Typography>
                <Typography variant="body2" color="textSecondary">
                  {a.currency} · статус: {a.status}
                </Typography>
              </CardContent>
            </Card>
          </Grid>
        ))}
      </Grid>

      <Dialog open={open} onClose={() => setOpen(false)} fullWidth>
        <DialogTitle>Открыть новый счёт</DialogTitle>
        <DialogContent>
          {error && <Alert severity="error" sx={{ mt: 1 }}>{error}</Alert>}
          <TextField
            autoFocus fullWidth label="Название" margin="normal"
            value={name} onChange={(e) => setName(e.target.value)}
          />
          <TextField
            select fullWidth label="Тип" margin="normal"
            value={type} onChange={(e) => setType(e.target.value)}
          >
            {ACCOUNT_TYPES.map((t) => (
              <MenuItem key={t} value={t}>{t}</MenuItem>
            ))}
          </TextField>
          <TextField
            select fullWidth label="Валюта" margin="normal"
            value={currency} onChange={(e) => setCurrency(e.target.value)}
          >
            {CURRENCIES.map((c) => (
              <MenuItem key={c} value={c}>{c}</MenuItem>
            ))}
          </TextField>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setOpen(false)}>Отмена</Button>
          <Button variant="contained" onClick={onCreate} disabled={creating || !name.trim()}>
            Создать
          </Button>
        </DialogActions>
      </Dialog>
    </Box>
  );
}
