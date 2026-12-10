import { Box, Grid, Card, CardContent, Typography, Chip } from '@mui/material';
import { useListAccountsQuery } from '../api/api';

const fmtMoney = (n: string, currency = 'RUB') =>
  new Intl.NumberFormat('ru-RU', { style: 'currency', currency, maximumFractionDigits: 2 }).format(parseFloat(n));

const typeColor: Record<string, 'success' | 'primary' | 'warning' | 'default'> = {
  debit: 'primary',
  savings: 'success',
  credit: 'warning',
};

export default function Dashboard() {
  const { data, isLoading } = useListAccountsQuery();
  const accounts = data?.accounts ?? [];

  return (
    <Box>
      <Typography variant="h5" gutterBottom fontWeight={600}>Мои счета</Typography>
      {isLoading && <Typography>Загрузка…</Typography>}
      {!isLoading && accounts.length === 0 && (
        <Typography color="textSecondary">Счета не найдены. Создайте новый счёт.</Typography>
      )}
      <Grid container spacing={3}>
        {accounts.map((a: any) => (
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
    </Box>
  );
}
