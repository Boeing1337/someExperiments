import { useState } from 'react';
import { Box, Paper, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, Typography, Button } from '@mui/material';
import { useGetHistoryQuery } from '../api/api';
import type { HistoryParams, TransactionDto } from '../api/api';
import { toNum } from '../utils/format';

const fmtType: Record<string, string> = {
  transfer: 'Перевод',
  p2p: 'P2P',
};

const fmtStatus: Record<string, string> = {
  completed: 'Выполнена',
  pending: 'В обработке',
  failed: 'Ошибка',
};

export default function History() {
  const [limit] = useState(50);
  const [offset, setOffset] = useState(0);
  const params: HistoryParams = { limit, offset };
  const { data, isLoading } = useGetHistoryQuery(params);
  const items: TransactionDto[] = data?.items ?? [];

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
            {items.map((t) => (
              <TableRow key={t.id}>
                <TableCell>{t.createdAt ? new Date(t.createdAt).toLocaleString('ru-RU') : '—'}</TableCell>
                <TableCell>{fmtType[t.type] ?? t.type}</TableCell>
                <TableCell align="right">{toNum(t.amount).toFixed(2)} {t.currency}</TableCell>
                <TableCell>{t.counterpartyPhone || '—'}</TableCell>
                <TableCell>{fmtStatus[t.status] ?? t.status}</TableCell>
              </TableRow>
            ))}
            {!isLoading && data && items.length === 0 && (
              <TableRow><TableCell colSpan={5} align="center">Операций нет</TableCell></TableRow>
            )}
          </TableBody>
        </Table>
      </TableContainer>
      <Box sx={{ mt: 2, display: 'flex', gap: 2 }}>
        <Button disabled={offset === 0} onClick={() => setOffset(Math.max(0, offset - limit))}>Назад</Button>
        <Button disabled={!data || items.length < limit} onClick={() => setOffset(offset + limit)}>Дальше</Button>
      </Box>
    </Box>
  );
}
