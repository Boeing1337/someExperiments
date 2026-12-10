import { useState } from 'react';
import { Box, Paper, Typography, Grid, CircularProgress, Button } from '@mui/material';
import { Pie } from 'react-chartjs-2';
import { Chart as ChartJS, ArcElement, Tooltip, Legend } from 'chart.js';
import { useGetSpendingQuery } from '../api/api';

ChartJS.register(ArcElement, Tooltip, Legend);

const COLORS = ['#4CAF50', '#2196F3', '#FF9800', '#9C27B0', '#F44336', '#E91E63', '#00BCD4', '#607D8B', '#795548', '#9E9E9E'];

export default function Analytics() {
  const [range] = useState({
    from: new Date(Date.now() - 30 * 86400_000).toISOString(),
    to: new Date().toISOString(),
  });
  const { data, isLoading } = useGetSpendingQuery(range);

  const chartData = {
    labels: data?.categories.map((c: any) => c.categoryName) ?? [],
    datasets: [
      {
        data: data?.categories.map((c: any) => parseFloat(c.totalSpent)) ?? [],
        backgroundColor: COLORS,
        borderWidth: 1,
      },
    ],
  };

  const onExport = () => {
    const url = `${import.meta.env.VITE_API_URL || '/api'}/analytics/export?from=${range.from}&to=${range.to}&format=csv`;
    fetch(url, {
      headers: { Authorization: `Bearer ${localStorage.getItem('accessToken')}` },
    })
      .then((r) => r.blob())
      .then((b) => {
        const u = URL.createObjectURL(b);
        const a = document.createElement('a');
        a.href = u;
        a.download = 'statement.csv';
        a.click();
        URL.revokeObjectURL(u);
      });
  };

  return (
    <Box>
      <Typography variant="h5" gutterBottom fontWeight={600}>Аналитика расходов</Typography>
      <Button variant="outlined" onClick={onExport} sx={{ mb: 2 }}>Экспорт в CSV</Button>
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
            {data?.categories.map((c: any, i: number) => (
              <Box key={i} sx={{ display: 'flex', justifyContent: 'space-between', py: 1, borderBottom: '1px solid #eee' }}>
                <Box>
                  <Typography variant="body2" fontWeight={500}>{c.categoryName}</Typography>
                  <Typography variant="caption" color="textSecondary">{c.count} операций · {c.percentage.toFixed(1)}%</Typography>
                </Box>
                <Typography variant="body1" fontWeight={600}>
                  {parseFloat(c.totalSpent).toFixed(2)} ₽
                </Typography>
              </Box>
            ))}
            <Box sx={{ mt: 2, pt: 2, borderTop: '2px solid #ddd' }}>
              <Typography variant="subtitle1" fontWeight={700}>
                Итого: {data?.total ?? '0.00'} ₽
              </Typography>
            </Box>
          </Paper>
        </Grid>
      </Grid>
    </Box>
  );
}
