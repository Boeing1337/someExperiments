import { useState } from 'react';
import { Box, Paper, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, Typography, Button } from '@mui/material';
import { useGetHistoryQuery } from '../api/api';

export default function History() {
  const [limit] = useState(50);
  const [offset, setOffset] = useState(0);
  const { data, isLoading } = useGetHistoryQuery({ limit, offset });

  return (
    <Box>
      <Typography variant="h5" gutterBottom fontWeight={600}>История операций</Typography>
      {isLoading && <Typography>Загрузка…</Typography>}
      <TableContainer component={Paper} sx={{ mt: 2 }}>
        <Table size="small">
          <TableHead>
            <TableRow>
              <TableCell>Дата</TableCell>
              <TableCell>Тип</TableCell>
              <TableCell align="right">Сумма</TableCell>
              <TableCell>Получатель</TableCell>
              <TableCell>Статус</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {data?.items.map((t: any) => (
              <TableRow key={t.id}>
                <TableCell>{new Date(t.created_at).toLocaleString('ru-RU')}</TableCell>
                <TableCell>{t.type}</TableCell>
                <TableCell align="right">{parseFloat(t.amount).toFixed(2)} {t.currency}</TableCell>
                <TableCell>{t.counterparty_phone || '—'}</TableCell>
                <TableCell>{t.status}</TableCell>
              </TableRow>
            ))}
            {!isLoading && data && data.items.length === 0 && (
              <TableRow><TableCell colSpan={5} align="center">Операций нет</TableCell></TableRow>
            )}
          </TableBody>
        </Table>
      </TableContainer>
      <Box sx={{ mt: 2, display: 'flex', gap: 2 }}>
        <Button disabled={offset === 0} onClick={() => setOffset(Math.max(0, offset - limit))}>Назад</Button>
        <Button disabled={!data || data.items.length < limit} onClick={() => setOffset(offset + limit)}>Дальше</Button>
      </Box>
    </Box>
  );
}
