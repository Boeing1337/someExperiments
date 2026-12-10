import { useState } from 'react';
import { Box, Paper, Typography, Grid, CircularProgress, Button, Alert } from '@mui/material';
import { Pie } from 'react-chartjs-2';
import { Chart as ChartJS, ArcElement, Tooltip, Legend } from 'chart.js';
import { useGetSpendingQuery, useLazyExportStatementQuery } from '../api/api';
import type { SpendingByCategory } from '../api/api';
import { toNum } from '../utils/format';

ChartJS.register(ArcElement, Tooltip, Legend);

const COLORS = ['#4CAF50', '#2196F3', '#FF9800', '#9C27B0', '#F44336', '#E91E63', '#00BCD4', '#607D8B', '#795548', '#9E9E9E'];

export default function Analytics() {
  const [range] = useState({
    from: new Date(Date.now() - 30 * 86400_000).toISOString(),
    to: new Date().toISOString(),
  });
  const { data, isLoading } = useGetSpendingQuery(range);
  const [exportStatement] = useLazyExportStatementQuery();
  const [exportError, setExportError] = useState(false);

  const categories: SpendingByCategory[] = data?.categories ?? [];
  const chartData = {
    labels: categories.map((c) => c.categoryName),
    datasets: [
      {
        data: categories.map((c) => toNum(c.totalSpent)),
        backgroundColor: COLORS,
        borderWidth: 1,
      },
    ],
  };

  const onExport = async () => {
    setExportError(false);
    try {
      // Goes through the RTK Query base query, so it shares the 401→refresh flow.
      const blob = await exportStatement(range).unwrap();
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = 'statement.csv';
      document.body.appendChild(a);
      a.click();
      a.remove();
      URL.revokeObjectURL(url);
    } catch {
      setExportError(true);
    }
  };

  return (
    <Box>
      <Typography variant="h5" gutterBottom fontWeight={600}>Аналитика расходов</Typography>
      <Button variant="outlined" onClick={onExport} sx={{ mb: 2 }}>Экспорт в CSV</Button>
      {exportError && <Alert severity="error" sx={{ mb: 2 }}>Не удалось выгрузить выписку. Попробуйте позже.</Alert>}
      <Grid container spacing={3}>
        <Grid item xs={12} md={6}>
          <Paper sx={{ p: 3 }}>
            <Typography variant="subtitle1" gutterBottom>Расходы по категориям (за 30 дней)</Typography>
            {isLoading ? (
              <CircularProgress />
            ) : (
              <Pie data={chartData} />
            )}
          </Paper>
        </Grid>
        <Grid item xs={12} md={6}>
          <Paper sx={{ p: 3 }}>
            <Typography variant="subtitle1" gutterBottom>Детализация</Typography>
            {categories.map((c) => (
              <Box key={c.categoryName} sx={{ display: 'flex', justifyContent: 'space-between', py: 1, borderBottom: '1px solid #eee' }}>
                <Box>
                  <Typography variant="body2" fontWeight={500}>{c.categoryName}</Typography>
                  <Typography variant="caption" color="textSecondary">{c.count} операций · {c.percentage.toFixed(1)}%</Typography>
                </Box>
                <Typography variant="body1" fontWeight={600}>
                  {toNum(c.totalSpent).toFixed(2)} ₽
                </Typography>
              </Box>
            ))}
            <Box sx={{ mt: 2, pt: 2, borderTop: '2px solid #ddd' }}>
              <Typography variant="subtitle1" fontWeight={700}>
                Итого: {data ? toNum(data.total).toFixed(2) : '0.00'} ₽
              </Typography>
            </Box>
          </Paper>
        </Grid>
      </Grid>
    </Box>
  );
}
